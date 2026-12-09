import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { MonEtatComponent } from './mon-etat.component';

describe('MonEtatComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [MonEtatComponent],
      providers: [provideRouter([]), provideHttpClient()],
    });
  });

  it('calcule le bilan personnel et bascule les onglets et filtres reactivement', () => {
    const fixture = TestBed.createComponent(MonEtatComponent);
    fixture.detectChanges();

    const comp = fixture.componentInstance;
    const bilan = comp.bilan();

    expect(bilan.totalCotiseXaf).toBeGreaterThanOrEqual(0);
    expect(bilan.resteTotalAPayerXaf).toBe(bilan.resteCotisationsXaf + bilan.totalPenalitesDuesXaf);
    expect(bilan.tauxAssiduitePct).toBeGreaterThanOrEqual(0);
    expect(bilan.tauxAssiduitePct).toBeLessThanOrEqual(100);

    expect(comp.ongletActif()).toBe('COTISATIONS');
    comp.choisirOnglet('PAIEMENTS');
    expect(comp.ongletActif()).toBe('PAIEMENTS');
    comp.choisirOnglet('PENALITES');
    expect(comp.ongletActif()).toBe('PENALITES');
    comp.choisirOnglet('PRESENCES');
    expect(comp.ongletActif()).toBe('PRESENCES');
    comp.choisirOnglet('PRETS_PARTS');
    expect(comp.ongletActif()).toBe('PRETS_PARTS');
    expect(comp.monNombreParts()).toBeGreaterThanOrEqual(0.5);
    expect(comp.monRestePretsXaf()).toBeGreaterThanOrEqual(0);

    comp.choisirFiltreCotisation('A_PAYER');
    expect(comp.cotisationsFiltrees().every((c) => c.statut !== 'PAYE')).toBe(true);
    comp.choisirFiltreCotisation('PAYEES');
    expect(comp.cotisationsFiltrees().every((c) => c.statut === 'PAYE')).toBe(true);
  });
});
