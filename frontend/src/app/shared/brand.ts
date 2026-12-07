import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** The Quaydesk mark: a mooring ring with a rope end, and the wordmark. */
@Component({
  selector: 'qd-brand',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span class="brand" [class.light]="light()">
      <svg viewBox="0 0 32 32" width="28" height="28" aria-hidden="true">
        <rect width="32" height="32" rx="7" class="tile" />
        <circle cx="15" cy="15" r="7.5" fill="none" stroke="#fff" stroke-width="3.2" />
        <path d="M19.5 19.5 25 25" stroke="#7fd1b9" stroke-width="3.2" stroke-linecap="round" />
      </svg>
      <span class="word">Quaydesk</span>
    </span>
  `,
  styles: `
    .brand { display: inline-flex; align-items: center; gap: 10px; }
    .tile { fill: var(--qd-harbor); }
    .word { font-size: 1.15rem; font-weight: 720; letter-spacing: -0.02em; color: var(--qd-ink); }
    .light .word { color: #fff; }
  `,
})
export class Brand {
  readonly light = input(false);
}
