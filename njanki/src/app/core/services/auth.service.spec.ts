import { PLATFORM_ID } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';

describe('AuthService', () => {
  let service: AuthService;
  let httpMock: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    sessionStorage.clear();

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: PLATFORM_ID, useValue: 'browser' },
      ],
    });

    service = TestBed.inject(AuthService);
    httpMock = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  });

  afterEach(() => {
    httpMock.verify();
    sessionStorage.clear();
  });

  it('starts unauthenticated when sessionStorage is empty', () => {
    expect(service.estConnecte()).toBe(false);
    expect(service.session().token).toBe('');
    expect(service.utilisateur().id).toBe('');
  });

  it('calls POST /auth/otp/demander and updates OTP state', () => {
    let completed = false;
    service.demanderOtp('+237699123456').subscribe((res) => {
      expect(res.success).toBe(true);
      completed = true;
    });

    const req = httpMock.expectOne(`${environment.apiUrl}/auth/otp/demander`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ identifiant: '+237699123456' });

    req.flush({
      success: true,
      message: 'Code OTP généré avec succès',
      data: null,
    });

    expect(completed).toBe(true);
    expect(service.otpEnvoye()).toBe(true);
    expect(service.dernierIdentifiant()).toBe('+237699123456');
  });

  it('verifies OTP, stores JWT + user in sessionStorage, and loads adhesions', () => {
    let loginResult = false;
    service.verifierOtp('+237699123456', '123456').subscribe((ok) => {
      loginResult = ok;
    });

    const otpReq = httpMock.expectOne(`${environment.apiUrl}/auth/otp/verifier`);
    expect(otpReq.request.method).toBe('POST');
    expect(otpReq.request.body).toEqual({ identifiant: '+237699123456', code: '123456' });

    otpReq.flush({
      success: true,
      message: 'Authentification par OTP réussie',
      data: {
        accessToken: 'jwt-real-token-123',
        tokenType: 'Bearer',
        expiresIn: 86400,
        utilisateur: {
          id: '550e8400-e29b-41d4-a716-446655440000',
          telephone: '+237699123456',
          email: 'jp.mbarga@njangi.cm',
          nom: 'Mbarga',
          prenom: 'Jean-Paul',
          ville: 'Douala',
          pays: 'Cameroun',
          statut: 'ACTIF',
          creeLe: '2026-01-15T10:00:00',
        },
      },
    });

    const adhReq = httpMock.expectOne(
      `${environment.apiUrl}/membres/utilisateurs/550e8400-e29b-41d4-a716-446655440000/adhesions`
    );
    expect(adhReq.request.method).toBe('GET');

    adhReq.flush([
      {
        id: 'adh-1',
        utilisateurId: '550e8400-e29b-41d4-a716-446655440000',
        groupeId: 'grp-100',
        role: 'PRESIDENT',
        statut: 'ACTIF',
        rejointLe: '2026-02-01T08:00:00',
      },
    ]);

    expect(loginResult).toBe(true);
    expect(service.estConnecte()).toBe(true);
    expect(service.session().token).toBe('jwt-real-token-123');
    expect(service.utilisateur().nom).toBe('Mbarga');
    expect(service.adhesions().length).toBe(1);
    expect(service.groupeActifId()).toBe('grp-100');

    const stored = sessionStorage.getItem('njangi_web_session');
    expect(stored).toBeTruthy();
    expect(stored).toContain('jwt-real-token-123');
  });

  it('falls back to empty adhesions when adhesions endpoint fails', () => {
    let loginResult = false;
    service.verifierOtp('+237699123456', '654321').subscribe((ok) => {
      loginResult = ok;
    });

    const otpReq = httpMock.expectOne(`${environment.apiUrl}/auth/otp/verifier`);
    otpReq.flush({
      success: true,
      message: 'OK',
      data: {
        accessToken: 'jwt-fallback-token',
        utilisateur: {
          id: 'usr-fallback-1',
          telephone: '+237699123456',
          nom: 'Kamga',
          prenom: 'Pierre',
        },
      },
    });

    const adhReq = httpMock.expectOne(
      `${environment.apiUrl}/membres/utilisateurs/usr-fallback-1/adhesions`
    );
    adhReq.flush('Not Found', { status: 404, statusText: 'Not Found' });

    expect(loginResult).toBe(true);
    expect(service.estConnecte()).toBe(true);
    expect(service.adhesions()).toEqual([]);
  });

  it('clears session, removes sessionStorage, and navigates to /login on deconnecter', () => {
    const navigateSpy = vi.spyOn(router, 'navigate');
    service.session.set({
      membre: {
        id: 'usr-1',
        nom: 'Mbarga',
        prenom: 'Jean-Paul',
        telephone: '+237699123456',
        email: 'jp@njangi.cm',
        ville: 'Douala',
        pays: 'Cameroun',
        dateInscription: '2026-01-01',
        estVerifieKyc: true,
      },
      token: 'jwt-to-clear',
      adhesions: [],
      groupeActifId: 'grp-1',
    });
    sessionStorage.setItem('njangi_web_session', JSON.stringify(service.session()));

    service.deconnecter();

    expect(service.estConnecte()).toBe(false);
    expect(service.session().token).toBe('');
    expect(sessionStorage.getItem('njangi_web_session')).toBeNull();
    expect(navigateSpy).toHaveBeenCalledWith(['/login']);
  });

  it('activates demo session with Jean-Paul Mbarga and navigates to /dashboard on connexionDemo', () => {
    const navigateSpy = vi.spyOn(router, 'navigate');

    service.connexionDemo();

    expect(service.estConnecte()).toBe(true);
    expect(service.estModeDemo()).toBe(true);
    expect(service.utilisateur().id).toBe('usr-1');
    expect(service.utilisateur().nom).toBe('Mbarga');
    expect(service.adhesions().length).toBe(3);
    expect(service.groupeActifId()).toBe('grp-1');
    expect(navigateSpy).toHaveBeenCalledWith(['/dashboard']);
  });

  it('loads public SSO config from GET /auth/social/config', () => {
    let configResult: {
      googleEnabled: boolean;
      googleClientId: string;
      devFallbackEnabled: boolean;
      appleEnabled: boolean;
      appleClientId: string;
      facebookEnabled: boolean;
      facebookAppId: string;
    } | null = null;
    service.chargerConfigSso().subscribe((cfg) => {
      configResult = cfg;
    });

    const req = httpMock.expectOne(`${environment.apiUrl}/auth/social/config`);
    expect(req.request.method).toBe('GET');
    req.flush({
      success: true,
      message: 'OK',
      data: {
        googleEnabled: true,
        googleClientId: '12345-web.apps.googleusercontent.com',
        devFallbackEnabled: false,
        appleEnabled: true,
        appleClientId: 'com.njangi.web',
        facebookEnabled: false,
        facebookAppId: '',
      },
    });

    expect(configResult).toEqual({
      googleEnabled: true,
      googleClientId: '12345-web.apps.googleusercontent.com',
      devFallbackEnabled: false,
      appleEnabled: true,
      appleClientId: 'com.njangi.web',
      facebookEnabled: false,
      facebookAppId: '',
    });
  });

  it('sends only provider and Google ID token on connexionGoogleAvecToken', () => {
    let socialResult: { succes: boolean; telephoneRequis: boolean } | null = null;
    service.connexionGoogleAvecToken('signed.google.jwt.token').subscribe((res) => {
      socialResult = res;
    });

    const req = httpMock.expectOne(`${environment.apiUrl}/auth/social/login`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      provider: 'GOOGLE',
      token: 'signed.google.jwt.token',
    });

    req.flush({
      success: true,
      message: 'Connexion sociale réussie',
      data: {
        accessToken: 'njangi-jwt-after-google',
        telephoneRequis: true,
        utilisateur: {
          id: 'usr-google-1',
          email: 'mbarga@gmail.com',
          nom: 'Mbarga',
          prenom: 'Paul',
          statut: 'ACTIF',
        },
      },
    });

    const adhReq = httpMock.expectOne(
      `${environment.apiUrl}/membres/utilisateurs/usr-google-1/adhesions`
    );
    adhReq.flush([]);

    expect(socialResult).toEqual({ succes: true, telephoneRequis: true });
    expect(service.estConnecte()).toBe(true);
    expect(service.utilisateur().email).toBe('mbarga@gmail.com');
  });

  it('registers a new user by email and password via POST /auth/inscrire', () => {
    let created = false;
    service
      .inscrire({
        email: 'Alice.Mbarga@Njangi.cm',
        motDePasse: 'Secret123!',
        nom: 'Mbarga',
        prenom: 'Alice',
      })
      .subscribe((ok) => {
        created = ok;
      });

    const req = httpMock.expectOne(`${environment.apiUrl}/auth/inscrire`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      email: 'alice.mbarga@njangi.cm',
      motDePasse: 'Secret123!',
      nom: 'Mbarga',
      prenom: 'Alice',
      pays: 'Cameroun',
      cguAcceptees: true,
      versionCgu: '2026.1',
    });

    req.flush({
      success: true,
      message: 'Compte Njangi créé avec succès',
      data: {
        accessToken: 'jwt-email-signup',
        utilisateur: {
          id: 'usr-email-1',
          email: 'alice.mbarga@njangi.cm',
          nom: 'Mbarga',
          prenom: 'Alice',
          statut: 'ACTIF',
        },
      },
    });

    const adhReq = httpMock.expectOne(
      `${environment.apiUrl}/membres/utilisateurs/usr-email-1/adhesions`
    );
    adhReq.flush([]);

    expect(created).toBe(true);
    expect(service.estConnecte()).toBe(true);
    expect(service.utilisateur().email).toBe('alice.mbarga@njangi.cm');
  });

  it('requests and confirms password reset by email OTP', () => {
    let requested = false;
    service.demanderReinitialisationMotDePasse('Alice@Njangi.cm').subscribe((res) => {
      requested = res.success;
    });

    const forgotReq = httpMock.expectOne(`${environment.apiUrl}/auth/mot-de-passe/oublie`);
    expect(forgotReq.request.method).toBe('POST');
    expect(forgotReq.request.body).toEqual({ email: 'alice@njangi.cm' });
    forgotReq.flush({ success: true, message: 'Code envoyé', data: null });
    expect(requested).toBe(true);

    let resetDone = false;
    service.reinitialiserMotDePasse('Alice@Njangi.cm', '482910', 'NouveauPass123!').subscribe((res) => {
      resetDone = res.success;
    });

    const resetReq = httpMock.expectOne(`${environment.apiUrl}/auth/mot-de-passe/reinitialiser`);
    expect(resetReq.request.method).toBe('POST');
    expect(resetReq.request.body).toEqual({
      email: 'alice@njangi.cm',
      codeOtp: '482910',
      nouveauMotDePasse: 'NouveauPass123!',
    });
    resetReq.flush({ success: true, message: 'Mot de passe réinitialisé', data: null });
    expect(resetDone).toBe(true);
  });

  it('exports GDPR personal data via GET /auth/rgpd/export and deletes account via DELETE /auth/rgpd/compte', () => {
    let exported: unknown = null;
    service.exporterDonneesRgpd().subscribe((data) => {
      exported = data;
    });

    const exportReq = httpMock.expectOne(`${environment.apiUrl}/auth/rgpd/export`);
    expect(exportReq.request.method).toBe('GET');
    exportReq.flush({
      success: true,
      message: 'Export RGPD',
      data: { profil: { email: 'alice.mbarga@njangi.cm' } },
    });
    expect(exported).toEqual({ profil: { email: 'alice.mbarga@njangi.cm' } });

    let deleteRes: { succes: boolean; message: string } | null = null;
    service.supprimerCompteRgpd().subscribe((res) => {
      deleteRes = res;
    });

    const delReq = httpMock.expectOne(`${environment.apiUrl}/auth/rgpd/compte`);
    expect(delReq.request.method).toBe('DELETE');
    delReq.flush({
      success: true,
      message: 'Compte anonymisé',
      data: null,
    });
    expect(deleteRes).toEqual({ succes: true, message: 'Compte anonymisé' });
  });
});
