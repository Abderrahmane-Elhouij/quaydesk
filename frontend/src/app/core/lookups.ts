import { computed, inject, Injectable, signal } from '@angular/core';
import { Api } from './api';
import { CustomerOption, DirectoryEntry } from './models';

/** Customers and team members for pickers. Loaded once per session, refreshed when the team changes. */
@Injectable({ providedIn: 'root' })
export class Lookups {
  private readonly api = inject(Api);
  private loaded = false;

  readonly customers = signal<CustomerOption[]>([]);
  readonly people = signal<DirectoryEntry[]>([]);
  readonly activePeople = computed(() => this.people().filter((p) => p.active));

  ensureLoaded(): void {
    if (this.loaded) return;
    this.loaded = true;
    this.api.customers().subscribe((c) => this.customers.set(c));
    this.refreshPeople();
  }

  refreshPeople(): void {
    this.api.directory().subscribe((p) => this.people.set(p));
  }
}
