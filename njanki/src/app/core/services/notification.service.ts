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
import { Observable, catchError, finalize, from, interval, map, of, switchMap } from 'rxjs';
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

export interface AppareilPushInfo {
  id: string;
  utilisateurId: string;
  plateforme: 'WEB' | 'ANDROID' | 'IOS';
  tokenMasque: string;
  userAgent?: string | null;
  actif: boolean;
  creeLe: string;
  dernierUsageLe: string;
}

export type PushPermissionState = 'default' | 'granted' | 'denied' | 'unsupported';

const WEB_PUSH_TOKEN_KEY = 'njangi_web_push_token';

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

  // État Web Push / FCM (F-15)
  readonly pushPermission = signal<PushPermissionState>(this.detecterPermissionNavigateur());
  readonly appareilsPush = signal<AppareilPushInfo[]>([]);
  readonly fcmServeurActif = signal<boolean>(false);

  private readonly idsDejaNotifies = new Set<string>();

  readonly nonLuesCount = computed<number>(
    () => this.notifications().filter((n) => !n.lue).length
  );

  readonly webPushActif = computed<boolean>(
    () => this.pushPermission() === 'granted' && this.appareilsPush().length > 0
  );

  constructor() {
    if (isPlatformBrowser(this.platformId)) {
      effect(() => {
        const estConnecte = this.authService.estConnecte();
        const estModeDemo = this.authService.estModeDemo();
        const userId = this.authService.utilisateur().id;

        if (!estConnecte) {
          untracked(() => {
            this.notifications.set([]);
            this.appareilsPush.set([]);
            this.idsDejaNotifies.clear();
          });
        } else if (estModeDemo) {
          untracked(() => {
            this.notifications.set(DEMO_NOTIFICATIONS);
            for (const n of DEMO_NOTIFICATIONS) {
              this.idsDejaNotifies.add(n.id);
            }
          });
        } else if (userId) {
          untracked(() => {
            this.chargerNotifications(userId, false);
            this.chargerAppareilsPush();
          });
        }
      });

      // Veille temps réel (20s) pour déclencher les notifications natives navigateur dès réception
      interval(20000)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe(() => {
          const estConnecte = this.authService.estConnecte();
          const estDemo = this.authService.estModeDemo();
          const userId = this.authService.utilisateur().id;
          if (estConnecte && !estDemo && userId) {
            this.chargerNotifications(userId, this.pushPermission() === 'granted');
          }
        });
    }
  }

  chargerNotifications(userId?: string, declencherPushNatif = false): void {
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
        if (declencherPushNatif && this.idsDejaNotifies.size > 0) {
          for (const n of list) {
            if (!n.lue && !this.idsDejaNotifies.has(n.id)) {
              this.afficherNotificationNavigateur(n.titre, n.contenu);
            }
          }
        }
        for (const n of list) {
          this.idsDejaNotifies.add(n.id);
        }
        this.notifications.set(list);
      });
  }

  chargerAppareilsPush(): void {
    if (this.authService.estModeDemo() || !this.authService.estConnecte()) {
      return;
    }

    this.apiService
      .get<{ fcmActif: boolean; appareils: AppareilPushInfo[] }>('/notifications/push/appareils')
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError(() => of(null))
      )
      .subscribe((res) => {
        if (res?.data) {
          this.fcmServeurActif.set(Boolean(res.data.fcmActif));
          this.appareilsPush.set(Array.isArray(res.data.appareils) ? res.data.appareils : []);
        }
      });
  }

  activerWebPush(): Observable<{ succes: boolean; message: string }> {
    if (!isPlatformBrowser(this.platformId) || typeof Notification === 'undefined') {
      this.pushPermission.set('unsupported');
      return of({
        succes: false,
        message: 'Les notifications Push ne sont pas prises en charge par ce navigateur.',
      });
    }

    const request$: Observable<NotificationPermission> =
      Notification.permission === 'granted'
        ? of('granted')
        : from(Notification.requestPermission());

    return request$.pipe(
      switchMap((perm) => {
        this.pushPermission.set(perm);
        if (perm !== 'granted') {
          return of({
            succes: false,
            message: 'Autorisation de notifications refusée dans votre navigateur.',
          });
        }

        const token = this.obtenirOuGenererTokenLocal();
        if (this.authService.estModeDemo()) {
          this.appareilsPush.set([
            {
              id: 'demo-device-1',
              utilisateurId: 'usr-1',
              plateforme: 'WEB',
              tokenMasque: `${token.slice(0, 6)}…${token.slice(-6)}`,
              userAgent: navigator.userAgent.slice(0, 80),
              actif: true,
              creeLe: new Date().toISOString(),
              dernierUsageLe: new Date().toISOString(),
            },
          ]);
          this.afficherNotificationNavigateur(
            'Njangi — Alertes activées',
            'Vous recevrez désormais les notifications de votre tontine en temps réel.'
          );
          return of({ succes: true, message: 'Notifications Push Web activées (mode démo).' });
        }

        return this.apiService
          .post<AppareilPushInfo>('/notifications/push/appareils', {
            tokenFcm: token,
            plateforme: 'WEB',
            userAgent: navigator.userAgent.slice(0, 200),
          })
          .pipe(
            map((res) => {
              if (res?.data) {
                this.appareilsPush.update((list) => {
                  const filtered = list.filter((a) => a.id !== res.data.id);
                  return [res.data, ...filtered];
                });
              }
              this.afficherNotificationNavigateur(
                'Njangi — Notifications activées',
                'Vous recevrez les alertes de réunions, cotisations et versements du pot.'
              );
              return { succes: true, message: 'Notifications Push enregistrées sur cet appareil.' };
            }),
            catchError(() =>
              of({
                succes: false,
                message: "Impossible d'enregistrer cet appareil auprès du serveur de notifications.",
              })
            )
          );
      })
    );
  }

  testerPush(): Observable<{ succes: boolean; message: string }> {
    if (this.authService.estModeDemo()) {
      this.afficherNotificationNavigateur(
        'Test Njangi',
        'Vos alertes Push temps réel fonctionnent parfaitement !'
      );
      return of({ succes: true, message: 'Notification Push de test affichée.' });
    }

    return this.apiService
      .post<{ appareilsNotifies: number; fcmActif: boolean }>('/notifications/push/test', {})
      .pipe(
        map((res) => {
          this.afficherNotificationNavigateur(
            'Njangi — Test réussi',
            'Vos alertes temps réel (cotisations, séances, pot) sont actives.'
          );
          this.chargerNotifications();
          const count = res?.data?.appareilsNotifies ?? 0;
          return {
            succes: true,
            message: `Notification de test envoyée (${count} appareil(s) enregistré(s)).`,
          };
        }),
        catchError(() =>
          of({ succes: false, message: "Échec de l'envoi de la notification de test." })
        )
      );
  }

  desactiverAppareil(appareilId: string): void {
    this.appareilsPush.update((list) => list.filter((a) => a.id !== appareilId));
    if (this.authService.estModeDemo()) {
      return;
    }
    this.apiService
      .delete<unknown>(`/notifications/push/appareils/${encodeURIComponent(appareilId)}`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError(() => of(null))
      )
      .subscribe();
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

  private detecterPermissionNavigateur(): PushPermissionState {
    if (!isPlatformBrowser(this.platformId) || typeof Notification === 'undefined') {
      return 'unsupported';
    }
    return Notification.permission;
  }

  private obtenirOuGenererTokenLocal(): string {
    try {
      const existing = localStorage.getItem(WEB_PUSH_TOKEN_KEY);
      if (existing && existing.length >= 16) {
        return existing;
      }
      const generated = `web-njangi-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 14)}`;
      localStorage.setItem(WEB_PUSH_TOKEN_KEY, generated);
      return generated;
    } catch {
      return `web-njangi-${Date.now().toString(36)}`;
    }
  }

  private afficherNotificationNavigateur(titre: string, corps: string): void {
    if (!isPlatformBrowser(this.platformId) || typeof Notification === 'undefined') {
      return;
    }
    if (Notification.permission === 'granted') {
      try {
        new Notification(titre, {
          body: corps,
          icon: '/icon-192.png',
          badge: '/icon-192.png',
        });
      } catch {
        // Ignorer sur navigateurs restreints sans Service Worker actif
      }
    }
  }
}
