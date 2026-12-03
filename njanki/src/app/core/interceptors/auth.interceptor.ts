import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from '@core/services/auth.service';
import { environment } from '../../../environments/environment';

const PUBLIC_AUTH_ENDPOINTS = [
  '/auth/login',
  '/auth/connexion',
  '/auth/inscrire',
  '/auth/refresh',
  '/auth/deconnexion',
  '/auth/logout',
  '/auth/otp/',
  '/auth/mot-de-passe/',
  '/auth/social/login',
  '/auth/social/connexion',
];

const RETRY_HEADER = 'X-Njangi-Auth-Retried';

function isApiRequest(url: string): boolean {
  return url.startsWith(environment.apiUrl);
}

function isPublicAuthEndpoint(url: string): boolean {
  return PUBLIC_AUTH_ENDPOINTS.some((endpoint) => url.includes(endpoint));
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const apiReq = isApiRequest(req.url);
  const publicAuth = isPublicAuthEndpoint(req.url);

  if (!apiReq || publicAuth) {
    return next(req);
  }

  const authService = inject(AuthService);
  const router = inject(Router);
  const token = authService.session().token;

  const authenticatedReq =
    token && !req.headers.has('Authorization')
      ? req.clone({
          setHeaders: {
            Authorization: `Bearer ${token}`,
          },
        })
      : req;

  return next(authenticatedReq).pipe(
    catchError((error: unknown) => {
      const dejaReessaye = req.headers.has(RETRY_HEADER);
      if (error instanceof HttpErrorResponse && error.status === 401) {
        if (!dejaReessaye && authService.session().refreshToken && !authService.estModeDemo()) {
          return authService.rafraichirSession().pipe(
            switchMap((nouveauToken) => {
              if (!nouveauToken) {
                authService.deconnecter('Votre session a expiré. Veuillez vous reconnecter.');
                router.navigate(['/login']);
                return throwError(() => error);
              }
              const retriedReq = req.clone({
                setHeaders: {
                  Authorization: `Bearer ${nouveauToken}`,
                  [RETRY_HEADER]: '1',
                },
              });
              return next(retriedReq);
            })
          );
        }

        authService.deconnecter('Votre session a expiré. Veuillez vous reconnecter.');
        router.navigate(['/login']);
      }
      return throwError(() => error);
    })
  );
};
