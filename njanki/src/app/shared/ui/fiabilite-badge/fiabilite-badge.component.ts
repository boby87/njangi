import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { I18nService } from '@core/services/i18n.service';
import { NiveauFiabilite } from '@core/services/fiabilite-membre.service';

@Component({
  selector: 'app-fiabilite-badge',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './fiabilite-badge.component.html',
  styleUrl: './fiabilite-badge.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FiabiliteBadgeComponent {
  readonly i18n = inject(I18nService);

  readonly score = input.required<number>();
  readonly niveau = input.required<NiveauFiabilite>();
  readonly compact = input<boolean>(false);

  readonly icone = computed<string>(() => {
    switch (this.niveau()) {
      case 'EXEMPLAIRE':
        return '🏅';
      case 'FIABLE':
        return '✅';
      case 'VIGILANCE':
        return '⚠️';
      default:
        return '🚨';
    }
  });

  readonly libelle = computed<string>(() => {
    const en = this.i18n.isEn();
    switch (this.niveau()) {
      case 'EXEMPLAIRE':
        return en ? 'Exemplary' : 'Exemplaire';
      case 'FIABLE':
        return en ? 'Reliable' : 'Fiable';
      case 'VIGILANCE':
        return en ? 'Watchlist' : 'Vigilance';
      default:
        return en ? 'High Risk' : 'Risque';
    }
  });

  readonly badgeClasses = computed<string>(() => {
    switch (this.niveau()) {
      case 'EXEMPLAIRE':
        return 'bg-emerald-500/15 text-emerald-300 border-emerald-500/40';
      case 'FIABLE':
        return 'bg-sky-500/15 text-sky-300 border-sky-500/40';
      case 'VIGILANCE':
        return 'bg-amber-500/15 text-amber-300 border-amber-500/40';
      default:
        return 'bg-rose-500/15 text-rose-300 border-rose-500/40';
    }
  });
}
