import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { Clock } from '../core/clock';
import { formatDateTime, formatDuration } from '../core/format';
import { PRIORITY_LABEL, PRIORITY_TARGET_HOURS } from '../core/labels';
import { Priority, SlaState } from '../core/models';

/**
 * How much of the resolution target a ticket has used. The fill grows from creation to the due time;
 * the small tick marks where the ticket becomes "at risk" (the last fifth of the target, at least one hour).
 */
@Component({
  selector: 'qd-sla',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="sla" [class]="'tone-' + tone()" [class.large]="size() === 'large'">
      @if (size() === 'large') {
        <div class="headline">
          <strong>{{ text() }}</strong>
          <span class="muted">{{ dueLine() }}</span>
        </div>
      }
      <div class="track" role="meter" [attr.aria-valuenow]="usedPct()" aria-valuemin="0" aria-valuemax="100"
           [attr.aria-label]="'Resolution target used: ' + text()">
        <div class="fill" [style.width.%]="fillPct()"></div>
        @if (active()) {
          <span class="tick" [style.left.%]="warnPct()"></span>
        }
      </div>
      @if (size() === 'large') {
        <p class="target faint">{{ targetLine() }}</p>
      } @else {
        <span class="text num">{{ text() }}</span>
      }
    </div>
  `,
  styles: `
    :host { display: block; }
    .sla { display: grid; grid-template-columns: 64px auto; align-items: center; gap: 10px; }
    .track { position: relative; height: 6px; border-radius: 3px; background: var(--qd-line-soft); overflow: visible; }
    .fill { height: 100%; border-radius: 3px; background: var(--tone); transition: width 400ms ease-out; }
    .tick { position: absolute; top: -3px; width: 2px; height: 12px; border-radius: 1px; background: var(--qd-ink-faint); opacity: 0.55; }
    .text { font-size: var(--qd-text-sm); white-space: nowrap; color: var(--tone-text); font-weight: 600; }
    .tone-ok { --tone: var(--qd-ok); --tone-text: var(--qd-ink-muted); }
    .tone-warn { --tone: var(--qd-warn); --tone-text: var(--qd-warn); }
    .tone-bad { --tone: var(--qd-bad); --tone-text: var(--qd-bad); }
    .tone-done { --tone: var(--qd-done); --tone-text: var(--qd-ink-faint); }
    .tone-done .text { font-weight: 500; }

    .large { grid-template-columns: 1fr; gap: 8px; }
    .large .track { height: 10px; border-radius: 5px; }
    .large .fill { border-radius: 5px; }
    .large .tick { top: -4px; height: 18px; }
    .headline { display: flex; flex-direction: column; gap: 2px; }
    .headline strong { font-size: var(--qd-text-xl); color: var(--tone-text); }
    .tone-ok .headline strong { color: var(--qd-ok); }
    .target { font-size: var(--qd-text-sm); }
  `,
})
export class SlaGauge {
  private readonly clock = inject(Clock);

  readonly createdAt = input.required<string>();
  readonly dueAt = input.required<string>();
  readonly resolvedAt = input<string | undefined>();
  readonly priority = input.required<Priority>();
  readonly state = input.required<SlaState>();
  readonly size = input<'row' | 'large'>('row');

  protected readonly active = computed(() => !this.resolvedAt());

  private readonly end = computed(() =>
    this.resolvedAt() ? new Date(this.resolvedAt()!).getTime() : this.clock.now(),
  );
  private readonly due = computed(() => new Date(this.dueAt()).getTime());

  protected readonly usedPct = computed(() => {
    const created = new Date(this.createdAt()).getTime();
    const span = this.due() - created;
    return span <= 0 ? 100 : Math.round(((this.end() - created) / span) * 100);
  });

  protected readonly fillPct = computed(() => Math.min(100, Math.max(2, this.usedPct())));

  protected readonly warnPct = computed(() => {
    const target = PRIORITY_TARGET_HOURS[this.priority()];
    return Math.round((1 - Math.max(1, target / 5) / target) * 100);
  });

  protected readonly tone = computed(() => {
    switch (this.state()) {
      case 'ON_TRACK':
        return 'ok';
      case 'AT_RISK':
        return 'warn';
      case 'BREACHED':
        return 'bad';
      default:
        return 'done';
    }
  });

  protected readonly text = computed(() => {
    const diff = this.due() - this.end();
    if (this.resolvedAt()) {
      return diff >= 0 ? 'Met' : `Missed by ${formatDuration(diff)}`;
    }
    return diff > 0 ? `${formatDuration(diff)} left` : `${formatDuration(diff)} overdue`;
  });

  protected readonly dueLine = computed(() =>
    this.resolvedAt() ? `Was due ${formatDateTime(this.dueAt())}` : `Due ${formatDateTime(this.dueAt())}`,
  );

  protected readonly targetLine = computed(() => {
    const p = this.priority();
    return `${PRIORITY_LABEL[p]} priority tickets should be resolved within ${PRIORITY_TARGET_HOURS[p]} hours.`;
  });
}
