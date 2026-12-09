import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { PaiementFormComponent } from './paiement-form.component';

describe('PaiementFormComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [PaiementFormComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  it('impose une preuve de recu obligatoire pour le mode CASH et pas pour MTN MoMo', () => {
    const fixture = TestBed.createComponent(PaiementFormComponent);
    const comp = fixture.componentInstance;

    comp.membreId.set('usr-1');
    comp.montantXaf.set(50000);
    comp.onModePaiementChange('CASH');
    comp.preuveRecuUrl.set('');
    expect(comp.isValid()).toBe(false);

    comp.preuveRecuUrl.set('/api/v1/paiements/preuves/recu.jpg');
    expect(comp.isValid()).toBe(true);

    comp.preuveRecuUrl.set('');
    comp.onModePaiementChange('MTN_MOMO');
    expect(comp.isValid()).toBe(true);
  });

  it('calcule correctement le devis Diaspora EUR selon la parite BEAC', () => {
    const fixture = TestBed.createComponent(PaiementFormComponent);
    const comp = fixture.componentInstance;

    comp.montantXaf.set(65596);
    comp.deviseDiaspora.set('EUR');
    expect(comp.tauxChangeAffiche()).toBeCloseTo(655.957, 3);
    expect(comp.montantDeviseEstime()).toBeCloseTo(100, 1);
  });
});
