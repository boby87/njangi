import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { NjangiV2Component } from './njangi-v2.component';
import { EncherePotItem } from '@core/services/njangi-v2.service';

describe('NjangiV2Component', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [NjangiV2Component],
      providers: [provideRouter([]), provideHttpClient()],
    });
  });

  it('calcule en temps reel les interets de pret (F-26) et les cotisations par parts (F-27)', () => {
    const fixture = TestBed.createComponent(NjangiV2Component);
    fixture.detectChanges();

    const comp = fixture.componentInstance;

    // F-26 : 100 000 XAF à 5%/mois sur 3 mois => 15 000 XAF d'intérêts, 115 000 XAF total dû
    comp.pretMontantStr.set('100000');
    comp.pretTauxStr.set('5');
    comp.pretDureeStr.set('3');
    expect(comp.pretInteretsEstimes()).toBe(15000);
    expect(comp.pretTotalDuEstime()).toBe(115000);

    // F-27 : Validation des demi-parts et parts multiples
    comp.choisirPresetPart(0.5);
    expect(comp.partEstDemiOuMultipleValide()).toBe(true);
    expect(comp.partCotisationCalculee()).toBe(Math.round(comp.cotisationBaseGroupe() * 0.5));

    comp.choisirPresetPart(2);
    expect(comp.partEstDemiOuMultipleValide()).toBe(true);
    expect(comp.partCotisationCalculee()).toBe(comp.cotisationBaseGroupe() * 2);

    comp.partNombreStr.set('1.3');
    expect(comp.partEstDemiOuMultipleValide()).toBe(false);
  });

  it('bascule les onglets et valide les offres croissantes sur les encheres (F-28)', () => {
    const fixture = TestBed.createComponent(NjangiV2Component);
    fixture.detectChanges();

    const comp = fixture.componentInstance;
    expect(comp.ongletActif()).toBe('PRETS');
    comp.choisirOnglet('PARTS');
    expect(comp.ongletActif()).toBe('PARTS');
    comp.choisirOnglet('ENCHERES');
    expect(comp.ongletActif()).toBe('ENCHERES');

    const enchere: EncherePotItem = {
      id: 'enc-test',
      groupeId: 'grp-1',
      libelle: 'Vente Test',
      montantPotXaf: 500000,
      miseMinimaleXaf: 15000,
      meilleureOffreXaf: 30000,
      statut: 'OUVERTE',
      ouverteLe: '2026-12-09T10:00:00',
      offres: [],
    };

    // Suggestion automatique > 30 000 et < 500 000
    expect(comp.estOffreValide(enchere)).toBe(true);

    // Offre <= meilleure offre => rejetée
    comp.offresSaisies.set({ 'enc-test': '30000' });
    expect(comp.estOffreValide(enchere)).toBe(false);

    // Offre >= pot => rejetée
    comp.offresSaisies.set({ 'enc-test': '500000' });
    expect(comp.estOffreValide(enchere)).toBe(false);

    // Offre valide
    comp.offresSaisies.set({ 'enc-test': '45000' });
    expect(comp.estOffreValide(enchere)).toBe(true);
  });
});
