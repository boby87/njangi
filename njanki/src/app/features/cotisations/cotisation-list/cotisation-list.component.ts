import { Component, ChangeDetectionStrategy, DestroyRef, computed, effect, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TontineStateService } from '@core/services/tontine-state.service';
import { I18nService } from '@core/services/i18n.service';
import { TypeCotisation } from '@shared/models/cotisation.model';
import { StatusBadgeComponent } from '@shared/ui/status-badge/status-badge.component';
import { AmountBadgeComponent } from '@shared/ui/amount-badge/amount-badge.component';

@Component({
  selector: 'app-cotisation-list',
  standalone: true,
  imports: [CommonModule, RouterLink, StatusBadgeComponent, AmountBadgeComponent],
  templateUrl: './cotisation-list.component.html',
  styleUrl: './cotisation-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CotisationListComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly roleActif = this.tontineService.roleActif;
  readonly cotisations = this.tontineService.cotisations;
  readonly collectesEvenementielles = this.tontineService.collectesEvenementielles;

  readonly peutAdministrer = computed(() => {
    const role = this.roleActif();
    return role === 'PRESIDENT' || role === 'TRESORIER' || role === 'SECRETAIRE' || role === 'CREATEUR';
  });

  // Filtre par type de cotisation (Multi-cotisations simultanées)
  readonly filtreType = signal<TypeCotisation | 'TOUS'>('TOUS');

  readonly cotisationsFiltrees = computed(() => {
    const f = this.filtreType();
    const list = this.cotisations().filter((c) => c.groupeId === this.groupe().id);
    if (f === 'TOUS') return list;
    return list.filter((c) => c.typeCotisation === f);
  });

  // Retours utilisateur
  readonly messageSucces = signal<string | null>(null);
  readonly messageErreur = signal<string | null>(null);
  readonly actionEnCours = signal<boolean>(false);

  // Signal Form — Nouvelle collecte événementielle (F-12)
  readonly afficherFormCollecte = signal<boolean>(false);
  readonly libelleCollecte = signal<string>('');
  readonly motifCollecte = signal<string>('MARIAGE');
  readonly dateEvenement = signal<string>('');
  readonly montantMinimum = signal<number>(0);

  // Signal Form — Contribution libre à un événement (F-12)
  readonly collecteSelectionneeId = signal<string | null>(null);
  readonly montantLibreContribution = signal<number>(5000);

  constructor() {
    effect(() => {
      const grp = this.groupe();
      if (grp?.id) {
        this.tontineService
          .chargerCollectesEvenementielles(grp.id)
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe();
      }
    });
  }

  setFiltre(f: TypeCotisation | 'TOUS'): void {
    this.filtreType.set(f);
  }

  genererCotisationsAuto(): void {
    this.actionEnCours.set(true);
    this.messageSucces.set(null);
    this.messageErreur.set(null);

    this.tontineService
      .genererCotisationsSeance()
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

  soumettreCollecteEvenementielle(): void {
    if (!this.libelleCollecte().trim()) {
      this.messageErreur.set('Veuillez saisir un libellé pour la collecte événementielle.');
      return;
    }

    this.actionEnCours.set(true);
    this.messageSucces.set(null);
    this.messageErreur.set(null);

    this.tontineService
      .creerCollecteEvenementielle({
        libelle: this.libelleCollecte().trim(),
        evenementMotif: this.motifCollecte(),
        dateEvenement: this.dateEvenement() || undefined,
        montantMinimumXaf: this.montantMinimum() > 0 ? this.montantMinimum() : undefined,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
          this.libelleCollecte.set('');
          this.montantMinimum.set(0);
          this.afficherFormCollecte.set(false);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  soumettreContributionLibre(collecteId: string): void {
    this.actionEnCours.set(true);
    this.messageSucces.set(null);
    this.messageErreur.set(null);

    this.tontineService
      .contribuerEvenementielle({
        typeCotisationId: collecteId,
        montantLibreXaf: this.montantLibreContribution(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
          this.collecteSelectionneeId.set(null);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  onLibelleInput(event: Event): void {
    this.libelleCollecte.set((event.target as HTMLInputElement).value);
  }

  onMotifChange(event: Event): void {
    this.motifCollecte.set((event.target as HTMLSelectElement).value);
  }

  onDateEvenementInput(event: Event): void {
    this.dateEvenement.set((event.target as HTMLInputElement).value);
  }

  onMontantMinInput(event: Event): void {
    const val = Number((event.target as HTMLInputElement).value);
    this.montantMinimum.set(Number.isFinite(val) && val >= 0 ? Math.round(val) : 0);
  }

  onMontantLibreInput(event: Event): void {
    const val = Number((event.target as HTMLInputElement).value);
    this.montantLibreContribution.set(Number.isFinite(val) && val >= 0 ? Math.round(val) : 0);
  }
}
