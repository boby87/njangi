import {
  DestroyRef,
  Injectable,
  PLATFORM_ID,
  computed,
  inject,
  signal,
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { SwUpdate, VersionReadyEvent } from '@angular/service-worker';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, filter, from, fromEvent, map, merge, of, startWith, switchMap } from 'rxjs';

interface BeforeInstallPromptEvent extends Event {
  readonly platforms: string[];
  readonly userChoice: PromiseLike<{ outcome: 'accepted' | 'dismissed'; platform: string }>;
  prompt(): PromiseLike<void>;
}

const DISMISS_STORAGE_KEY = 'njangi_pwa_install_dismissed_at';
const DISMISS_COOLDOWN_MS = 7 * 24 * 60 * 60 * 1000;

@Injectable({
  providedIn: 'root',
})
export class PwaService {
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);
  private readonly swUpdate = inject(SwUpdate, { optional: true });

  private deferredPrompt: BeforeInstallPromptEvent | null = null;

  readonly estEnLigne = signal<boolean>(true);
  readonly peutInstaller = signal<boolean>(false);
  readonly estInstalle = signal<boolean>(false);
  readonly afficherGuideIos = signal<boolean>(false);
  readonly miseAJourDisponible = signal<boolean>(false);
  readonly installationEnCours = signal<boolean>(false);
  private readonly banniereMasquee = signal<boolean>(false);

  readonly afficherBanniereInstallation = computed<boolean>(
    () =>
      !this.estInstalle() &&
      !this.banniereMasquee() &&
      (this.peutInstaller() || this.afficherGuideIos())
  );

  constructor() {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    this.verifierModeInstalle();
    this.chargerPreferenceMasquage();
    this.detecterIosSafari();
    this.ecouterReseau();
    this.ecouterEvenementsInstallation();
    this.ecouterMisesAJourServiceWorker();
  }

  installerApplication(): void {
    if (!this.deferredPrompt || this.installationEnCours()) {
      return;
    }
    const promptEvent = this.deferredPrompt;
    this.installationEnCours.set(true);

    from(promptEvent.prompt())
      .pipe(
        switchMap(() => from(promptEvent.userChoice)),
        catchError(() => of({ outcome: 'dismissed' as const, platform: '' })),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe((choice) => {
        this.installationEnCours.set(false);
        this.deferredPrompt = null;
        this.peutInstaller.set(false);
        if (choice.outcome === 'accepted') {
          this.estInstalle.set(true);
        } else {
          this.masquerBanniereInstallation();
        }
      });
  }

  masquerBanniereInstallation(): void {
    this.banniereMasquee.set(true);
    if (isPlatformBrowser(this.platformId)) {
      try {
        window.localStorage.setItem(DISMISS_STORAGE_KEY, String(Date.now()));
      } catch {
        // Ignorer si le stockage local est restreint
      }
    }
  }

  appliquerMiseAJour(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    if (!this.swUpdate || !this.swUpdate.isEnabled) {
      window.location.reload();
      return;
    }

    from(this.swUpdate.activateUpdate())
      .pipe(
        catchError(() => of(false)),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(() => {
        window.location.reload();
      });
  }

  private verifierModeInstalle(): void {
    const standaloneMedia =
      typeof window.matchMedia === 'function' &&
      window.matchMedia('(display-mode: standalone)').matches;
    const iosStandalone =
      (window.navigator as Navigator & { standalone?: boolean }).standalone === true;
    this.estInstalle.set(standaloneMedia || iosStandalone);
  }

  private chargerPreferenceMasquage(): void {
    try {
      const raw = window.localStorage.getItem(DISMISS_STORAGE_KEY);
      if (raw) {
        const ts = Number(raw);
        if (!Number.isNaN(ts) && Date.now() - ts < DISMISS_COOLDOWN_MS) {
          this.banniereMasquee.set(true);
        }
      }
    } catch {
      // Ignorer
    }
  }

  private detecterIosSafari(): void {
    if (this.estInstalle()) {
      return;
    }
    const ua = window.navigator.userAgent || '';
    const isIos = /iPhone|iPad|iPod/i.test(ua);
    const isSafari = /Safari/i.test(ua) && !/CriOS|FxiOS|EdgiOS/i.test(ua);
    this.afficherGuideIos.set(isIos && isSafari);
  }

  private ecouterReseau(): void {
    merge(fromEvent(window, 'online'), fromEvent(window, 'offline'))
      .pipe(
        startWith(null),
        map(() => window.navigator.onLine),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe((online) => this.estEnLigne.set(online));
  }

  private ecouterEvenementsInstallation(): void {
    fromEvent<BeforeInstallPromptEvent>(window, 'beforeinstallprompt')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((event) => {
        event.preventDefault();
        this.deferredPrompt = event;
        this.peutInstaller.set(true);
        this.afficherGuideIos.set(false);
      });

    fromEvent(window, 'appinstalled')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.estInstalle.set(true);
        this.peutInstaller.set(false);
        this.deferredPrompt = null;
      });
  }

  private ecouterMisesAJourServiceWorker(): void {
    if (!this.swUpdate || !this.swUpdate.isEnabled) {
      return;
    }
    this.swUpdate.versionUpdates
      .pipe(
        filter((evt): evt is VersionReadyEvent => evt.type === 'VERSION_READY'),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(() => {
        this.miseAJourDisponible.set(true);
      });
  }
}
