import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { Button } from 'primeng/button';
import { DatePicker } from 'primeng/datepicker';
import { IconField } from 'primeng/iconfield';
import { InputIcon } from 'primeng/inputicon';
import { InputText } from 'primeng/inputtext';
import { MultiSelect } from 'primeng/multiselect';
import { Select } from 'primeng/select';
import { TableLazyLoadEvent, TableModule } from 'primeng/table';
import { Tooltip } from 'primeng/tooltip';
import { debounceTime, distinctUntilChanged, Subject, switchMap, tap } from 'rxjs';
import { Api, saveBlob } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { Clock } from '../../core/clock';
import { formatDateTime, formatRelative, plural } from '../../core/format';
import { CATEGORY_LABEL, options, PRIORITY_LABEL, STATUS_LABEL } from '../../core/labels';
import { Lookups } from '../../core/lookups';
import { Category, Priority, TicketDetail, TicketQuery, TicketStatus, TicketSummary } from '../../core/models';
import { Notify } from '../../core/notify';
import { Person } from '../../shared/person';
import { PriorityMark } from '../../shared/priority-mark';
import { SlaGauge } from '../../shared/sla-gauge';
import { StatusPill } from '../../shared/status-pill';
import { NewTicketDialog } from './new-ticket';

type ViewId = 'open' | 'unassigned' | 'mine' | 'at-risk' | 'overdue' | 'all';

const ACTIVE: TicketStatus[] = ['NEW', 'OPEN', 'PENDING'];
const VIEWS: { id: ViewId; label: string }[] = [
  { id: 'open', label: 'Open' },
  { id: 'unassigned', label: 'Unassigned' },
  { id: 'at-risk', label: 'Close to deadline' },
  { id: 'overdue', label: 'Past deadline' },
  { id: 'mine', label: 'Assigned to me' },
  { id: 'all', label: 'All tickets' },
];
const DEFAULT_SORT = 'createdAt,desc';

/** Everything the list shows is described by the URL, so views can be linked, bookmarked and shared. */
interface ListState {
  view: ViewId;
  q: string;
  status: TicketStatus[];
  priority: Priority[];
  category: Category[];
  customer?: number;
  assignee?: number;
  from?: string;
  to?: string;
  page: number;
  size: number;
  sort: string;
}

@Component({
  selector: 'qd-tickets',
  imports: [
    FormsModule, RouterLink, TableModule, Button, InputText, IconField, InputIcon, MultiSelect, Select, DatePicker,
    Tooltip, PriorityMark, StatusPill, Person, SlaGauge, NewTicketDialog,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './tickets.html',
  styleUrl: './tickets.scss',
})
export class TicketsPage {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly notify = inject(Notify);
  private readonly auth = inject(AuthService);
  private readonly clock = inject(Clock);
  protected readonly lookups = inject(Lookups);

  protected readonly views = VIEWS;
  protected readonly statusOptions = options(STATUS_LABEL);
  protected readonly priorityOptions = options(PRIORITY_LABEL);
  protected readonly categoryOptions = options(CATEGORY_LABEL);
  protected readonly sizes = [25, 50, 100];
  protected readonly today = new Date();

  protected readonly state = signal<ListState>(parse(this.route.snapshot.queryParamMap));
  protected readonly rows = signal<TicketSummary[]>([]);
  protected readonly total = signal(0);
  protected readonly loading = signal(true);
  protected readonly exporting = signal(false);
  protected readonly creating = signal(false);

  protected search = this.state().q;
  protected range: Date[] | null = toRange(this.state());
  private readonly searchInput = new Subject<string>();

  protected readonly peopleOptions = computed(() =>
    this.lookups.people().map((p) => ({ id: p.id, label: p.active ? p.fullName : `${p.fullName} (deactivated)` })),
  );

  protected readonly first = computed(() => this.state().page * this.state().size);
  protected readonly sortField = computed(() => this.state().sort.split(',')[0]);
  protected readonly sortOrder = computed(() => (this.state().sort.endsWith(',asc') ? 1 : -1));
  protected readonly showStatusFilter = computed(() => this.state().view === 'all');
  protected readonly showAssigneeFilter = computed(() => !['mine', 'unassigned'].includes(this.state().view));
  protected readonly hasFilters = computed(() => {
    const s = this.state();
    return !!(s.q || s.status.length || s.priority.length || s.category.length || s.customer || s.assignee || s.from);
  });
  protected readonly summary = computed(() => plural(this.total(), 'ticket'));

  constructor() {
    const destroyRef = inject(DestroyRef);

    this.route.queryParamMap
      .pipe(
        tap((params) => {
          this.state.set(parse(params));
          this.loading.set(true);
        }),
        switchMap(() => this.api.tickets(this.query())),
        takeUntilDestroyed(destroyRef),
      )
      .subscribe({
        next: (page) => {
          this.rows.set(page.items);
          this.total.set(page.totalItems);
          this.loading.set(false);
        },
        error: (e) => {
          this.loading.set(false);
          this.notify.error(e);
        },
      });

    this.searchInput
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(destroyRef))
      .subscribe((q) => this.update({ q }));
  }

  // --- interactions ------------------------------------------------------------

  protected setView(view: ViewId): void {
    this.update({ view, status: [], assignee: view === 'mine' || view === 'unassigned' ? undefined : this.state().assignee });
  }

  protected onSearch(value: string): void {
    this.searchInput.next(value.trim());
  }

  protected update(change: Partial<ListState>, keepPage = false): void {
    const next = { ...this.state(), ...change };
    if (!keepPage) next.page = 0;
    this.router.navigate([], { relativeTo: this.route, queryParams: serialize(next), replaceUrl: true });
  }

  protected onRange(): void {
    const [from, to] = this.range ?? [];
    if (from && to) {
      this.update({ from: isoDay(from), to: isoDay(to) });
    } else if (!from) {
      this.update({ from: undefined, to: undefined });
    }
  }

  protected onLazy(event: TableLazyLoadEvent): void {
    const s = this.state();
    const size = event.rows ?? s.size;
    const page = Math.floor((event.first ?? 0) / size);
    const field = typeof event.sortField === 'string' ? event.sortField : this.sortField();
    const sort = `${field},${event.sortOrder === 1 ? 'asc' : 'desc'}`;
    if (page === s.page && size === s.size && sort === s.sort) return;
    this.update({ page: sort === s.sort ? page : 0, size, sort }, true);
  }

  protected clearFilters(): void {
    this.search = '';
    this.range = null;
    this.update({ q: '', status: [], priority: [], category: [], customer: undefined, assignee: undefined, from: undefined, to: undefined });
  }

  protected open(ticket: TicketSummary): void {
    this.router.navigate(['/tickets', ticket.id]);
  }

  protected opened(ticket: TicketDetail): void {
    this.router.navigate(['/tickets', ticket.id]);
  }

  protected export(): void {
    this.exporting.set(true);
    this.api.exportTickets(this.query()).subscribe({
      next: (blob) => {
        this.exporting.set(false);
        saveBlob(blob, `quaydesk-tickets-${isoDay(new Date())}.csv`);
      },
      error: (e) => {
        this.exporting.set(false);
        this.notify.error(e);
      },
    });
  }

  protected relative(iso: string): string {
    return formatRelative(iso, this.clock.now());
  }

  protected full(iso: string): string {
    return formatDateTime(iso);
  }

  // --- query building --------------------------------------------------------------

  private query(): TicketQuery {
    const s = this.state();
    const me = this.auth.user()?.id;
    const q: TicketQuery = {
      q: s.q || undefined,
      priority: s.priority,
      category: s.category,
      customerId: s.customer,
      assigneeId: s.assignee,
      createdFrom: s.from,
      createdTo: s.to,
      page: s.page,
      size: s.size,
      sort: s.sort,
    };
    switch (s.view) {
      case 'open':
        return { ...q, status: ACTIVE };
      case 'unassigned':
        return { ...q, status: ACTIVE, unassigned: true, assigneeId: undefined };
      case 'mine':
        return { ...q, status: ACTIVE, assigneeId: me };
      case 'at-risk':
        return { ...q, due: 'AT_RISK' };
      case 'overdue':
        return { ...q, due: 'OVERDUE' };
      default:
        return { ...q, status: s.status };
    }
  }
}

// --- URL <-> state -----------------------------------------------------------------

function parse(p: ParamMap): ListState {
  const list = <T extends string>(key: string) => (p.get(key) ? (p.get(key)!.split(',') as T[]) : []);
  const num = (key: string) => (p.get(key) ? Number(p.get(key)) : undefined);
  const view = (p.get('view') as ViewId) ?? 'open';
  return {
    view: VIEWS.some((v) => v.id === view) ? view : 'open',
    q: p.get('q') ?? '',
    status: list<TicketStatus>('status'),
    priority: list<Priority>('priority'),
    category: list<Category>('category'),
    customer: num('customer'),
    assignee: num('assignee'),
    from: p.get('from') ?? undefined,
    to: p.get('to') ?? undefined,
    page: num('page') ?? 0,
    size: num('size') ?? 25,
    sort: p.get('sort') ?? DEFAULT_SORT,
  };
}

function serialize(s: ListState): Record<string, string | number | null> {
  return {
    view: s.view === 'open' ? null : s.view,
    q: s.q || null,
    status: s.status.length ? s.status.join(',') : null,
    priority: s.priority.length ? s.priority.join(',') : null,
    category: s.category.length ? s.category.join(',') : null,
    customer: s.customer ?? null,
    assignee: s.assignee ?? null,
    from: s.from ?? null,
    to: s.to ?? null,
    page: s.page || null,
    size: s.size === 25 ? null : s.size,
    sort: s.sort === DEFAULT_SORT ? null : s.sort,
  };
}

function toRange(s: ListState): Date[] | null {
  return s.from && s.to ? [new Date(s.from), new Date(s.to)] : null;
}

function isoDay(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}
