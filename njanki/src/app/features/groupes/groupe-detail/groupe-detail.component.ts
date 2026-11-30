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
import { TontineStateService } from '@core/services/tontine-state.service';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';

@Component({
  selector: 'app-groupe-detail',
  standalone: true,
  imports: [CommonModule, RouterLink, RoleBadgeComponent],
  templateUrl: './groupe-detail.component.html',
  styleUrl: './groupe-detail.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GroupeDetailComponent {
  readonly tontineService = inject(TontineStateService);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly mandat = this.tontineService.mandatActif;
  readonly membres = this.tontineService.membresGroupeActif;

  readonly ongletActif = signal<'MANDAT' | 'SESSION' | 'MEMBRES'>('MANDAT');
  readonly codeCopie = signal<boolean>(false);
  readonly lienCopie = signal<boolean>(false);

  // Formulaire Signal Form pur pour démarrer la Session #1
  readonly showSessionForm = signal<boolean>(false);
  readonly sessionLibelle = signal<string>(`Session ${new Date().getFullYear()}-${new Date().getFullYear() + 1}`);
  readonly sessionDateDebut = signal<string>(new Date().toISOString().substring(0, 10));
  readonly sessionDateFin = signal<string>(
    new Date(new Date().setFullYear(new Date().getFullYear() + 1)).toISOString().substring(0, 10)
  );
  readonly sessionMontant = signal<number>(0);
  readonly sessionTours = signal<number>(12);
  readonly sessionSubmitting = signal<boolean>(false);
  readonly sessionFeedback = signal<string>('');
  readonly sessionError = signal<string>('');

  readonly isSessionFormValid = computed<boolean>(() => {
    const montant = this.sessionMontant() || this.groupe().montantCotisationBaseXaf || 0;
    return (
      this.sessionLibelle().trim().length >= 3 &&
      this.sessionDateDebut().length >= 10 &&
      montant >= 1000 &&
      this.sessionTours() >= 2
    );
  });

  setOnglet(onglet: 'MANDAT' | 'SESSION' | 'MEMBRES'): void {
    this.ongletActif.set(onglet);
  }

  ouvrirFormulaireSession(): void {
    this.sessionMontant.set(this.groupe().montantCotisationBaseXaf || 50000);
    this.sessionTours.set(this.groupe().nombreMembresMax || 12);
    this.sessionError.set('');
    this.sessionFeedback.set('');
    this.showSessionForm.set(true);
  }

  demarrerNouvelleSession(): void {
    if (!this.isSessionFormValid() || this.sessionSubmitting()) {
      return;
    }

    const montant = this.sessionMontant() || this.groupe().montantCotisationBaseXaf || 50000;
    this.sessionSubmitting.set(true);
    this.sessionError.set('');
    this.sessionFeedback.set('');

    this.tontineService
      .creerEtDemarrerSession(this.groupe().id, {
        libelle: this.sessionLibelle(),
        dateDebut: this.sessionDateDebut(),
        dateFin: this.sessionDateFin(),
        montantCagnotteParSeance: montant,
        nombreToursTotal: this.sessionTours(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.sessionSubmitting.set(false);
        if (res.succes) {
          this.sessionFeedback.set(res.message);
          this.showSessionForm.set(false);
        } else {
          this.sessionError.set(res.message);
        }
      });
  }

  copierCodeInvitation(): void {
    const code = this.groupe().codeInvitation;
    if (!code || !isPlatformBrowser(this.platformId)) {
      return;
    }
    if (navigator.clipboard) {
      navigator.clipboard.writeText(code);
      this.codeCopie.set(true);
      setTimeout(() => this.codeCopie.set(false), 2500);
    }
  }

  copierLienInvitation(): void {
    const code = this.groupe().codeInvitation;
    if (!code || !isPlatformBrowser(this.platformId)) {
      return;
    }
    const lien = `${window.location.origin}/rejoindre/${code}`;
    if (navigator.clipboard) {
      navigator.clipboard.writeText(lien);
      this.lienCopie.set(true);
      setTimeout(() => this.lienCopie.set(false), 2500);
    }
  }
}
