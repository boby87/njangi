import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { ThemeService } from '@core/services/theme.service';

@Component({
  selector: 'app-legal',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './legal.component.html',
  styleUrl: './legal.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LegalComponent {
  readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  readonly themeService = inject(ThemeService);

  readonly backRoute = computed<string>(() =>
    this.authService.estConnecte() ? '/dashboard' : '/login'
  );
}
