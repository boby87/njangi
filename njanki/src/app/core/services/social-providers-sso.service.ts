import { DOCUMENT, isPlatformBrowser } from '@angular/common';
import { Injectable, NgZone, PLATFORM_ID, inject } from '@angular/core';
import { Observable, from, map, of, switchMap, throwError } from 'rxjs';

export interface SocialTokenResult {
  token: string;
  nom?: string;
  prenom?: string;
}

interface AppleSignInResponse {
  authorization?: {
    id_token?: string;
  };
  user?: {
    name?: {
      firstName?: string;
      lastName?: string;
    };
  };
}

interface AppleIdApi {
  auth: {
    init: (config: {
      clientId: string;
      scope: string;
      redirectURI: string;
      usePopup: boolean;
    }) => void;
    signIn: () => PromiseLike<AppleSignInResponse>;
  };
}

interface FacebookLoginResponse {
  status?: string;
  authResponse?: {
    accessToken?: string;
  };
}

interface FacebookApi {
  init: (config: { appId: string; cookie: boolean; xfbml: boolean; version: string }) => void;
  login: (
    callback: (response: FacebookLoginResponse) => void,
    options?: { scope?: string }
  ) => void;
}

interface WindowWithSocialSdks extends Window {
  AppleID?: AppleIdApi;
  FB?: FacebookApi;
}

const APPLE_SDK_URL =
  'https://appleid.cdn-apple.com/appleauth/static/jsapi/appleid/1/en_US/appleid.auth.js';
const APPLE_SDK_ID = 'apple-signin-sdk';

const FACEBOOK_SDK_URL = 'https://connect.facebook.net/fr_FR/sdk.js';
const FACEBOOK_SDK_ID = 'facebook-jssdk';

/**
 * Service SSO complémentaire pour Sign in with Apple (OIDC) & Facebook Login (F-02c).
 * 100% RxJS (zéro async/await, SSR-safe).
 */
@Injectable({
  providedIn: 'root',
})
export class SocialProvidersSsoService {
  private readonly document = inject(DOCUMENT);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly ngZone = inject(NgZone);

  signInWithApple(clientId: string): Observable<SocialTokenResult> {
    if (!isPlatformBrowser(this.platformId)) {
      return throwError(() => new Error('Sign in with Apple indisponible côté serveur.'));
    }
    const cleanId = clientId.trim();
    if (!cleanId) {
      return throwError(() => new Error('Apple Services ID non configuré.'));
    }

    return this.loadScript(APPLE_SDK_ID, APPLE_SDK_URL).pipe(
      switchMap(() => {
        const win = this.document.defaultView as WindowWithSocialSdks | null;
        const appleApi = win?.AppleID;
        if (!appleApi?.auth) {
          return throwError(() => new Error('SDK Sign in with Apple indisponible.'));
        }
        appleApi.auth.init({
          clientId: cleanId,
          scope: 'name email',
          redirectURI: `${win?.location?.origin || ''}/login`,
          usePopup: true,
        });
        return from(appleApi.auth.signIn()).pipe(
          map((res) => {
            const idToken = res?.authorization?.id_token;
            if (!idToken) {
              throw new Error('Jeton Apple non reçu.');
            }
            return {
              token: idToken,
              prenom: res?.user?.name?.firstName,
              nom: res?.user?.name?.lastName,
            };
          })
        );
      })
    );
  }

  signInWithFacebook(appId: string): Observable<SocialTokenResult> {
    if (!isPlatformBrowser(this.platformId)) {
      return throwError(() => new Error('Facebook Login indisponible côté serveur.'));
    }
    const cleanId = appId.trim();
    if (!cleanId) {
      return throwError(() => new Error('Facebook App ID non configuré.'));
    }

    return this.loadScript(FACEBOOK_SDK_ID, FACEBOOK_SDK_URL).pipe(
      switchMap(
        () =>
          new Observable<SocialTokenResult>((subscriber) => {
            const win = this.document.defaultView as WindowWithSocialSdks | null;
            const fb = win?.FB;
            if (!fb) {
              subscriber.error(new Error('SDK Facebook indisponible dans ce navigateur.'));
              return;
            }
            fb.init({
              appId: cleanId,
              cookie: true,
              xfbml: false,
              version: 'v21.0',
            });
            fb.login(
              (response: FacebookLoginResponse) => {
                this.ngZone.run(() => {
                  const accessToken = response?.authResponse?.accessToken;
                  if (response?.status === 'connected' && accessToken) {
                    subscriber.next({ token: accessToken });
                    subscriber.complete();
                  } else {
                    subscriber.error(new Error('Connexion Facebook annulée ou refusée.'));
                  }
                });
              },
              { scope: 'public_profile,email' }
            );
          })
      )
    );
  }

  private loadScript(id: string, src: string): Observable<boolean> {
    const existing = this.document.getElementById(id) as HTMLScriptElement | null;
    if (existing?.dataset['loaded'] === 'true') {
      return of(true);
    }

    return new Observable<boolean>((subscriber) => {
      const script = existing ?? this.document.createElement('script');
      const onLoad = (): void => {
        script.dataset['loaded'] = 'true';
        script.removeEventListener('load', onLoad);
        script.removeEventListener('error', onError);
        subscriber.next(true);
        subscriber.complete();
      };
      const onError = (): void => {
        script.removeEventListener('load', onLoad);
        script.removeEventListener('error', onError);
        subscriber.error(new Error(`Impossible de charger le SDK externe (${id}).`));
      };

      script.addEventListener('load', onLoad);
      script.addEventListener('error', onError);

      if (!existing) {
        script.id = id;
        script.src = src;
        script.async = true;
        script.defer = true;
        this.document.head.appendChild(script);
      }
    });
  }
}
