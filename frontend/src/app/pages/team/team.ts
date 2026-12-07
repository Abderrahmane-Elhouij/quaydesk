import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { ConfirmationService } from 'primeng/api';
import { Button } from 'primeng/button';
import { ConfirmDialog } from 'primeng/confirmdialog';
import { Dialog } from 'primeng/dialog';
import { InputText } from 'primeng/inputtext';
import { Select } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { Tooltip } from 'primeng/tooltip';
import { Api } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { formatDate, plural } from '../../core/format';
import { options, ROLE_LABEL } from '../../core/labels';
import { Lookups } from '../../core/lookups';
import { Role, TeamMember } from '../../core/models';
import { Notify } from '../../core/notify';
import { Person } from '../../shared/person';

@Component({
  selector: 'qd-team',
  imports: [FormsModule, ReactiveFormsModule, TableModule, Button, Dialog, InputText, Select, ConfirmDialog, Tooltip, Person],
  providers: [ConfirmationService],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './team.html',
  styleUrl: './team.scss',
})
export class TeamPage {
  private readonly api = inject(Api);
  private readonly notify = inject(Notify);
  private readonly confirm = inject(ConfirmationService);
  private readonly lookups = inject(Lookups);
  private readonly me = inject(AuthService).user;

  protected readonly members = signal<TeamMember[]>([]);
  protected readonly loading = signal(true);
  protected readonly adding = signal(false);
  protected readonly saving = signal(false);
  protected readonly changing = signal<number | null>(null);
  protected readonly roleOptions = options(ROLE_LABEL);

  protected readonly activeCount = computed(() => this.members().filter((m) => m.active).length);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    fullName: ['', [Validators.required, Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email]],
    role: ['AGENT' as Role, Validators.required],
    password: ['', [Validators.required, Validators.minLength(8)]],
  });

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.team().subscribe({
      next: (m) => {
        this.members.set(m);
        this.loading.set(false);
      },
      error: (e) => {
        this.loading.set(false);
        this.notify.error(e);
      },
    });
  }

  protected role(r: Role): string {
    return ROLE_LABEL[r];
  }

  protected isMe(member: TeamMember): boolean {
    return member.id === this.me()?.id;
  }

  protected joined(iso: string): string {
    return formatDate(iso);
  }

  protected changeRole(member: TeamMember, role: Role): void {
    if (role === member.role) return;
    this.apply(member, { role }, `${member.fullName} is now ${ROLE_LABEL[role].toLowerCase()}`);
  }

  protected toggleActive(member: TeamMember): void {
    if (!member.active) {
      this.apply(member, { active: true }, `${member.fullName} can sign in again`);
      return;
    }
    const tickets = member.openTickets;
    this.confirm.confirm({
      header: `Deactivate ${member.fullName}?`,
      message:
        tickets > 0
          ? `${member.fullName} will no longer be able to sign in, and their ${plural(tickets, 'open ticket')} will go back to the unassigned queue.`
          : `${member.fullName} will no longer be able to sign in. Their ticket history is kept.`,
      acceptLabel: 'Deactivate',
      rejectLabel: 'Cancel',
      acceptButtonProps: { severity: 'danger' },
      rejectButtonProps: { severity: 'secondary', text: true },
      accept: () => this.apply(member, { active: false }, `${member.fullName} was deactivated`),
    });
  }

  private apply(member: TeamMember, change: { role?: Role; active?: boolean }, done: string): void {
    this.changing.set(member.id);
    this.api.updateTeamMember(member.id, change).subscribe({
      next: (result) => {
        this.changing.set(null);
        this.members.update((list) => list.map((m) => (m.id === member.id ? result.user : m)));
        this.lookups.refreshPeople();
        this.notify.success(
          done,
          result.releasedTickets ? `${plural(result.releasedTickets, 'ticket')} went back to the queue.` : undefined,
        );
      },
      error: (e) => {
        this.changing.set(null);
        this.members.update((list) => [...list]); // snap the role picker back
        this.notify.error(e);
      },
    });
  }

  protected openAdd(): void {
    this.form.reset({ role: 'AGENT' });
    this.adding.set(true);
  }

  protected add(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    this.api.addTeamMember(this.form.getRawValue()).subscribe({
      next: (member) => {
        this.saving.set(false);
        this.adding.set(false);
        this.members.update((list) => [...list, member].sort((a, b) => a.fullName.localeCompare(b.fullName)));
        this.lookups.refreshPeople();
        this.notify.success(`Added ${member.fullName}`, 'They can sign in with the password you set.');
      },
      error: (e) => {
        this.saving.set(false);
        this.notify.error(e);
      },
    });
  }

  protected invalid(name: 'fullName' | 'email' | 'password'): boolean {
    const c = this.form.controls[name];
    return c.invalid && c.touched;
  }
}
