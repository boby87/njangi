import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  PLATFORM_ID,
  inject,
  signal,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';

@Component({
  selector: 'app-emargement-qr',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './emargement-qr.component.html',
  styleUrl: './emargement-qr.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EmargementQrComponent {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly tontineService = inject(TontineStateService);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);
  readonly i18n = inject(I18nService);

  readonly enCours = signal<boolean>(true);
  readonly succes = signal<boolean>(false);
  readonly message = signal<string>('');
  readonly heureArrivee = signal<string>('');
  readonly besoinConnexion = signal<boolean>(false);
  readonly redirectUrl = signal<string>('/reunions');

  constructor() {
    if (!isPlatformBrowser(this.platformId)) {
      this.enCours.set(false);
      return;
    }

    const reunionId = this.route.snapshot.paramMap.get('reunionId') || '';
    const token = this.route.snapshot.queryParamMap.get('token') || '';
    const fullTarget = `/reunions/emarger/${reunionId}?token=${encodeURIComponent(token)}`;
    this.redirectUrl.set(fullTarget);

    if (!reunionId || !token) {
      this.enCours.set(false);
      this.succes.set(false);
      this.message.set(
        this.i18n.isEn()
          ? 'Invalid or incomplete QR attendance link.'
          : 'Lien QR Code d’émargement invalide ou incomplet.'
      );
      return;
    }

    if (!this.authService.estConnecte()) {
      this.enCours.set(false);
      this.besoinConnexion.set(true);
      return;
    }

    this.valider(reunionId, token);
  }

  allerConnexion(): void {
    void this.router.navigate(['/login'], {
      queryParams: { redirect: this.redirectUrl() },
    });
  }

  private valider(reunionId: string, token: string): void {
    this.enCours.set(true);
    this.tontineService
      .validerEmargementQr(reunionId, token)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.enCours.set(false);
        this.succes.set(res.succes);
        this.message.set(res.message);
        if (res.heureArrivee) {
          this.heureArrivee.set(res.heureArrivee);
        }
      });
  }
}
