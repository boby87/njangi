import {
  DestroyRef,
  Injectable,
  PLATFORM_ID,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, finalize, of } from 'rxjs';
import { ApiService } from './api.service';
import { AuthService } from './auth.service';

export interface InAppNotification {
  id: string;
  destinataireId: string;
  groupeId?: string;
  canal: string;
  type: string;
  titre: string;
  contenu: string;
  lue: boolean;
  creeLe: string;
}

const DEMO_NOTIFICATIONS: InAppNotification[] = [
  {
    id: 'notif-demo-1',
    destinataireId: 'usr-1',
    groupeId: 'grp-1',
    canal: 'IN_APP',
    type: 'PAIEMENT_VALIDE',
    titre: 'Paiement certifié par la Trésorière',
    contenu: 'Votre cotisation de 100 000 XAF (Pot Rotatif) a été validée avec reçu signé.',
    lue: false,
    creeLe: new Date().toISOString(),
  },
  {
    id: 'notif-demo-2',
    destinataireId: 'usr-1',
    groupeId: 'grp-1',
    canal: 'IN_APP',
    type: 'REUNION_CONVOCATION',
    titre: 'Convocation séance ordinaire',
    contenu: 'Prochaine réunion fixée chez Mme Ngo Bikoï — pensez à confirmer votre présence.',
    lue: false,
    creeLe: new Date(Date.now() - 3600 * 1000 * 5).toISOString(),
  },
  {
    id: 'notif-demo-3',
    destinataireId: 'usr-1',
    groupeId: 'grp-1',
    canal: 'IN_APP',
    type: 'TOUR_POT',
    titre: 'Calendrier du tour de pot mis à jour',
    contenu: 'Votre tour de cagnotte est planifié au Tour #2 (600 000 XAF attendus).',
    lue: true,
    creeLe: new Date(Date.now() - 3600 * 1000 * 24).toISOString(),
  },
];

@Injectable({
  providedIn: 'root',
})
export class NotificationService {
  private readonly apiService = inject(ApiService);
  private readonly authService = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly platformId = inject(PLATFORM_ID);

  readonly notifications = signal<InAppNotification[]>([]);
  readonly isLoading = signal<boolean>(false);

  readonly nonLuesCount = computed<number>(
    () => this.notifications().filter((n) => !n.lue).length
  );

  constructor() {
    if (isPlatformBrowser(this.platformId)) {
      effect(() => {
        const estConnecte = this.authService.estConnecte();
        const estModeDemo = this.authService.estModeDemo();
        const userId = this.authService.utilisateur().id;

        if (!estConnecte) {
          untracked(() => this.notifications.set([]));
        } else if (estModeDemo) {
          untracked(() => this.notifications.set(DEMO_NOTIFICATIONS));
        } else if (userId) {
          untracked(() => this.chargerNotifications(userId));
        }
      });
    }
  }

  chargerNotifications(userId?: string): void {
    const targetId = userId || this.authService.utilisateur().id;
    if (!targetId || this.authService.estModeDemo()) {
      return;
    }

    this.isLoading.set(true);
    this.apiService
      .get<InAppNotification[]>(`/notifications/destinataire/${encodeURIComponent(targetId)}`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError(() => of(null)),
        finalize(() => this.isLoading.set(false))
      )
      .subscribe((res) => {
        const list = Array.isArray(res?.data) ? res.data : [];
        this.notifications.set(list);
      });
  }

  marquerCommeLue(notificationId: string): void {
    this.notifications.update((list) =>
      list.map((n) => (n.id === notificationId ? { ...n, lue: true } : n))
    );

    if (this.authService.estModeDemo()) {
      return;
    }

    this.apiService
      .put<InAppNotification>(`/notifications/${encodeURIComponent(notificationId)}/lue`, {})
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError(() => of(null))
      )
      .subscribe();
  }

  marquerToutesLues(): void {
    const userId = this.authService.utilisateur().id;
    this.notifications.update((list) => list.map((n) => ({ ...n, lue: true })));

    if (!userId || this.authService.estModeDemo()) {
      return;
    }

    this.apiService
      .put<unknown>(`/notifications/destinataire/${encodeURIComponent(userId)}/tout-lire`, {})
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError(() => of(null))
      )
      .subscribe();
  }
}
