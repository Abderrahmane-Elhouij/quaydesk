import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { PRIORITY_LABEL } from '../core/labels';
import { Priority } from '../core/models';

const LEVEL: Record<Priority, number> = { LOW: 1, MEDIUM: 2, HIGH: 3, URGENT: 4 };

/** Four ascending bars, filled up to the priority level, plus the label. */
@Component({
  selector: 'qd-priority',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span class="mark" [class]="'p-' + priority().toLowerCase()">
      <svg viewBox="0 0 14 12" width="14" height="12" aria-hidden="true">
        @for (bar of bars; track bar) {
          <rect [attr.x]="bar * 3.6" [attr.y]="9 - bar * 3" width="2.6" [attr.height]="3 + bar * 3" rx="0.8"
                [class.on]="bar < level()" />
        }
      </svg>
      @if (showLabel()) {
        <span>{{ label() }}</span>
      }
    </span>
  `,
  styles: `
    .mark { display: inline-flex; align-items: center; gap: 7px; white-space: nowrap; }
    rect { fill: var(--qd-line); }
    rect.on { fill: var(--c); }
    .p-urgent { --c: var(--qd-bad); color: var(--qd-bad); font-weight: 600; }
    .p-high { --c: var(--qd-warn); }
    .p-medium { --c: var(--qd-harbor); }
    .p-low { --c: var(--qd-ink-faint); }
  `,
})
export class PriorityMark {
  readonly priority = input.required<Priority>();
  readonly showLabel = input(true);
  protected readonly bars = [0, 1, 2, 3];
  protected readonly level = computed(() => LEVEL[this.priority()]);
  protected readonly label = computed(() => PRIORITY_LABEL[this.priority()]);
}
