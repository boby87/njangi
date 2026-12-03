import { Component, signal, inject, ChangeDetectionStrategy } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { I18nService } from '@core/services/i18n.service';
import { ThemeService } from '@core/services/theme.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet],
  templateUrl: './app.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './app.scss'
})
export class App {
  protected readonly title = signal('njanki');
  // Initialise dès le premier rendu le thème (Clair/Sombre) et la langue (FR/EN) sauvegardés
  protected readonly themeService = inject(ThemeService);
  protected readonly i18nService = inject(I18nService);
}
