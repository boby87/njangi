import { Component, signal, inject, ChangeDetectionStrategy } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { I18nService } from '@core/services/i18n.service';
import { SeoService } from '@core/services/seo.service';
import { ThemeService } from '@core/services/theme.service';
import { PwaBannerComponent } from '@shared/ui/pwa-banner/pwa-banner.component';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, PwaBannerComponent],
  templateUrl: './app.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './app.scss'
})
export class App {
  protected readonly title = signal('njanki');
  // Initialise dès le premier rendu le thème (Clair/Sombre), la langue (FR/EN) et le suivi SEO
  protected readonly themeService = inject(ThemeService);
  protected readonly i18nService = inject(I18nService);
  protected readonly seoService = inject(SeoService);

  constructor() {
    this.seoService.initRouteTracking();
  }
}
