import { Component, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { NotificationService } from '@core/services/notification.service';
import { ThemeService } from '@core/services/theme.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { BrandLogoComponent } from '@shared/ui/brand-logo/brand-logo.component';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';

@Component({
  selector: 'app-navbar',
  standalone: true,
  imports: [CommonModule, RouterLink, BrandLogoComponent, RoleBadgeComponent],
  templateUrl: './navbar.component.html',
  styleUrl: './navbar.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NavbarComponent {
  readonly authService = inject(AuthService);
  readonly tontineService = inject(TontineStateService);
  readonly notificationService = inject(NotificationService);
  readonly themeService = inject(ThemeService);
  readonly i18n = inject(I18nService);

  readonly utilisateur = this.authService.utilisateur;
  readonly estModeDemo = this.authService.estModeDemo;
  readonly hasGroupes = this.tontineService.hasGroupes;
  readonly groupes = this.tontineService.groupes;
  readonly groupeActif = this.tontineService.groupeActif;
  readonly roleActif = this.tontineService.roleActif;
  readonly sessionActive = this.tontineService.sessionActive;

  readonly notifications = this.notificationService.notifications;
  readonly nonLuesCount = this.notificationService.nonLuesCount;
  readonly showNotifications = signal<boolean>(false);

  readonly nomAffiche = computed<string>(() => {
    const u = this.utilisateur();
    const prenom = (u.prenom || '').trim();
    const nom = (u.nom || '').trim();
    const isProviderPlaceholder = /^(GOOGLE|FACEBOOK)$/i.test(prenom);
    if (isProviderPlaceholder) {
      return nom && !/^membre$/i.test(nom) ? nom : u.email || 'Membre Njangi';
    }
    const complet = `${prenom} ${nom}`.trim();
    return complet || u.email || u.telephone || 'Membre Njangi';
  });

  readonly sousTitreProfil = computed<string>(() => {
    const u = this.utilisateur();
    return u.telephone || u.email || 'Compte vérifié';
  });

  onChangerGroupe(event: Event): void {
    const select = event.target as HTMLSelectElement;
    if (select && select.value) {
      this.authService.setGroupeActif(select.value);
    }
  }

  toggleNotifications(): void {
    const next = !this.showNotifications();
    this.showNotifications.set(next);
    if (next) {
      this.notificationService.chargerNotifications();
    }
  }

  fermerNotifications(): void {
    this.showNotifications.set(false);
  }

  marquerNotificationLue(id: string): void {
    this.notificationService.marquerCommeLue(id);
  }

  marquerToutesLues(): void {
    this.notificationService.marquerToutesLues();
  }

  onDeconnecter(): void {
    this.authService.deconnecter();
  }
}
