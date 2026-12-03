import { DestroyRef, Injectable, PLATFORM_ID, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, fromEvent, interval, merge, startWith, switchMap, take, tap, throttleTime, timer } from 'rxjs';
import { AuthService } from './auth.service';

const DELAI_INACTIVITE_MS = 15 * 60 * 1000; // 15 minutes
const DELAI_AVERTISSEMENT_MS = 60 * 1000; // Alerte 60 secondes avant déconnexion

/**
 * Surveillance d'inactivité et déconnexion automatique (F-02d).
 * Orchestration 100% RxJS + Signals (zéro Promise), compatible SSR.
 */
@Injectable({
  providedIn: 'root',
})
export class InactivityService {
  private readonly platformId = inject(PLATFORM_ID);
  private readonly authService = inject(AuthService);

  readonly avertissementActif = signal<boolean>(false);
  readonly secondesRestantes = signal<number>(60);

  private readonly resetManuel$ = new Subject<void>();
  private demarre = false;

  demarrerSurveillance(destroyRef: DestroyRef): void {
    if (!isPlatformBrowser(this.platformId) || this.demarre) {
      return;
    }
    this.demarre = true;

    const activiteUtilisateur$ = merge(
      fromEvent(document, 'mousemove'),
      fromEvent(document, 'keydown'),
      fromEvent(document, 'click'),
      fromEvent(document, 'scroll', { passive: true }),
      fromEvent(document, 'touchstart', { passive: true })
    ).pipe(throttleTime(2000));

    merge(activiteUtilisateur$, this.resetManuel$)
      .pipe(
        startWith(null),
        tap(() => {
          if (this.avertissementActif()) {
            this.avertissementActif.set(false);
            this.secondesRestantes.set(Math.floor(DELAI_AVERTISSEMENT_MS / 1000));
          }
        }),
        switchMap(() =>
          timer(DELAI_INACTIVITE_MS - DELAI_AVERTISSEMENT_MS).pipe(
            switchMap(() => {
              if (!this.authService.estConnecte()) {
                return timer(DELAI_INACTIVITE_MS);
              }
              const totalSec = Math.floor(DELAI_AVERTISSEMENT_MS / 1000);
              this.avertissementActif.set(true);
              this.secondesRestantes.set(totalSec);

              return interval(1000).pipe(
                take(totalSec),
                tap((tick) => {
                  const restant = totalSec - tick - 1;
                  this.secondesRestantes.set(Math.max(0, restant));
                  if (restant <= 0 && this.authService.estConnecte()) {
                    this.avertissementActif.set(false);
                    this.authService.deconnecter(
                      "Déconnexion automatique après 15 minutes d'inactivité pour protéger vos fonds."
                    );
                  }
                })
              );
            })
          )
        ),
        takeUntilDestroyed(destroyRef)
      )
      .subscribe();

    destroyRef.onDestroy(() => {
      this.demarre = false;
      this.avertissementActif.set(false);
    });
  }

  prolongerSession(): void {
    this.avertissementActif.set(false);
    this.secondesRestantes.set(Math.floor(DELAI_AVERTISSEMENT_MS / 1000));
    this.resetManuel$.next();
    if (!this.authService.estModeDemo() && this.authService.session().refreshToken) {
      this.authService.rafraichirSession().subscribe();
    }
  }
}
