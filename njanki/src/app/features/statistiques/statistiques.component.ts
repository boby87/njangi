import { Component, ChangeDetectionStrategy, DestroyRef, effect, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TontineStateService } from '@core/services/tontine-state.service';
import { I18nService } from '@core/services/i18n.service';
import {
  AuditIntegriteReport,
  AuditLogEntry,
  DocumentPdfService,
} from '@core/services/document-pdf.service';

@Component({
  selector: 'app-statistiques',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './statistiques.component.html',
  styleUrl: './statistiques.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StatistiquesComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly documentService = inject(DocumentPdfService);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly stats = this.tontineService.statsGroupeActif;
  readonly cotisations = this.tontineService.cotisations;

  readonly exportEnCours = signal<'pdf' | 'csv' | null>(null);
  readonly messageExport = signal<string | null>(null);
  readonly erreurExport = signal<string | null>(null);

  readonly auditLogs = signal<AuditLogEntry[]>([]);
  readonly auditChargement = signal<boolean>(false);
  readonly auditIntegrite = signal<AuditIntegriteReport | null>(null);

  constructor() {
    effect(() => {
      const grp = this.groupe();
      if (grp?.id) {
        this.chargerAudit(grp.id);
      } else {
        this.auditLogs.set([]);
      }
    });
  }

  exporterPdf(): void {
    const grp = this.groupe();
    if (!grp?.id) return;
    this.exportEnCours.set('pdf');
    this.messageExport.set(null);
    this.erreurExport.set(null);

    this.documentService
      .telechargerBilanPdf(grp.id, this.session()?.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.exportEnCours.set(null);
        if (res.succes) {
          this.messageExport.set(res.message);
        } else {
          this.erreurExport.set(res.message);
        }
      });
  }

  exporterCsv(): void {
    const grp = this.groupe();
    if (!grp?.id) return;
    this.exportEnCours.set('csv');
    this.messageExport.set(null);
    this.erreurExport.set(null);

    this.documentService
      .telechargerBilanCsv(grp.id, this.session()?.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.exportEnCours.set(null);
        if (res.succes) {
          this.messageExport.set(res.message);
        } else {
          this.erreurExport.set(res.message);
        }
      });
  }

  chargerAudit(groupeId: string): void {
    this.auditChargement.set(true);
    this.documentService
      .chargerJournalAudit(groupeId, 30)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((entries) => {
        this.auditLogs.set(entries);
        this.auditChargement.set(false);
      });
  }

  verifierIntegrite(): void {
    this.documentService
      .verifierIntegriteAudit()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((report) => {
        this.auditIntegrite.set(report);
      });
  }
}
