import { DestroyRef, inject, Injectable, signal } from '@angular/core';

/** A shared "now" that ticks every 30 seconds, so SLA countdowns stay current without reloading. */
@Injectable({ providedIn: 'root' })
export class Clock {
  readonly now = signal(Date.now());

  constructor() {
    const timer = setInterval(() => this.now.set(Date.now()), 30_000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }
}
