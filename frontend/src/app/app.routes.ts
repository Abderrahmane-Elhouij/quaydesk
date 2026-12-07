import { Routes } from '@angular/router';
import { leadsOnly, signedIn } from './core/guards';
import { Shell } from './layout/shell';

export const routes: Routes = [
  { path: 'login', title: 'Sign in', loadComponent: () => import('./pages/login/login').then((m) => m.Login) },
  {
    path: '',
    component: Shell,
    canActivate: [signedIn],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'overview' },
      { path: 'overview', title: 'Overview', loadComponent: () => import('./pages/dashboard/dashboard').then((m) => m.DashboardPage) },
      { path: 'tickets', title: 'Tickets', loadComponent: () => import('./pages/tickets/tickets').then((m) => m.TicketsPage) },
      { path: 'tickets/:id', title: 'Ticket', loadComponent: () => import('./pages/ticket-detail/ticket-detail').then((m) => m.TicketDetailPage) },
      { path: 'import', title: 'Import tickets', canActivate: [leadsOnly], loadComponent: () => import('./pages/import/import').then((m) => m.ImportPage) },
      { path: 'jobs', title: 'Background jobs', canActivate: [leadsOnly], loadComponent: () => import('./pages/jobs/jobs').then((m) => m.JobsPage) },
      { path: 'team', title: 'Team', canActivate: [leadsOnly], loadComponent: () => import('./pages/team/team').then((m) => m.TeamPage) },
    ],
  },
  { path: '**', redirectTo: '' },
];
