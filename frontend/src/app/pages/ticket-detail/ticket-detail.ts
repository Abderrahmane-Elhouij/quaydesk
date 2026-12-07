import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { Button } from 'primeng/button';
import { Select } from 'primeng/select';
import { Skeleton } from 'primeng/skeleton';
import { Textarea } from 'primeng/textarea';
import { Observable } from 'rxjs';
import { Api } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { Clock } from '../../core/clock';
import { formatDateTime, formatRelative } from '../../core/format';
import { CATEGORY_LABEL, CHANNEL_LABEL, PRIORITY_LABEL, STATUS_LABEL, TIER_LABEL, options } from '../../core/labels';
import { Lookups } from '../../core/lookups';
import { Activity, ActivityType, Priority, TicketDetail, TicketStatus } from '../../core/models';
import { Notify } from '../../core/notify';
import { Person } from '../../shared/person';
import { PriorityMark } from '../../shared/priority-mark';
import { SlaGauge } from '../../shared/sla-gauge';
import { StatusPill } from '../../shared/status-pill';

const ACTIVITY_ICON: Record<ActivityType, string> = {
  CREATED: 'pi pi-inbox',
  IMPORTED: 'pi pi-upload',
  COMMENT: 'pi pi-comment',
  STATUS: 'pi pi-arrow-right-arrow-left',
  PRIORITY: 'pi pi-sort-amount-up',
  ASSIGNMENT: 'pi pi-user',
  SLA: 'pi pi-exclamation-triangle',
  SYSTEM: 'pi pi-cog',
};

@Component({
  selector: 'qd-ticket-detail',
  imports: [FormsModule, RouterLink, Button, Select, Textarea, Skeleton, StatusPill, PriorityMark, Person, SlaGauge],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './ticket-detail.html',
  styleUrl: './ticket-detail.scss',
})
export class TicketDetailPage {
  private readonly api = inject(Api);
  private readonly notify = inject(Notify);
  private readonly clock = inject(Clock);
  private readonly title = inject(Title);
  private readonly auth = inject(AuthService);
  protected readonly lookups = inject(Lookups);

  /** Route parameter, bound by the router. */
  readonly id = input.required<string>();

  protected readonly ticket = signal<TicketDetail | null>(null);
  protected readonly notFound = signal(false);
  protected readonly busy = signal<string | null>(null);
  protected note = '';

  protected readonly categoryLabel = CATEGORY_LABEL;
  protected readonly channelLabel = CHANNEL_LABEL;
  protected readonly tierLabel = TIER_LABEL;
  protected readonly activityIcon = ACTIVITY_ICON;
  protected readonly priorityOptions = options(PRIORITY_LABEL);

  protected readonly statusOptions = computed(() => {
    const t = this.ticket();
    if (!t) return [];
    return [t.status, ...t.nextStatuses].map((s) => ({ value: s, label: STATUS_LABEL[s] }));
  });

  protected readonly reassignOptions = computed(() =>
    this.lookups.activePeople().filter((p) => p.id !== this.ticket()?.assignee?.id),
  );

  protected readonly assignedToMe = computed(() => this.ticket()?.assignee?.id === this.auth.user()?.id);

  constructor() {
    effect(() => this.load(Number(this.id())));
  }

  private load(id: number): void {
    this.notFound.set(false);
    this.api.ticket(id).subscribe({
      next: (t) => this.show(t),
      error: (e) => {
        if (e.status === 404) this.notFound.set(true);
        else this.notify.error(e);
      },
    });
  }

  private show(t: TicketDetail): void {
    this.ticket.set(t);
    this.title.setTitle(`${t.reference} ${t.subject} – Quaydesk`);
  }

  protected changeStatus(status: TicketStatus): void {
    const t = this.ticket()!;
    if (status === t.status) return;
    this.run('status', this.api.updateTicket(t.id, { status }), `Moved to ${STATUS_LABEL[status].toLowerCase()}`);
  }

  protected changePriority(priority: Priority): void {
    const t = this.ticket()!;
    if (priority === t.priority) return;
    this.run('priority', this.api.updateTicket(t.id, { priority }), `Priority set to ${PRIORITY_LABEL[priority].toLowerCase()}`);
  }

  protected pickUp(): void {
    this.run('assign', this.api.assignTicket(this.ticket()!.id, this.auth.user()!.id), 'You picked up this ticket');
  }

  protected release(): void {
    this.run('assign', this.api.assignTicket(this.ticket()!.id, null), 'Back in the queue');
  }

  protected reassign(userId: number | null): void {
    if (userId == null) return;
    this.run('assign', this.api.assignTicket(this.ticket()!.id, userId), 'Reassigned');
  }

  protected addNote(): void {
    const text = this.note.trim();
    if (!text) return;
    this.run('note', this.api.addNote(this.ticket()!.id, text), 'Note added', () => (this.note = ''));
  }

  private run(what: string, call: Observable<TicketDetail>, done: string, after?: () => void): void {
    const previous = this.ticket();
    this.busy.set(what);
    call.subscribe({
      next: (t) => {
        this.busy.set(null);
        this.show(t);
        this.notify.success(done);
        after?.();
      },
      error: (e) => {
        this.busy.set(null);
        this.ticket.set(previous ? { ...previous } : null); // snaps selects back to the saved value
        this.notify.error(e);
      },
    });
  }

  protected when(iso: string | undefined): string {
    return formatDateTime(iso);
  }

  protected ago(iso: string): string {
    return formatRelative(iso, this.clock.now());
  }

  protected isNote(a: Activity): boolean {
    return a.type === 'COMMENT';
  }
}
