import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ProfilComponent } from './profil.component';

describe('ProfilComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ProfilComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  it('valide le numero E.164/Cameroun et le code OTP 6 chiffres', () => {
    const fixture = TestBed.createComponent(ProfilComponent);
    const comp = fixture.componentInstance;

    expect(comp.isTelephoneValide()).toBe(false);
    comp.telephoneInput.set('+237697051625');
    expect(comp.isTelephoneValide()).toBe(true);

    comp.telephoneInput.set('697051625');
    expect(comp.isTelephoneValide()).toBe(true);

    comp.otpInput.set('12345');
    expect(comp.isOtpValide()).toBe(false);
    comp.otpInput.set('123456');
    expect(comp.isOtpValide()).toBe(true);
  });

  it('reinitialise l etat OTP quand le numero de telephone est modifie', () => {
    const fixture = TestBed.createComponent(ProfilComponent);
    const comp = fixture.componentInstance;

    comp.otpEnvoye.set(true);
    comp.otpInput.set('123456');
    comp.onTelephoneInput({ target: { value: '+33612345678' } } as unknown as Event);

    expect(comp.telephoneInput()).toBe('+33612345678');
    expect(comp.otpEnvoye()).toBe(false);
    expect(comp.otpInput()).toBe('');
  });

  it('valide le formulaire d edition de profil (prenom, nom et URL photo securisee)', () => {
    const fixture = TestBed.createComponent(ProfilComponent);
    const comp = fixture.componentInstance;

    comp.ouvrirEditionProfil();
    expect(comp.editionProfilOuverte()).toBe(true);

    comp.prenomEdit.set('G');
    comp.nomEdit.set('Fokou');
    expect(comp.isProfilEditValide()).toBe(false);

    comp.prenomEdit.set('Ghislain');
    comp.photoUrlEdit.set('javascript:alert(1)');
    expect(comp.isProfilEditValide()).toBe(false);

    comp.photoUrlEdit.set('https://njangi.kopsdev.com/icon-192.png');
    expect(comp.isProfilEditValide()).toBe(true);
  });
});
