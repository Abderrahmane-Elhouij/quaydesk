import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from '../core/auth.service';
import { ROLE_LABEL } from '../core/labels';
import { Lookups } from '../core/lookups';
import { Brand } from '../shared/brand';
import { Person } from '../shared/person';

interface NavItem {
  path: string;
  label: string;
  icon: string;
}

@Component({
  selector: 'qd-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Brand, Person],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  private readonly auth = inject(AuthService);
  protected readonly user = this.auth.user;
  protected readonly roleLabel = computed(() => (this.user() ? ROLE_LABEL[this.user()!.role] : ''));
  protected readonly menuOpen = signal(false);

  protected readonly workNav: NavItem[] = [
    { path: '/overview', label: 'Overview', icon: 'pi pi-gauge' },
    { path: '/tickets', label: 'Tickets', icon: 'pi pi-inbox' },
  ];

  protected readonly leadNav: NavItem[] = [
    { path: '/import', label: 'Import tickets', icon: 'pi pi-upload' },
    { path: '/jobs', label: 'Background jobs', icon: 'pi pi-clock' },
    { path: '/team', label: 'Team', icon: 'pi pi-users' },
  ];

  protected readonly isLead = this.auth.isAdmin;

  constructor() {
    inject(Lookups).ensureLoaded();
    inject(Router).events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => this.menuOpen.set(false));
  }

  protected signOut(): void {
    this.auth.logout();
  }
}
