import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { I18nService } from '@core/services/i18n.service';
import { PwaService } from '@core/services/pwa.service';

@Component({
  selector: 'app-pwa-banner',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './pwa-banner.component.html',
  styleUrl: './pwa-banner.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PwaBannerComponent {
  readonly pwa = inject(PwaService);
  readonly i18n = inject(I18nService);
}
