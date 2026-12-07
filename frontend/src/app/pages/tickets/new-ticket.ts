import { ChangeDetectionStrategy, Component, computed, inject, model, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Button } from 'primeng/button';
import { Checkbox } from 'primeng/checkbox';
import { Dialog } from 'primeng/dialog';
import { InputText } from 'primeng/inputtext';
import { Select } from 'primeng/select';
import { Textarea } from 'primeng/textarea';
import { Api } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { CATEGORY_LABEL, CHANNEL_LABEL, options, PRIORITY_LABEL, PRIORITY_TARGET_HOURS } from '../../core/labels';
import { Lookups } from '../../core/lookups';
import { Category, Channel, Priority, TicketDetail } from '../../core/models';
import { Notify } from '../../core/notify';

@Component({
  selector: 'qd-new-ticket',
  imports: [ReactiveFormsModule, Dialog, Button, InputText, Select, Textarea, Checkbox],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p-dialog header="New ticket" [(visible)]="visible" [modal]="true" [style]="{ width: '560px' }"
              [breakpoints]="{ '640px': '96vw' }" [draggable]="false" (onHide)="reset()">
      <form [formGroup]="form" (ngSubmit)="save()" id="new-ticket" novalidate>
        <div class="field">
          <label for="nt-subject">Subject</label>
          <input pInputText id="nt-subject" formControlName="subject" maxlength="160" fluid
                 placeholder="What does the customer need?" />
          @if (invalid('subject')) { <small class="error">Add a short subject.</small> }
        </div>

        <div class="field">
          <label for="nt-customer">Customer</label>
          <p-select inputId="nt-customer" formControlName="customerId" [options]="lookups.customers()"
                    optionLabel="name" optionValue="id" [filter]="true" filterBy="name"
                    placeholder="Choose a customer" appendTo="body" fluid />
          @if (invalid('customerId')) { <small class="error">Choose who raised the ticket.</small> }
        </div>

        <div class="row">
          <div class="field">
            <label for="nt-priority">Priority</label>
            <p-select inputId="nt-priority" formControlName="priority" [options]="priorities" optionLabel="label"
                      optionValue="value" appendTo="body" fluid />
          </div>
          <div class="field">
            <label for="nt-category">Category</label>
            <p-select inputId="nt-category" formControlName="category" [options]="categories" optionLabel="label"
                      optionValue="value" appendTo="body" fluid />
          </div>
          <div class="field">
            <label for="nt-channel">Received via</label>
            <p-select inputId="nt-channel" formControlName="channel" [options]="channels" optionLabel="label"
                      optionValue="value" appendTo="body" fluid />
          </div>
        </div>
        <p class="hint faint">{{ targetHint() }}</p>

        <div class="field">
          <label for="nt-description">Details <span class="faint">(optional)</span></label>
          <textarea pTextarea id="nt-description" formControlName="description" rows="4" fluid
                    placeholder="Steps, error messages, who is affected"></textarea>
        </div>

        @if (isLead()) {
          <div class="field">
            <label for="nt-assignee">Assign to <span class="faint">(optional)</span></label>
            <p-select inputId="nt-assignee" formControlName="assigneeId" [options]="lookups.activePeople()"
                      optionLabel="fullName" optionValue="id" [showClear]="true" placeholder="Leave in the queue"
                      appendTo="body" fluid />
          </div>
        } @else {
          <label class="check">
            <p-checkbox formControlName="assignToMe" [binary]="true" inputId="nt-mine" />
            <span>Assign it to me</span>
          </label>
        }
      </form>

      <ng-template #footer>
        <p-button label="Cancel" severity="secondary" [text]="true" (onClick)="visible.set(false)" />
        <p-button label="Create ticket" [loading]="saving()" (onClick)="save()" />
      </ng-template>
    </p-dialog>
  `,
  styles: `
    form { display: grid; gap: 14px; padding-top: 4px; }
    .field { display: grid; gap: 6px; min-width: 0; }
    label { font-weight: 600; font-size: var(--qd-text-sm); }
    .row { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
    .row p-select { display: block; min-width: 0; }
    :host ::ng-deep .row .p-select { width: 100%; min-width: 0; }
    .hint { font-size: var(--qd-text-sm); margin-top: -6px; }
    .error { color: var(--qd-bad); }
    .check { display: flex; align-items: center; gap: 8px; font-weight: 500; }
    @media (max-width: 560px) { .row { grid-template-columns: 1fr; } }
  `,
})
export class NewTicketDialog {
  private readonly api = inject(Api);
  private readonly notify = inject(Notify);
  private readonly auth = inject(AuthService);
  protected readonly lookups = inject(Lookups);

  readonly visible = model(false);
  readonly created = output<TicketDetail>();

  protected readonly isLead = this.auth.isAdmin;
  protected readonly saving = signal(false);
  protected readonly priorities = options(PRIORITY_LABEL);
  protected readonly categories = options(CATEGORY_LABEL);
  protected readonly channels = options(CHANNEL_LABEL);

  protected readonly form = inject(FormBuilder).group({
    subject: ['', [Validators.required, Validators.maxLength(160)]],
    customerId: [null as number | null, Validators.required],
    priority: ['MEDIUM' as Priority, Validators.required],
    category: ['QUESTION' as Category, Validators.required],
    channel: ['EMAIL' as Channel],
    description: [''],
    assigneeId: [null as number | null],
    assignToMe: [false],
  });

  private readonly priority = signal<Priority>('MEDIUM');
  protected readonly targetHint = computed(
    () => `${PRIORITY_LABEL[this.priority()]} priority: due ${PRIORITY_TARGET_HOURS[this.priority()]} hours after it is created.`,
  );

  constructor() {
    this.form.controls.priority.valueChanges.subscribe((p) => p && this.priority.set(p));
  }

  protected invalid(name: 'subject' | 'customerId'): boolean {
    const control = this.form.controls[name];
    return control.invalid && control.touched;
  }

  protected save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const me = this.auth.user()!.id;
    this.saving.set(true);
    this.api
      .createTicket({
        subject: v.subject!.trim(),
        description: v.description?.trim() || undefined,
        customerId: v.customerId!,
        priority: v.priority!,
        category: v.category!,
        channel: v.channel!,
        assigneeId: this.isLead() ? (v.assigneeId ?? undefined) : v.assignToMe ? me : undefined,
      })
      .subscribe({
        next: (ticket) => {
          this.saving.set(false);
          this.visible.set(false);
          this.notify.success(`Created ${ticket.reference}`);
          this.created.emit(ticket);
        },
        error: (e) => {
          this.saving.set(false);
          this.notify.error(e);
        },
      });
  }

  protected reset(): void {
    this.form.reset({ priority: 'MEDIUM', category: 'QUESTION', channel: 'EMAIL', assignToMe: false });
  }
}
