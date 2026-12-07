import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CustomerOption,
  Dashboard,
  DirectoryEntry,
  ImportReport,
  InstanceInfo,
  Job,
  JobRun,
  NewTicket,
  Page,
  Priority,
  Role,
  TeamMember,
  TicketDetail,
  TicketQuery,
  TicketStatus,
  TicketSummary,
} from './models';

/** Thin typed wrapper around the REST API. */
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  /** Public, works before sign-in. */
  info(): Observable<InstanceInfo> {
    return this.http.get<InstanceInfo>('/api/info');
  }

  // --- tickets
  tickets(query: TicketQuery): Observable<Page<TicketSummary>> {
    return this.http.get<Page<TicketSummary>>('/api/tickets', { params: ticketParams(query) });
  }

  exportTickets(query: TicketQuery): Observable<Blob> {
    return this.http.get('/api/tickets/export', { params: ticketParams(query), responseType: 'blob' });
  }

  ticket(id: number): Observable<TicketDetail> {
    return this.http.get<TicketDetail>(`/api/tickets/${id}`);
  }

  createTicket(ticket: NewTicket): Observable<TicketDetail> {
    return this.http.post<TicketDetail>('/api/tickets', ticket);
  }

  updateTicket(id: number, change: { status?: TicketStatus; priority?: Priority }): Observable<TicketDetail> {
    return this.http.patch<TicketDetail>(`/api/tickets/${id}`, change);
  }

  assignTicket(id: number, userId: number | null): Observable<TicketDetail> {
    return this.http.put<TicketDetail>(`/api/tickets/${id}/assignee`, { userId });
  }

  addNote(id: number, message: string): Observable<TicketDetail> {
    return this.http.post<TicketDetail>(`/api/tickets/${id}/comments`, { message });
  }

  // --- lookups
  customers(): Observable<CustomerOption[]> {
    return this.http.get<CustomerOption[]>('/api/customers');
  }

  directory(): Observable<DirectoryEntry[]> {
    return this.http.get<DirectoryEntry[]>('/api/users/directory');
  }

  // --- dashboard
  dashboard(): Observable<Dashboard> {
    return this.http.get<Dashboard>('/api/dashboard');
  }

  // --- import (leads)
  checkImport(file: File): Observable<ImportReport> {
    return this.http.post<ImportReport>('/api/imports/tickets/check', fileForm(file));
  }

  runImport(file: File): Observable<ImportReport> {
    return this.http.post<ImportReport>('/api/imports/tickets', fileForm(file));
  }

  importTemplate(): Observable<Blob> {
    return this.http.get('/api/imports/tickets/template', { responseType: 'blob' });
  }

  // --- jobs (leads)
  jobs(): Observable<Job[]> {
    return this.http.get<Job[]>('/api/jobs');
  }

  jobRuns(page: number, size: number, job?: string): Observable<Page<JobRun>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (job) params = params.set('job', job);
    return this.http.get<Page<JobRun>>('/api/jobs/runs', { params });
  }

  runJob(name: string): Observable<JobRun> {
    return this.http.post<JobRun>(`/api/jobs/${name}/run`, {});
  }

  // --- team (leads)
  team(): Observable<TeamMember[]> {
    return this.http.get<TeamMember[]>('/api/users');
  }

  addTeamMember(member: { email: string; fullName: string; role: Role; password: string }): Observable<TeamMember> {
    return this.http.post<TeamMember>('/api/users', member);
  }

  updateTeamMember(id: number, change: { role?: Role; active?: boolean }): Observable<{ user: TeamMember; releasedTickets: number }> {
    return this.http.patch<{ user: TeamMember; releasedTickets: number }>(`/api/users/${id}`, change);
  }
}

function ticketParams(query: TicketQuery): HttpParams {
  let params = new HttpParams();
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === null || value === '' || (Array.isArray(value) && value.length === 0)) {
      continue;
    }
    params = params.set(key, Array.isArray(value) ? value.join(',') : String(value));
  }
  return params;
}

function fileForm(file: File): FormData {
  const form = new FormData();
  form.append('file', file, file.name);
  return form;
}

/** Saves a blob the browser just downloaded under the given file name. */
export function saveBlob(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  link.click();
  URL.revokeObjectURL(url);
}
