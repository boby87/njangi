import { Component, DestroyRef, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { DocumentPdfService } from '@core/services/document-pdf.service';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { AmountBadgeComponent } from '@shared/ui/amount-badge/amount-badge.component';
import { StatusBadgeComponent } from '@shared/ui/status-badge/status-badge.component';

@Component({
  selector: 'app-membre-view',
  standalone: true,
  imports: [CommonModule, RouterLink, AmountBadgeComponent, StatusBadgeComponent],
  templateUrl: './membre-view.component.html',
  styleUrl: './membre-view.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MembreViewComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly authService = inject(AuthService);
  private readonly documentPdfService = inject(DocumentPdfService);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupe = this.tontineService.groupeActif;
  readonly mesCotisations = this.tontineService.mesCotisations;
  readonly monTourPot = this.tontineService.monTourPot;
  readonly potEnCours = this.tontineService.potEnCours;
  readonly stats = this.tontineService.statsGroupeActif;
  readonly prochaineReunion = this.tontineService.prochaineReunion;

  readonly telechargementId = signal<string | null>(null);

  readonly derniersMouvements = computed(() => {
    const gid = this.groupe().id;
    return this.tontineService
      .paiements()
      .filter((p) => p.groupeId === gid)
      .slice(0, 4);
  });

  readonly pourcentageCash = computed<number>(() => {
    const total = this.stats().soldeTotal;
    return total > 0 ? Math.round((this.stats().soldeCash / total) * 100) : 0;
  });

  readonly pourcentageMobileMoney = computed<number>(() => {
    const total = this.stats().soldeTotal;
    return total > 0 ? Math.max(0, 100 - this.pourcentageCash()) : 0;
  });

  telechargerRecuPdf(paiementId: string, reference?: string): void {
    if (this.authService.estModeDemo()) {
      return;
    }
    this.telechargementId.set(paiementId);
    this.documentPdfService
      .telechargerRecuPaiement(paiementId, reference)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.telechargementId.set(null));
  }
}
