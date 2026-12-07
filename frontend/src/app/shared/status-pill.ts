import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { STATUS_LABEL } from '../core/labels';
import { TicketStatus } from '../core/models';

@Component({
  selector: 'qd-status',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="pill" [class]="'s-' + status().toLowerCase()">{{ label() }}</span>`,
  styles: `
    .pill {
      display: inline-block;
      padding: 1px 9px;
      border-radius: 999px;
      font-size: var(--qd-text-xs);
      font-weight: 650;
      line-height: 1.6;
      white-space: nowrap;
      border: 1px solid transparent;
    }
    .s-new { background: var(--qd-harbor); color: #fff; }
    .s-open { background: var(--qd-harbor-soft); color: var(--qd-harbor); }
    .s-pending { background: var(--qd-paper); color: var(--qd-ink-muted); border-color: var(--qd-line); border-style: dashed; }
    .s-resolved { background: var(--qd-ok-soft); color: var(--qd-ok); }
    .s-closed { background: var(--qd-line-soft); color: var(--qd-ink-faint); }
  `,
})
export class StatusPill {
  readonly status = input.required<TicketStatus>();
  protected readonly label = computed(() => STATUS_LABEL[this.status()]);
}
