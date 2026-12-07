import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Button } from 'primeng/button';
import { TableLazyLoadEvent, TableModule } from 'primeng/table';
import { Api } from '../../core/api';
import { Clock } from '../../core/clock';
import { formatDateTime, formatRelative } from '../../core/format';
import { RESULT_LABEL, TRIGGER_LABEL } from '../../core/labels';
import { Job, JobRun, JobStatus, JobTrigger } from '../../core/models';
import { Notify } from '../../core/notify';

@Component({
  selector: 'qd-jobs',
  imports: [Button, TableModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './jobs.html',
  styleUrl: './jobs.scss',
})
export class JobsPage {
  private readonly api = inject(Api);
  private readonly notify = inject(Notify);
  private readonly clock = inject(Clock);

  protected readonly jobs = signal<Job[]>([]);
  protected readonly runs = signal<JobRun[]>([]);
  protected readonly totalRuns = signal(0);
  protected readonly loadingRuns = signal(false);
  protected readonly running = signal<string | null>(null);
  protected readonly page = signal(0);
  protected readonly pageSize = 12;

  private readonly titles = new Map<string, string>();

  constructor() {
    this.loadJobs();
    this.loadRuns(0);
  }

  protected loadJobs(): void {
    this.api.jobs().subscribe({
      next: (jobs) => {
        jobs.forEach((j) => this.titles.set(j.name, j.title));
        this.jobs.set(jobs);
      },
      error: (e) => this.notify.error(e),
    });
  }

  protected onPage(event: TableLazyLoadEvent): void {
    const page = Math.floor((event.first ?? 0) / this.pageSize);
    if (page !== this.page()) this.loadRuns(page);
  }

  private loadRuns(page: number): void {
    this.loadingRuns.set(true);
    this.api.jobRuns(page, this.pageSize).subscribe({
      next: (result) => {
        this.page.set(page);
        this.runs.set(result.items);
        this.totalRuns.set(result.totalItems);
        this.loadingRuns.set(false);
      },
      error: (e) => {
        this.loadingRuns.set(false);
        this.notify.error(e);
      },
    });
  }

  protected runNow(job: Job): void {
    this.running.set(job.name);
    this.api.runJob(job.name).subscribe({
      next: (run) => {
        this.running.set(null);
        if (run.status === 'SUCCEEDED') {
          this.notify.success(`${job.title} finished`, run.message);
        } else {
          this.notify.error({ title: `${job.title}: ${run.status.toLowerCase()}`, detail: run.message });
        }
        this.loadJobs();
        this.loadRuns(0);
      },
      error: (e) => {
        this.running.set(null);
        this.notify.error(e);
      },
    });
  }

  /** Turns the cron expressions this app uses into words; anything else is shown as is. */
  protected schedule(cron: string): string {
    const [sec, min, hour, dom, mon, dow] = cron.split(' ');
    const rest = dom === '*' && mon === '*' && dow === '*';
    if (sec === '0' && rest && hour === '*' && min.startsWith('*/')) {
      return `Every ${min.slice(2)} minutes`;
    }
    if (sec === '0' && rest && /^\d+$/.test(min) && /^\d+$/.test(hour)) {
      return `Every day at ${hour.padStart(2, '0')}:${min.padStart(2, '0')} UTC`;
    }
    return cron;
  }

  protected trigger(t: JobTrigger): string {
    return TRIGGER_LABEL[t];
  }

  protected result(s: JobStatus): string {
    return RESULT_LABEL[s];
  }

  protected title(name: string): string {
    return this.titles.get(name) ?? name;
  }

  protected when(iso: string | undefined): string {
    return formatDateTime(iso);
  }

  protected ago(iso: string): string {
    return formatRelative(iso, this.clock.now());
  }

  protected duration(ms: number | undefined): string {
    if (ms == null) return '';
    return ms < 1000 ? `${ms} ms` : `${(ms / 1000).toFixed(1)} s`;
  }

  protected inFuture(iso: string): string {
    const diff = new Date(iso).getTime() - this.clock.now();
    if (diff < 60_000) return 'in under a minute';
    if (diff < 3_600_000) return `in ${Math.round(diff / 60_000)} min`;
    return `in ${Math.round(diff / 3_600_000)} h`;
  }
}
