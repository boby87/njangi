import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TourPot } from '@shared/models/cotisation.model';
import { PotTourComponent } from './pot-tour.component';

describe('PotTourComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [PotTourComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  it('ouvre la modale de decaissement 2FA et calcule le montant net apres frais de gestion', () => {
    const fixture = TestBed.createComponent(PotTourComponent);
    const comp = fixture.componentInstance;

    const pot: TourPot = {
      id: 'pot-1',
      groupeId: 'grp-1',
      sessionId: 'sess-1',
      numeroTour: 1,
      beneficiaireMembreId: 'usr-1',
      beneficiaireNom: 'Jean-Paul Mbarga',
      montantTheoriqueXaf: 250000,
      montantReelVerseXaf: 0,
      dateAttribution: '2026-12-10',
      statut: 'PRET_POUR_VERSEMENT',
    };

    comp.ouvrirModalDecaissement(pot);
    expect(comp.potSelectionne()?.id).toBe('pot-1');
    expect(comp.montantNetCalcule()).toBe(250000);

    comp.fraisGestionXaf.set(5000);
    expect(comp.montantNetCalcule()).toBe(245000);

    comp.fermerModalDecaissement();
    expect(comp.potSelectionne()).toBeNull();
  });
});
