import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { AuthService } from '@core/services/auth.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { ReunionLiveComponent } from './reunion-live.component';

describe('ReunionLiveComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ReunionLiveComponent],
      providers: [
        provideRouter([{ path: 'dashboard', component: ReunionLiveComponent }]),
        provideHttpClient(),
      ],
    });
  });

  it('permet de planifier une seance, gerer l ordre du jour, calculer le quorum et rediger le PV secretaire', () => {
    const authService = TestBed.inject(AuthService);
    authService.connexionDemo();
    const tontineService = TestBed.inject(TontineStateService);
    authService.changerRoleActifDansGroupe(tontineService.groupeActif().id, 'SECRETAIRE');

    const fixture = TestBed.createComponent(ReunionLiveComponent);
    fixture.detectChanges();
    const comp = fixture.componentInstance;

    expect(comp.peutConduireSeance()).toBe(true);

    // 1. Planifier une nouvelle séance via Signal Form
    comp.ouvrirFormPlanifier();
    expect(comp.afficherFormPlanifier()).toBe(true);
    expect(comp.planFormValide()).toBe(true);

    comp.planTitre.set('Séance test #99 — Bureau');
    comp.planDate.set('2026-12-20');
    comp.planHeure.set('18:00');
    comp.planLieu.set('Salle communautaire Bonapriso');
    comp.soumettrePlanification();
    fixture.detectChanges();

    expect(comp.afficherFormPlanifier()).toBe(false);
    expect(comp.reunion()?.titre).toBe('Séance test #99 — Bureau');
    expect(comp.reunion()?.statut).toBe('PLANIFIEE');

    // 2. Ouvrir la séance en direct
    comp.ouvrirSeanceEnDirect();
    fixture.detectChanges();
    expect(comp.reunion()?.statut).toBe('EN_COURS');

    // 3. Émargement & calcul du quorum temps réel
    const lignes = comp.lignesPresence();
    expect(lignes.length).toBeGreaterThan(0);
    comp.marquerPresence(lignes[0].membreId, 'PRESENT');
    fixture.detectChanges();
    expect(comp.quorumStats().presents).toBeGreaterThanOrEqual(1);
    expect(comp.quorumStats().pourcentage).toBeGreaterThan(0);

    // 4. Ordre du jour interactif
    const nbAvant = comp.pointsOrdreEdition().length;
    comp.nouveauPointOrdre.set('Validation des comptes de secours');
    comp.ajouterPointOrdre();
    expect(comp.pointsOrdreEdition().length).toBe(nbAvant + 1);
    expect(comp.ordreJourModifie()).toBe(true);

    comp.basculerPointCoche(0);
    expect(comp.estPointCoche(0)).toBe(true);
    expect(comp.nbPointsTraites()).toBe(1);

    comp.sauvegarderOrdreDuJour();
    expect(comp.ordreJourModifie()).toBe(false);

    // 5. Pré-remplissage et enregistrement du rapport / PV du Secrétaire
    comp.preremplirModelePv();
    expect(comp.compteRenduTexte()).toContain('Séance test #99 — Bureau');

    comp.enregistrerRapport(false);
    expect(comp.reunion()?.compteRenduRedige).toContain('Séance test #99 — Bureau');
    expect(comp.reunion()?.statut).toBe('EN_COURS');

    comp.enregistrerRapport(true);
    fixture.detectChanges();
    expect(comp.estCloturee()).toBe(true);
  });
});
