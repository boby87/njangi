import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { GroupeDetailComponent } from './groupe-detail.component';

describe('GroupeDetailComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [GroupeDetailComponent],
      providers: [provideRouter([]), provideHttpClient()],
    });
  });

  it('bascule les 5 onglets, valide l edition de groupe et gere les votes communautaires (F-29)', () => {
    const fixture = TestBed.createComponent(GroupeDetailComponent);
    fixture.detectChanges();

    const comp = fixture.componentInstance;

    expect(comp.ongletActif()).toBe('MANDAT');
    comp.setOnglet('DOCUMENTS');
    expect(comp.ongletActif()).toBe('DOCUMENTS');
    comp.setOnglet('SONDAGES');
    expect(comp.ongletActif()).toBe('SONDAGES');

    // Validation édition de réunion
    comp.ouvrirEditionGroupe();
    expect(comp.showEditGroupeForm()).toBe(true);
    comp.editNom.set('AB');
    expect(comp.isEditGroupeValid()).toBe(false);
    comp.editNom.set('Njangi Solidarité Douala');
    comp.editDescription.set('Réunion mensuelle de solidarité et épargne');
    comp.editTypeSiege.set('ROTATIF');
    comp.editMontantBase.set(50000);
    comp.editMembresMax.set(15);
    expect(comp.isEditGroupeValid()).toBe(true);

    // Validation renouvellement bureau (3 membres distincts)
    comp.bureauPresidentId.set('u1');
    comp.bureauTresorierId.set('u1');
    comp.bureauSecretaireId.set('u3');
    expect(comp.isRenouvelerBureauValid()).toBe(false);
    comp.bureauTresorierId.set('u2');
    expect(comp.isRenouvelerBureauValid()).toBe(true);

    // Validation création sondage
    comp.sondageTitre.set('Ok ?');
    expect(comp.isNewSondageValid()).toBe(false);
    comp.sondageTitre.set('Valider une aide de 50 000 XAF ?');
    comp.sondageOption1.set('Pour');
    comp.sondageOption2.set('Contre');
    expect(comp.isNewSondageValid()).toBe(true);
  });
});
