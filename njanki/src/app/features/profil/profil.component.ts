import {
  Component,
  DestroyRef,
  PLATFORM_ID,
  computed,
  inject,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-profil',
  standalone: true,
  imports: [CommonModule, RouterLink, RoleBadgeComponent],
  templateUrl: './profil.component.html',
  styleUrl: './profil.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProfilComponent {
  readonly authService = inject(AuthService);
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly platformId = inject(PLATFORM_ID);

  readonly isDemoMode = !environment.production;
  readonly utilisateur = this.authService.utilisateur;
  readonly adhesions = this.authService.adhesions;
  readonly groupes = this.tontineService.groupes;
  readonly estModeDemo = this.authService.estModeDemo;

  // Signal Form pur pour lier / confirmer le numéro Mobile Money par OTP
  readonly telephoneInput = signal<string>('');
  readonly otpInput = signal<string>('');
  readonly otpEnvoye = signal<boolean>(false);
  readonly chargement = signal<boolean>(false);
  readonly messageSucces = signal<string>('');
  readonly messageErreur = signal<string>('');

  // États RGPD (F-24) : Export JSON & Anonymisation confirmée
  readonly exportEnCours = signal<boolean>(false);
  readonly suppressionEnCours = signal<boolean>(false);
  readonly confirmerSuppression = signal<boolean>(false);
  readonly messageRgpdSucces = signal<string>('');
  readonly messageRgpdErreur = signal<string>('');

  readonly isTelephoneValide = computed<boolean>(() => {
    const val = this.telephoneInput().trim();
    return (val.startsWith('+') && val.length >= 9) || val.length === 9;
  });

  readonly isOtpValide = computed<boolean>(() => this.otpInput().trim().length === 6);

  readonly mesGroupesAvecRole = computed(() => {
    const adhs = this.adhesions();
    return this.groupes().map((g) => {
      const adh = adhs.find((a) => a.groupeId === g.id);
      return {
        groupe: g,
        role: adh?.role || ('MEMBRE' as const),
      };
    });
  });

  demanderOtpTelephone(): void {
    if (!this.isTelephoneValide() || this.chargement()) {
      return;
    }

    this.chargement.set(true);
    this.messageErreur.set('');
    this.messageSucces.set('');

    this.authService
      .demanderOtp(this.telephoneInput().trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.chargement.set(false);
          this.otpEnvoye.set(true);
          if (this.isDemoMode) {
            this.otpInput.set('123456');
          }
          this.messageSucces.set(
            `Code OTP envoyé au ${this.telephoneInput().trim()}. Confirmez-le ci-dessous.`
          );
        },
        error: () => {
          this.chargement.set(false);
          this.messageErreur.set("Impossible d'envoyer le code OTP sur ce numéro.");
        },
      });
  }

  confirmerLiaisonTelephone(): void {
    if (!this.otpEnvoye()) {
      this.demanderOtpTelephone();
      return;
    }
    if (!this.isOtpValide() || this.chargement()) {
      return;
    }

    this.chargement.set(true);
    this.messageErreur.set('');
    this.messageSucces.set('');

    this.authService
      .lierTelephone(this.telephoneInput().trim(), this.otpInput().trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (ok) => {
          this.chargement.set(false);
          if (ok) {
            this.otpEnvoye.set(false);
            this.telephoneInput.set('');
            this.otpInput.set('');
            this.messageSucces.set('Numéro de téléphone Mobile Money associé avec succès !');
          } else {
            this.messageErreur.set('Impossible de lier ce numéro de téléphone.');
          }
        },
        error: () => {
          this.chargement.set(false);
          this.messageErreur.set('Code OTP incorrect ou numéro déjà utilisé.');
        },
      });
  }

  onTelephoneInput(event: Event): void {
    this.telephoneInput.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onOtpInput(event: Event): void {
    this.otpInput.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  exporterDonneesRgpd(): void {
    if (this.exportEnCours()) {
      return;
    }

    this.messageRgpdErreur.set('');
    this.messageRgpdSucces.set('');

    if (this.estModeDemo()) {
      this.telechargerFichierJson({
        genereLe: new Date().toISOString(),
        mode: 'DEMO',
        profil: this.utilisateur(),
        adhesions: this.adhesions(),
      });
      this.messageRgpdSucces.set('Export RGPD JSON généré (session démo).');
      return;
    }

    this.exportEnCours.set(true);
    this.authService
      .exporterDonneesRgpd()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (data) => {
          this.exportEnCours.set(false);
          this.telechargerFichierJson(data);
          this.messageRgpdSucces.set('Vos données personnelles ont été téléchargées au format JSON.');
        },
        error: () => {
          this.exportEnCours.set(false);
          this.messageRgpdErreur.set("Impossible d'exporter vos données personnelles pour le moment.");
        },
      });
  }

  demanderSuppressionCompte(): void {
    this.messageRgpdErreur.set('');
    this.messageRgpdSucces.set('');
    this.confirmerSuppression.set(true);
  }

  annulerSuppressionCompte(): void {
    this.confirmerSuppression.set(false);
  }

  confirmerSuppressionCompte(): void {
    if (this.suppressionEnCours()) {
      return;
    }

    if (this.estModeDemo()) {
      this.confirmerSuppression.set(false);
      this.authService.deconnecter('Session démo terminée.');
      return;
    }

    this.suppressionEnCours.set(true);
    this.messageRgpdErreur.set('');

    this.authService
      .supprimerCompteRgpd()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.suppressionEnCours.set(false);
          this.confirmerSuppression.set(false);
          this.authService.deconnecter('Votre compte a été définitivement anonymisé conformément au RGPD.');
        },
        error: () => {
          this.suppressionEnCours.set(false);
          this.messageRgpdErreur.set('Erreur lors de la suppression du compte. Veuillez réessayer.');
        },
      });
  }

  private telechargerFichierJson(payload: unknown): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `njangi-mes-donnees-rgpd-${new Date().toISOString().slice(0, 10)}.json`;
    link.click();
    URL.revokeObjectURL(url);
  }

  deconnecter(): void {
    this.authService.deconnecter();
  }
}
