import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { I18nService } from '@core/services/i18n.service';

@Component({
  selector: 'app-saas-upgrade-banner',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './saas-upgrade-banner.component.html',
  styleUrl: './saas-upgrade-banner.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SaasUpgradeBannerComponent {
  readonly i18n = inject(I18nService);

  readonly titre = input<string>('');
  readonly description = input<string>('');
  readonly planActuel = input<string>('Découverte');
  readonly planRequis = input<'PRO' | 'FEDERATION'>('PRO');
  readonly estExpire = input<boolean>(false);
  readonly estQuotaAtteint = input<boolean>(false);
}
