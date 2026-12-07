import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { initials } from '../core/format';

/** Initials avatar and name. Without a name it reads "Unassigned". */
@Component({
  selector: 'qd-person',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span class="person" [class.nobody]="!name()">
      <span class="avatar" [style.background]="color()" aria-hidden="true">{{ letters() }}</span>
      @if (showName()) {
        <span class="name">{{ name() ?? 'Unassigned' }}</span>
      }
    </span>
  `,
  styles: `
    .person { display: inline-flex; align-items: center; gap: 8px; min-width: 0; }
    .avatar {
      flex: none; display: grid; place-items: center;
      width: 24px; height: 24px; border-radius: 50%;
      font-size: 10px; font-weight: 700; color: #fff; letter-spacing: 0.02em;
    }
    .name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .nobody .avatar { background: transparent !important; border: 1.5px dashed var(--qd-ink-faint); }
    .nobody .name { color: var(--qd-ink-faint); }
  `,
})
export class Person {
  readonly name = input<string | undefined | null>();
  readonly showName = input(true);

  protected readonly letters = computed(() => initials(this.name() ?? undefined));

  /** A stable muted colour per person, picked from a small palette. */
  protected readonly color = computed(() => {
    const palette = ['#1f5673', '#2f7d62', '#7a5c8e', '#9a5b2e', '#3d6b8c', '#5f6f3a', '#8b4a5c', '#4a5d6b'];
    const name = this.name() ?? '';
    let hash = 0;
    for (const ch of name) hash = (hash * 31 + ch.charCodeAt(0)) >>> 0;
    return palette[hash % palette.length];
  });
}
