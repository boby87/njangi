import { Component, DestroyRef, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { DocumentPdfService } from '@core/services/document-pdf.service';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { Cotisation } from '@shared/models/cotisation.model';
import { AmountBadgeComponent } from '@shared/ui/amount-badge/amount-badge.component';
import { StatusBadgeComponent } from '@shared/ui/status-badge/status-badge.component';
import { ProofPreviewComponent } from '@shared/ui/proof-preview/proof-preview.component';

@Component({
  selector: 'app-tresorier-view',
  standalone: true,
  imports: [CommonModule, RouterLink, AmountBadgeComponent, StatusBadgeComponent, ProofPreviewComponent],
  templateUrl: './tresorier-view.component.html',
  styleUrl: './tresorier-view.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TresorierViewComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly authService = inject(AuthService);
  private readonly documentPdfService = inject(DocumentPdfService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly stats = this.tontineService.statsGroupeActif;
  readonly cotisations = this.tontineService.cotisations;
  readonly paiements = this.tontineService.paiements;
  readonly membres = this.tontineService.membresGroupeActif;
  readonly potEnCours = this.tontineService.potEnCours;

  readonly previewRecuUrl = signal<string | undefined>(undefined);
  readonly actionMessage = signal<string>('');
  readonly actionErreur = signal<string>('');
  readonly actionEnCoursId = signal<string | null>(null);

  voirPreuve(url?: string): void {
    this.previewRecuUrl.set(url);
  }

  fermerPreuve(): void {
    this.previewRecuUrl.set(undefined);
  }

  decaisserPot(): void {
    this.router.navigate(['/cotisations/pot']);
  }

  telechargerRecuPdf(paiementId: string, reference?: string): void {
    if (this.authService.estModeDemo()) {
      this.actionMessage.set('En mode réel, le reçu PDF certifié SHA-256 est téléchargé depuis ms-finances.');
      return;
    }

    this.actionEnCoursId.set(paiementId);
    this.actionMessage.set('');
    this.actionErreur.set('');

    this.documentPdfService
      .telechargerRecuPaiement(paiementId, reference)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCoursId.set(null);
        if (res.succes) {
          this.actionMessage.set(res.message);
        } else {
          this.actionErreur.set(res.message);
        }
      });
  }

  relancerMembre(cot: Cotisation): void {
    this.actionMessage.set('');
    this.actionErreur.set('');

    if (this.authService.estModeDemo()) {
      this.actionMessage.set(`Relance Email & In-App simulée pour ${cot.membreNom} (mode démo).`);
      return;
    }

    const membre = this.membres().find((m) => m.id === cot.membreId);
    this.actionEnCoursId.set(cot.id);

    this.documentPdfService
      .envoyerRelanceEmail({
        destinataireId: cot.membreId,
        groupeId: this.groupe().id,
        email: membre?.email || undefined,
        sujet: `Rappel de cotisation — ${this.groupe().nom}`,
        message: `Bonjour ${cot.membreNom}, votre cotisation de ${cot.montantAttenduXaf.toLocaleString('fr-FR')} XAF (${cot.typeCotisation}) arrivée à échéance le ${cot.dateEcheance} est en attente de règlement. Merci de régulariser via la Plateforme Njangi.`,
        typeObjet: 'COTISATION',
        referenceObjet: cot.id,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCoursId.set(null);
        if (res.succes) {
          this.actionMessage.set(`${res.message} (${cot.membreNom})`);
        } else {
          this.actionErreur.set(res.message);
        }
      });
  }
}
