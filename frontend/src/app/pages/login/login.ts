import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { Button } from 'primeng/button';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { Api } from '../../core/api';
import { AuthService } from '../../core/auth.service';
import { InstanceInfo } from '../../core/models';
import { problemOf } from '../../core/notify';
import { Brand } from '../../shared/brand';

interface DemoAccount {
  email: string;
  name: string;
  role: string;
  note: string;
}

@Component({
  selector: 'qd-login',
  imports: [ReactiveFormsModule, Button, InputText, Message, Brand],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login.html',
  styleUrl: './login.scss',
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  /** Query params, bound by the router. */
  readonly returnUrl = input<string>();
  readonly expired = input<string>();

  protected readonly busy = signal(false);
  protected readonly info = signal<InstanceInfo | null>(null);
  protected readonly error = signal<string | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });

  protected readonly demoAccounts: DemoAccount[] = [
    { email: 'nadia@quaydesk.test', name: 'Nadia Brennan', role: 'Support lead', note: 'Sees everything, imports, runs jobs' },
    { email: 'tomasz@quaydesk.test', name: 'Tomasz Wiley', role: 'Agent', note: 'Works the queue, edits own tickets' },
  ];

  constructor() {
    inject(Api).info().subscribe({ next: (i) => this.info.set(i), error: () => this.info.set(null) });
  }

  protected useDemo(account: DemoAccount): void {
    this.form.setValue({ email: account.email, password: 'demo1234' });
    this.submit();
  }

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { email, password } = this.form.getRawValue();
    this.busy.set(true);
    this.error.set(null);
    this.auth.login(email, password).subscribe({
      next: () => this.router.navigateByUrl(this.returnUrl() || '/overview'),
      error: (err) => {
        this.busy.set(false);
        this.error.set(problemOf(err).detail ?? 'Sign-in failed');
      },
    });
  }
}
