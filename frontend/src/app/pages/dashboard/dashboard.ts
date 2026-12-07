import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { ChartData, ChartOptions } from 'chart.js';
import { Button } from 'primeng/button';
import { UIChart } from 'primeng/chart';
import { Skeleton } from 'primeng/skeleton';
import { Api } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { formatShortDay, formatTime } from '../../core/format';
import { CATEGORY_LABEL, PRIORITY_LABEL } from '../../core/labels';
import { Dashboard, DayStats, Priority } from '../../core/models';
import { Notify } from '../../core/notify';
import { Person } from '../../shared/person';
import { PriorityMark } from '../../shared/priority-mark';
import { SlaGauge } from '../../shared/sla-gauge';

interface QueueCell {
  label: string;
  value: number;
  view: string;
  tone?: 'warn' | 'bad';
}

const PRIORITY_COLOR: Record<Priority, string> = {
  URGENT: '#c2412d',
  HIGH: '#c27c0e',
  MEDIUM: '#1f5673',
  LOW: '#9aa9b2',
};

@Component({
  selector: 'qd-dashboard',
  imports: [RouterLink, Button, UIChart, Skeleton, Person, PriorityMark, SlaGauge],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class DashboardPage {
  private readonly api = inject(Api);
  private readonly notify = inject(Notify);
  protected readonly user = inject(AuthService).user;

  protected readonly data = signal<Dashboard | null>(null);
  protected readonly loading = signal(false);

  protected readonly today = new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'long' }).format(new Date());
  protected readonly updatedAt = computed(() => (this.data() ? formatTime(this.data()!.generatedAt) : ''));
  protected readonly priorityLabel = PRIORITY_LABEL;
  protected readonly categoryLabel = CATEGORY_LABEL;
  protected readonly priorityColor = PRIORITY_COLOR;

  protected readonly queue = computed<QueueCell[]>(() => {
    const k = this.data()?.kpis;
    if (!k) return [];
    return [
      { label: 'Open tickets', value: k.openTickets, view: 'open' },
      { label: 'Unassigned', value: k.unassigned, view: 'unassigned', tone: k.unassigned > 0 ? 'warn' : undefined },
      { label: 'Close to deadline', value: k.atRisk, view: 'at-risk', tone: k.atRisk > 0 ? 'warn' : undefined },
      { label: 'Past deadline', value: k.breachedOpen, view: 'overdue', tone: k.breachedOpen > 0 ? 'bad' : undefined },
      { label: 'Assigned to you', value: k.myOpen, view: 'mine' },
    ];
  });

  protected readonly resolution = computed(() => {
    const k = this.data()?.kpis;
    if (!k) return null;
    const now = k.last30Days;
    const before = k.previous30Days;
    const delta = (a?: number, b?: number) => (a == null || b == null ? null : Math.round((a - b) * 10) / 10);
    return {
      compliance: now.slaCompliancePct,
      complianceDelta: delta(now.slaCompliancePct, before.slaCompliancePct),
      median: now.medianResolutionHours,
      medianDelta: delta(now.medianResolutionHours, before.medianResolutionHours),
      resolved: now.resolved,
      resolvedBefore: before.resolved,
    };
  });

  /** Average intake and output on working days, leaving out today because it is not over yet. */
  protected readonly pace = computed(() => {
    const days = (this.data()?.trend ?? []).slice(0, -1).filter((d) => {
      const weekday = new Date(`${d.day}T12:00:00Z`).getUTCDay();
      return weekday !== 0 && weekday !== 6;
    });
    if (!days.length) return null;
    const avg = (pick: (d: DayStats) => number) => Math.round(days.reduce((sum, d) => sum + pick(d), 0) / days.length);
    return { created: avg((d) => d.created), resolved: avg((d) => d.resolved) };
  });

  protected readonly priorityTotal = computed(() => (this.data()?.openByPriority ?? []).reduce((s, p) => s + p.count, 0));
  protected readonly categoryMax = computed(() => Math.max(1, ...(this.data()?.openByCategory ?? []).map((c) => c.count)));
  protected readonly workloadMax = computed(() => Math.max(1, ...(this.data()?.workload ?? []).map((w) => w.open)));

  protected readonly chartData = computed((): ChartData<'bar' | 'line'> => {
    const trend = this.data()?.trend ?? [];
    return {
      labels: trend.map((d) => formatShortDay(d.day)),
      datasets: [
        {
          type: 'bar' as const,
          label: 'Created',
          data: trend.map((d) => d.created),
          backgroundColor: '#b7ccd8',
          hoverBackgroundColor: '#9dbaca',
          borderRadius: 3,
          barPercentage: 0.72,
          order: 2,
        },
        {
          type: 'line' as const,
          label: 'Resolved',
          data: trend.map((d) => d.resolved),
          borderColor: '#1f5673',
          backgroundColor: '#1f5673',
          borderWidth: 2,
          pointRadius: 0,
          pointHoverRadius: 4,
          tension: 0.3,
          order: 1,
        },
      ],
    };
  });

  protected readonly chartOptions: ChartOptions<'bar'> = {
    maintainAspectRatio: false,
    interaction: { mode: 'index', intersect: false },
    plugins: {
      legend: { display: false },
      tooltip: { padding: 10, boxPadding: 4, titleFont: { weight: 600 } },
    },
    scales: {
      x: {
        grid: { display: false },
        border: { color: '#d9e1e4' },
        ticks: { color: '#71828d', maxRotation: 0, autoSkip: true, maxTicksLimit: 8, font: { size: 11 } },
      },
      y: {
        beginAtZero: true,
        grid: { color: '#edf1f2' },
        border: { display: false },
        ticks: { color: '#71828d', precision: 0, font: { size: 11 } },
      },
    },
  };

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.api.dashboard().subscribe({
      next: (d) => {
        this.data.set(d);
        this.loading.set(false);
      },
      error: (e) => {
        this.loading.set(false);
        this.notify.error(e);
      },
    });
  }

  protected firstName(): string {
    return this.user()?.fullName.split(' ')[0] ?? '';
  }

  protected pct(count: number, total: number): number {
    return total === 0 ? 0 : (count / total) * 100;
  }

  protected signed(value: number): string {
    return value > 0 ? `+${value}` : `${value}`;
  }
}
