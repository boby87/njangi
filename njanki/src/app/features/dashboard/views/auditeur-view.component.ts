import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TontineStateService } from '@core/services/tontine-state.service';
import {
  AuditIntegriteReport,
  AuditLogEntry,
  DocumentPdfService,
} from '@core/services/document-pdf.service';
import { I18nService } from '@core/services/i18n.service';
import { AmountBadgeComponent } from '@shared/ui/amount-badge/amount-badge.component';
import { StatusBadgeComponent } from '@shared/ui/status-badge/status-badge.component';

type FiltreSourceAudit = 'TOUS' | 'ms-finances' | 'ms-gouvernance' | 'ms-identite' | 'ms-engagement';

@Component({
  selector: 'app-auditeur-view',
  standalone: true,
  imports: [CommonModule, RouterLink, AmountBadgeComponent, StatusBadgeComponent],
  templateUrl: './auditeur-view.component.html',
  styleUrl: './auditeur-view.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditeurViewComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly documentService = inject(DocumentPdfService);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly stats = this.tontineService.statsGroupeActif;
  readonly cotisations = this.tontineService.cotisations;
  readonly paiements = this.tontineService.paiements;
  readonly penalites = this.tontineService.penalites;

  readonly auditLogs = signal<AuditLogEntry[]>([]);
  readonly auditChargement = signal<boolean>(false);
  readonly auditIntegrite = signal<AuditIntegriteReport | null>(null);
  readonly verificationEnCours = signal<boolean>(false);

  readonly exportEnCours = signal<'pdf' | 'csv' | null>(null);
  readonly messageAction = signal<string>('');
  readonly erreurAction = signal<string>('');

  // Signal Form de filtrage du journal d'audit
  readonly rechercheAudit = signal<string>('');
  readonly filtreSource = signal<FiltreSourceAudit>('TOUS');

  readonly auditLogsFiltres = computed<AuditLogEntry[]>(() => {
    const query = this.rechercheAudit().trim().toLowerCase();
    const src = this.filtreSource();

    return this.auditLogs().filter((entry) => {
      const matchSource = src === 'TOUS' || entry.sourceService === src;
      const matchQuery =
        query.length === 0 ||
        entry.eventType.toLowerCase().includes(query) ||
        entry.resume.toLowerCase().includes(query) ||
        entry.sourceService.toLowerCase().includes(query) ||
        entry.hashEntree.toLowerCase().includes(query);
      return matchSource && matchQuery;
    });
  });

  readonly derniersPaiements = computed(() => this.paiements().slice(0, 8));

  readonly penalitesImpayeesXaf = computed<number>(
    () => this.stats().totalPenalitesImpayees
  );

  constructor() {
    effect(() => {
      const grp = this.groupe();
      if (grp?.id) {
        this.chargerJournal(grp.id);
      } else {
        this.auditLogs.set([]);
      }
    });
  }

  onRechercheAuditInput(event: Event): void {
    this.rechercheAudit.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  choisirSource(source: FiltreSourceAudit): void {
    this.filtreSource.set(source);
  }

  chargerJournal(groupeId: string): void {
    this.auditChargement.set(true);
    this.documentService
      .chargerJournalAudit(groupeId, 60)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((entries) => {
        this.auditLogs.set(entries);
        this.auditChargement.set(false);
      });
  }

  verifierIntegrite(): void {
    this.verificationEnCours.set(true);
    this.messageAction.set('');
    this.erreurAction.set('');

    this.documentService
      .verifierIntegriteAudit()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((report) => {
        this.verificationEnCours.set(false);
        this.auditIntegrite.set(report);
        if (report?.integre) {
          this.messageAction.set(
            `Chaîne cryptographique SHA-256 intacte (${report.totalEntrees} entrées vérifiées).`
          );
        } else if (report) {
          this.erreurAction.set(report.anomalie || 'Anomalie détectée dans la chaîne SHA-256 !');
        }
      });
  }

  exporterBilanPdf(): void {
    const grpId = this.groupe()?.id;
    if (!grpId) return;
    this.exportEnCours.set('pdf');
    this.messageAction.set('');
    this.erreurAction.set('');

    this.documentService
      .telechargerBilanPdf(grpId, this.session()?.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.exportEnCours.set(null);
        if (res.succes) {
          this.messageAction.set(res.message);
        } else {
          this.erreurAction.set(res.message);
        }
      });
  }

  exporterBilanCsv(): void {
    const grpId = this.groupe()?.id;
    if (!grpId) return;
    this.exportEnCours.set('csv');
    this.messageAction.set('');
    this.erreurAction.set('');

    this.documentService
      .telechargerBilanCsv(grpId, this.session()?.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.exportEnCours.set(null);
        if (res.succes) {
          this.messageAction.set(res.message);
        } else {
          this.erreurAction.set(res.message);
        }
      });
  }

  telechargerRecu(paiementId: string, reference?: string): void {
    this.documentService
      .telechargerRecuPaiement(paiementId, reference)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        if (res.succes) {
          this.messageAction.set(res.message);
        } else {
          this.erreurAction.set(res.message);
        }
      });
  }
}
