import { Component, DestroyRef, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { DocumentPdfService } from '@core/services/document-pdf.service';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { StatusBadgeComponent } from '@shared/ui/status-badge/status-badge.component';

@Component({
  selector: 'app-compte-rendu',
  standalone: true,
  imports: [CommonModule, RouterLink, StatusBadgeComponent],
  templateUrl: './compte-rendu.component.html',
  styleUrl: './compte-rendu.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CompteRenduComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly authService = inject(AuthService);
  private readonly documentPdfService = inject(DocumentPdfService);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupe = this.tontineService.groupeActif;
  readonly reunions = this.tontineService.reunionsDuGroupe;

  readonly telechargementId = signal<string | null>(null);
  readonly feedback = signal<string>('');
  readonly erreur = signal<string>('');

  imprimer(): void {
    window.print();
  }

  telechargerPvPdf(reunionId: string, numeroOrdre?: number): void {
    if (this.authService.estModeDemo()) {
      window.print();
      return;
    }

    this.telechargementId.set(reunionId);
    this.feedback.set('');
    this.erreur.set('');

    this.documentPdfService
      .telechargerPvReunion(reunionId, numeroOrdre)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.telechargementId.set(null);
        if (res.succes) {
          this.feedback.set(res.message);
        } else {
          this.erreur.set(res.message);
        }
      });
  }
}
