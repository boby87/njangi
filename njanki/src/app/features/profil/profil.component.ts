import {
  Component,
  DestroyRef,
  computed,
  inject,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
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
  private readonly destroyRef = inject(DestroyRef);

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

  deconnecter(): void {
    this.authService.deconnecter();
  }
}
