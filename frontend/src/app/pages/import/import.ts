import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Button } from 'primeng/button';
import { Message } from 'primeng/message';
import { TableModule } from 'primeng/table';
import { Api, saveBlob } from '../../core/api';
import { plural } from '../../core/format';
import { CATEGORY_LABEL } from '../../core/labels';
import { Category, ImportReport } from '../../core/models';
import { Notify, problemOf } from '../../core/notify';
import { PriorityMark } from '../../shared/priority-mark';

type Step = 'choose' | 'review' | 'done';

@Component({
  selector: 'qd-import',
  imports: [Button, Message, TableModule, PriorityMark],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './import.html',
  styleUrl: './import.scss',
})
export class ImportPage {
  private readonly api = inject(Api);
  private readonly notify = inject(Notify);
  private readonly router = inject(Router);

  protected readonly step = signal<Step>('choose');
  protected readonly file = signal<File | null>(null);
  protected readonly report = signal<ImportReport | null>(null);
  protected readonly fileError = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly dragging = signal(false);

  protected readonly columns = [
    { name: 'subject', required: true, note: 'Up to 160 characters' },
    { name: 'customer', required: true, note: 'Must match an existing customer name' },
    { name: 'priority', required: true, note: 'low, medium, high or urgent' },
    { name: 'category', required: true, note: 'access, bug, question, integration or feature_request' },
    { name: 'channel', required: false, note: 'email (default), portal, phone or chat' },
    { name: 'created_at', required: false, note: 'YYYY-MM-DD or YYYY-MM-DD HH:MM, defaults to now' },
    { name: 'assignee_email', required: false, note: 'An active team member' },
    { name: 'description', required: false, note: 'Free text' },
  ];

  protected readonly summary = computed(() => {
    const r = this.report();
    if (!r) return '';
    return `${plural(r.totalRows, 'row')} checked`;
  });

  protected readonly steps: { id: Step; label: string }[] = [
    { id: 'choose', label: 'Choose a file' },
    { id: 'review', label: 'Review the check' },
    { id: 'done', label: 'Import' },
  ];

  protected stepIndex(id: Step): number {
    return this.steps.findIndex((s) => s.id === id);
  }

  protected onPick(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (input.files?.length) this.check(input.files[0]);
    input.value = '';
  }

  protected onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) this.check(file);
  }

  protected onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragging.set(true);
  }

  private check(file: File): void {
    this.file.set(file);
    this.fileError.set(null);
    this.busy.set(true);
    this.api.checkImport(file).subscribe({
      next: (report) => {
        this.busy.set(false);
        this.report.set(report);
        this.step.set('review');
      },
      error: (e) => {
        this.busy.set(false);
        this.fileError.set(problemOf(e).detail ?? 'The file could not be checked.');
      },
    });
  }

  protected runImport(): void {
    const file = this.file();
    if (!file) return;
    this.busy.set(true);
    this.api.runImport(file).subscribe({
      next: (report) => {
        this.busy.set(false);
        this.report.set(report);
        this.step.set('done');
        this.notify.success(`Imported ${plural(report.imported ?? 0, 'ticket')}`);
      },
      error: (e) => {
        this.busy.set(false);
        this.notify.error(e);
      },
    });
  }

  protected startOver(): void {
    this.file.set(null);
    this.report.set(null);
    this.fileError.set(null);
    this.step.set('choose');
  }

  protected downloadTemplate(): void {
    this.api.importTemplate().subscribe({
      next: (blob) => saveBlob(blob, 'quaydesk-import-template.csv'),
      error: (e) => this.notify.error(e),
    });
  }

  protected openTickets(): void {
    this.router.navigate(['/tickets'], { queryParams: { view: 'unassigned' } });
  }

  protected category(c: Category): string {
    return CATEGORY_LABEL[c];
  }

  protected plural = plural;
}
