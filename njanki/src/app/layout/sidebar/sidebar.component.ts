import { Component, inject, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { SaasService } from '@core/services/saas.service';
import { TontineStateService } from '@core/services/tontine-state.service';

@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [CommonModule, RouterLink, RouterLinkActive],
  templateUrl: './sidebar.component.html',
  styleUrl: './sidebar.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SidebarComponent {
  readonly authService = inject(AuthService);
  readonly tontineService = inject(TontineStateService);
  readonly saasService = inject(SaasService);
  readonly i18n = inject(I18nService);
  readonly estSuperAdmin = this.saasService.estSuperAdmin;
  readonly roleActif = this.tontineService.roleActif;
  readonly hasGroupes = this.tontineService.hasGroupes;
  readonly groupeActif = this.tontineService.groupeActif;
  readonly membresCount = this.tontineService.membresGroupeActif;
  readonly stats = this.tontineService.statsGroupeActif;
  readonly monBilan = this.tontineService.monBilanPersonnel;

  onDeconnecter(): void {
    this.authService.deconnecter();
  }
}
