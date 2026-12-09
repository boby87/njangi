import { Component, ChangeDetectionStrategy, DestroyRef, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { TourPot } from '@shared/models/cotisation.model';
import { StatusBadgeComponent } from '@shared/ui/status-badge/status-badge.component';

@Component({
  selector: 'app-pot-tour',
  standalone: true,
  imports: [CommonModule, RouterLink, StatusBadgeComponent],
  templateUrl: './pot-tour.component.html',
  styleUrl: './pot-tour.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PotTourComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly authService = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  readonly hasGroupes = this.tontineService.hasGroupes;
  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly toursPot = this.tontineService.toursPot;
  readonly roleActif = this.tontineService.roleActif;
  readonly utilisateurActifId = computed(() => this.authService.utilisateur().id);

  readonly toursPlanifies = computed(() =>
    this.toursPot().filter((t) => t.statut === 'A_VENIR' || t.statut === 'PRET_POUR_VERSEMENT')
  );

  // Messages globaux
  readonly messageSucces = signal<string | null>(null);
  readonly messageErreur = signal<string | null>(null);
  readonly actionEnCours = signal<boolean>(false);

  // Signal Form — Modale de décaissement 2FA + Frais de gestion (F-10, F-23b)
  readonly potSelectionne = signal<TourPot | null>(null);
  readonly modeVersement = signal<string>('MTN_MOMO');
  readonly fraisGestionXaf = signal<number>(0);
  readonly codeOtp2fa = signal<string>('');
  readonly otp2faEnvoyeInfo = signal<string | null>(null);
  readonly montantNetCalcule = computed(() => {
    const pot = this.potSelectionne();
    if (!pot) return 0;
    return Math.max(0, pot.montantTheoriqueXaf - Math.max(0, this.fraisGestionXaf()));
  });

  // Signal Form — Échange de deux tours (F-06)
  readonly afficherEchange = signal<boolean>(false);
  readonly tourEchangeIdA = signal<string>('');
  readonly tourEchangeIdB = signal<string>('');
  readonly motifEchange = signal<string>('Accord mutuel / urgence familiale');

  ouvrirModalDecaissement(pot: TourPot): void {
    this.potSelectionne.set(pot);
    this.modeVersement.set('MTN_MOMO');
    this.fraisGestionXaf.set(0);
    this.codeOtp2fa.set('');
    this.otp2faEnvoyeInfo.set(null);
    this.messageErreur.set(null);
  }

  fermerModalDecaissement(): void {
    this.potSelectionne.set(null);
    this.otp2faEnvoyeInfo.set(null);
  }

  demanderCode2Fa(): void {
    this.messageErreur.set(null);
    if (this.authService.estModeDemo()) {
      this.otp2faEnvoyeInfo.set('Mode démo : utilisez n’importe quel code à 6 chiffres (ex. 123456).');
      return;
    }

    this.actionEnCours.set(true);
    this.authService
      .demanderOtp2Fa('DECAISSEMENT_POT')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.actionEnCours.set(false);
          this.otp2faEnvoyeInfo.set(
            res.message ||
              `Code 2FA envoyé par ${res.data?.canal || 'EMAIL'} à ${res.data?.destinationMasquee || 'votre contact'}.`
          );
        },
        error: (err: { error?: { detail?: string; message?: string }; message?: string }) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(
            err?.error?.detail || err?.error?.message || "Impossible d'envoyer le code 2FA."
          );
        },
      });
  }

  confirmerDecaissement(): void {
    const pot = this.potSelectionne();
    if (!pot) return;
    if (!this.authService.estModeDemo() && this.codeOtp2fa().trim().length < 6) {
      this.messageErreur.set('Veuillez saisir le code de sécurité 2FA à 6 chiffres.');
      return;
    }

    this.actionEnCours.set(true);
    this.messageErreur.set(null);
    this.messageSucces.set(null);

    this.tontineService
      .decaisserPot(pot.id, this.modeVersement(), {
        fraisGestionXaf: this.fraisGestionXaf(),
        codeOtp2fa: this.codeOtp2fa().trim(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
          this.fermerModalDecaissement();
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  confirmerReception(pot: TourPot): void {
    this.actionEnCours.set(true);
    this.messageErreur.set(null);
    this.messageSucces.set(null);

    this.tontineService
      .confirmerReceptionPot(pot.id, 'Fonds bien reçus par le bénéficiaire')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  tirageAuSort(): void {
    const sessionId = this.session()?.id || this.toursPot()[0]?.sessionId;
    if (!sessionId) {
      this.messageErreur.set('Aucune session active trouvée pour le tirage au sort.');
      return;
    }

    this.actionEnCours.set(true);
    this.messageErreur.set(null);
    this.messageSucces.set(null);

    this.tontineService
      .tirerAuSortTours(sessionId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  executerEchange(): void {
    const idA = this.tourEchangeIdA();
    const idB = this.tourEchangeIdB();
    if (!idA || !idB || idA === idB) {
      this.messageErreur.set('Veuillez sélectionner deux tours distincts à échanger.');
      return;
    }

    this.actionEnCours.set(true);
    this.messageErreur.set(null);
    this.messageSucces.set(null);

    this.tontineService
      .echangerToursPot(idA, idB, this.motifEchange())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
          this.afficherEchange.set(false);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  onFraisInput(event: Event): void {
    const val = Number((event.target as HTMLInputElement).value);
    this.fraisGestionXaf.set(Number.isFinite(val) && val >= 0 ? Math.round(val) : 0);
  }

  onOtpInput(event: Event): void {
    this.codeOtp2fa.set((event.target as HTMLInputElement).value);
  }

  onModeChange(event: Event): void {
    this.modeVersement.set((event.target as HTMLSelectElement).value);
  }

  onTourAChange(event: Event): void {
    this.tourEchangeIdA.set((event.target as HTMLSelectElement).value);
  }

  onTourBChange(event: Event): void {
    this.tourEchangeIdB.set((event.target as HTMLSelectElement).value);
  }

  onMotifEchangeInput(event: Event): void {
    this.motifEchange.set((event.target as HTMLInputElement).value);
  }
}
