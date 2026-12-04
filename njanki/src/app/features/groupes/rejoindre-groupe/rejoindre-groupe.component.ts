import {
  Component,
  DestroyRef,
  OnInit,
  PLATFORM_ID,
  inject,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import {
  GroupeApercuInvitation,
  TontineStateService,
} from '@core/services/tontine-state.service';
import { BrandLogoComponent } from '@shared/ui/brand-logo/brand-logo.component';

@Component({
  selector: 'app-rejoindre-groupe',
  standalone: true,
  imports: [CommonModule, RouterLink, BrandLogoComponent],
  templateUrl: './rejoindre-groupe.component.html',
  styleUrl: './rejoindre-groupe.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RejoindreGroupeComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly platformId = inject(PLATFORM_ID);

  readonly code = signal<string>('');
  readonly estConnecte = this.authService.estConnecte;
  readonly chargement = signal<boolean>(false);
  readonly soumission = signal<boolean>(false);
  readonly demandeEnAttente = signal<boolean>(false);
  readonly apercu = signal<GroupeApercuInvitation | null>(null);
  readonly messageErreur = signal<string>('');
  readonly messageSucces = signal<string>('');

  ngOnInit(): void {
    const paramCode = (this.route.snapshot.paramMap.get('code') || '').trim().toUpperCase();
    this.code.set(paramCode);

    if (!isPlatformBrowser(this.platformId) || !paramCode) {
      return;
    }

    if (this.estConnecte()) {
      this.chargerApercu(paramCode);
    }
  }

  private chargerApercu(code: string): void {
    this.chargement.set(true);
    this.messageErreur.set('');

    this.tontineService
      .consulterGroupeParCode(code)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((groupe) => {
        this.chargement.set(false);
        this.apercu.set(groupe);
        if (!groupe) {
          this.messageErreur.set(
            `Aucune tontine active n'a été trouvée pour le code « ${code} ». Vérifiez le lien reçu.`
          );
        }
      });
  }

  allerConnexion(): void {
    const code = this.code();
    this.router.navigate(['/login'], {
      queryParams: { redirect: `/rejoindre/${code}` },
    });
  }

  confirmerAdhesion(): void {
    const code = this.code();
    if (!code || this.soumission()) {
      return;
    }

    this.soumission.set(true);
    this.messageErreur.set('');
    this.messageSucces.set('');

    this.tontineService
      .rejoindreGroupeParCode(code)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.soumission.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
          if (res.enAttente) {
            this.demandeEnAttente.set(true);
          } else {
            this.router.navigate(['/dashboard']);
          }
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }
}
