import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { LoginComponent } from './login.component';

describe('LoginComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [LoginComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  it('valide les formulaires Signal de connexion, OTP et inscription', () => {
    const fixture = TestBed.createComponent(LoginComponent);
    const comp = fixture.componentInstance;

    expect(comp.isConnexionMotDePasseValide()).toBe(false);
    comp.emailConnexion.set('membre@njangi.cm');
    comp.motDePasseConnexion.set('secret123');
    expect(comp.isConnexionMotDePasseValide()).toBe(true);

    comp.choisirMethodeConnexion('OTP');
    comp.telephoneOuEmail.set('+237697051625');
    expect(comp.isIdentifiantOtpValide()).toBe(true);
    expect(comp.isIdentifiantOtpEmail()).toBe(false);

    comp.telephoneOuEmail.set('alice@njangi.cm');
    expect(comp.isIdentifiantOtpEmail()).toBe(true);

    comp.codeOtp.set('12345');
    expect(comp.isOtpValide()).toBe(false);
    comp.codeOtp.set('123456');
    expect(comp.isOtpValide()).toBe(true);
  });

  it('exige le consentement RGPD et la correspondance des mots de passe a l inscription', () => {
    const fixture = TestBed.createComponent(LoginComponent);
    const comp = fixture.componentInstance;

    comp.prenomInscription.set('Amina');
    comp.nomInscription.set('Ndiaye');
    comp.emailInscription.set('amina@njangi.cm');
    comp.motDePasseInscription.set('motdepasse1');
    comp.confirmationMotDePasse.set('different');
    comp.cguAcceptees.set(true);
    expect(comp.motsDePasseInscriptionDifferents()).toBe(true);
    expect(comp.isInscriptionValide()).toBe(false);

    comp.confirmationMotDePasse.set('motdepasse1');
    comp.cguAcceptees.set(false);
    expect(comp.isInscriptionValide()).toBe(false);

    comp.cguAcceptees.set(true);
    expect(comp.isInscriptionValide()).toBe(true);
  });

  it('bascule proprement vers mot de passe oublie et reinitialise le delai de renvoi OTP', () => {
    const fixture = TestBed.createComponent(LoginComponent);
    const comp = fixture.componentInstance;

    comp.emailConnexion.set('membre@njangi.cm');
    comp.ouvrirMotDePasseOublie();
    expect(comp.etape()).toBe('MOT_DE_PASSE_OUBLIE');
    expect(comp.emailReset()).toBe('membre@njangi.cm');
    expect(comp.delaiRenvoiOtpSec()).toBe(0);

    comp.retourPrincipal();
    expect(comp.etape()).toBe('PRINCIPAL');
  });
});
