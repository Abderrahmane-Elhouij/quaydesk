import { HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { MessageService } from 'primeng/api';
import { Problem } from './models';

export function problemOf(error: unknown): Problem {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return { title: 'No connection', detail: 'The server could not be reached. Check that the API is running.' };
    }
    if (error.error && typeof error.error === 'object') {
      return error.error as Problem;
    }
    return { title: `Request failed (${error.status})`, detail: error.message };
  }
  if (error && typeof error === 'object' && ('detail' in error || 'title' in error)) {
    return error as Problem;
  }
  return { title: 'Something went wrong', detail: String(error) };
}

@Injectable({ providedIn: 'root' })
export class Notify {
  private readonly messages = inject(MessageService);

  success(summary: string, detail?: string): void {
    this.messages.add({ severity: 'success', summary, detail, life: 3500 });
  }

  error(error: unknown): void {
    const problem = problemOf(error);
    this.messages.add({
      severity: 'error',
      summary: problem.title ?? 'Request failed',
      detail: problem.detail,
      life: 6000,
    });
  }
}
