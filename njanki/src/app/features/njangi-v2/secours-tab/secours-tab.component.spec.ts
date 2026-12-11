import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { AuthService } from '@core/services/auth.service';
import { SecoursTabComponent } from './secours-tab.component';

describe('SecoursTabComponent (F-32)', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [SecoursTabComponent],
      providers: [
        provideHttpClient(),
        provideRouter([{ path: 'dashboard', redirectTo: '' }]),
      ],
    });
    const authService = TestBed.inject(AuthService);
    authService.connexionDemo();
  });

  it('gere le cycle complet Caisse Secours : demande, approbation bureau et decaissement avec mise a jour du solde', () => {
    const fixture = TestBed.createComponent(SecoursTabComponent);
    fixture.componentRef.setInput('groupeId', 'grp-1');
    fixture.componentRef.setInput('membres', [
      { id: 'u1', nomComplet: 'Jean-Paul Kamga' },
      { id: 'u2', nomComplet: 'Clarisse Ngo Bika' },
    ]);
    fixture.componentRef.setInput('peutGererBureau', true);
    fixture.detectChanges();

    const comp = fixture.componentInstance;
    const soldeInitial = comp.bilan()!.soldeDisponibleSecoursXaf;
    expect(soldeInitial).toBeGreaterThan(0);

    // 1. Soumettre une demande d'aide secours
    comp.basculerFormDemande();
    comp.beneficiaireId.set('u1');
    comp.typeEvenement.set('MARIAGE');
    comp.montantDemandeStr.set('40000');
    comp.description.set('Mariage coutumier à Douala');
    expect(comp.formDemandeValide()).toBe(true);
    comp.soumettreDemande();
    fixture.detectChanges();

    const creee = comp.aides().find((a) => a.typeEvenement === 'MARIAGE');
    expect(creee).toBeDefined();
    expect(creee!.statut).toBe('DEMANDEE');

    // 2. Approbation par le Bureau (montant ajusté à 35 000 XAF)
    comp.ouvrirDecision(creee!, true);
    comp.decisionMontantStr.set('35000');
    comp.decisionMotif.set('Barème mariage du règlement intérieur');
    comp.confirmerDecision(creee!);
    fixture.detectChanges();

    const approuvee = comp.aides().find((a) => a.id === creee!.id);
    expect(approuvee?.statut).toBe('APPROUVEE');
    expect(approuvee?.montantAccordeXaf).toBe(35000);

    // 3. Décaissement officiel par le Trésorier
    comp.ouvrirVersement(approuvee!);
    comp.versementMode.set('MTN_MOMO');
    comp.versementReference.set('MOMO-SEC-99');
    comp.confirmerVersement(approuvee!);
    fixture.detectChanges();

    const versee = comp.aides().find((a) => a.id === creee!.id);
    expect(versee?.statut).toBe('VERSEE');
    expect(versee?.referenceVersement).toBe('MOMO-SEC-99');
    expect(comp.bilan()!.soldeDisponibleSecoursXaf).toBe(soldeInitial - 35000);
  });
});
