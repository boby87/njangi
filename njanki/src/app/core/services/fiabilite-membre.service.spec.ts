import { TestBed } from '@angular/core/testing';
import { FiabiliteMembreService } from './fiabilite-membre.service';
import { Cotisation } from '@shared/models/cotisation.model';
import { Penalite } from '@shared/models/penalite.model';
import { Reunion } from '@shared/models/reunion.model';
import { PretCaisseItem } from './njangi-v2.service';

describe('FiabiliteMembreService (F-38 — Indice Njangi 0–100)', () => {
  let service: FiabiliteMembreService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(FiabiliteMembreService);
  });

  const makeCotisation = (
    id: string,
    membreId: string,
    statut: Cotisation['statut'],
    dateEcheance: string,
    montantAttenduXaf = 25000
  ): Cotisation => ({
    id,
    groupeId: 'grp-1',
    sessionId: 'ses-1',
    membreId,
    membreNom: 'Membre Test',
    typeCotisation: 'ROTATIVE_POT',
    montantAttenduXaf,
    montantPayeXaf: statut === 'PAYE' ? montantAttenduXaf : 0,
    dateEcheance,
    statut,
  });

  const makeReunion = (
    id: string,
    membreId: string,
    statut: 'PRESENT' | 'RETARD' | 'EXCUSE' | 'ABSENT_NON_JUSTIFIE',
    procuration = false,
    mandataireId?: string
  ): Reunion => ({
    id,
    groupeId: 'grp-1',
    sessionId: 'ses-1',
    numeroOrdre: 1,
    titre: 'Séance test',
    dateReunion: '2026-10-01',
    heureDebut: '16:00',
    lieuAdresse: 'Douala',
    typeSiege: 'FIXE',
    statut: 'CLOTUREE',
    ordreDuJour: [],
    totalCollecteSeanceXaf: 0,
    totalAmendesSeanceXaf: 0,
    presences: [
      {
        reunionId: id,
        membreId,
        membreNom: 'Membre Test',
        statut,
        procuration,
        mandataireId,
      },
    ],
  });

  it('attribue un score EXEMPLAIRE (95-100), la serie, les badges et avis RECOMMANDE a un membre parfait', () => {
    const cotisations = [
      makeCotisation('c1', 'm1', 'PAYE', '2026-08-01'),
      makeCotisation('c2', 'm1', 'PAYE', '2026-09-01'),
      makeCotisation('c3', 'm1', 'PAYE', '2026-10-01'),
    ];
    const reunions = [
      makeReunion('r1', 'm1', 'PRESENT'),
      makeReunion('r2', 'm1', 'PRESENT'),
    ];
    const prets: PretCaisseItem[] = [
      {
        id: 'p1',
        groupeId: 'grp-1',
        emprunteurId: 'm1',
        emprunteurNom: 'Membre Test',
        montantPrincipalXaf: 100000,
        tauxInteretMensuel: 5,
        dureeMois: 2,
        montantInteretsXaf: 10000,
        montantTotalDuXaf: 110000,
        montantRembourseXaf: 110000,
        resteAPayerXaf: 0,
        statut: 'REMBOURSE',
        dateOctroi: '2026-07-01',
        dateEcheance: '2026-09-01',
      },
    ];

    const res = service.calculerScoreMembre('m1', {
      cotisations,
      penalites: [],
      reunions,
      prets,
    });

    expect(res.score).toBe(100);
    expect(res.niveau).toBe('EXEMPLAIRE');
    expect(res.serieCotisationsAJour).toBe(3);
    expect(res.avisPret).toBe('RECOMMANDE');
    expect(res.badges.map((b) => b.code)).toContain('PILIER_TONTINE');
    expect(res.badges.map((b) => b.code)).toContain('SERIE_PONCTUALITE');
    expect(res.badges.map((b) => b.code)).toContain('BON_EMPRUNTEUR');
  });

  it('valorise la representation par procuration Diaspora (90% assiduite + badge Diaspora)', () => {
    const res = service.calculerScoreMembre('m-diasp', {
      cotisations: [makeCotisation('c1', 'm-diasp', 'PAYE', '2026-10-01')],
      penalites: [],
      reunions: [
        makeReunion('r1', 'm-diasp', 'EXCUSE', true, 'm-mandataire'),
        makeReunion('r2', 'm-diasp', 'EXCUSE', true, 'm-mandataire'),
      ],
    });

    expect(res.tauxAssiduitePct).toBe(90);
    expect(res.nbProcurationsValides).toBe(2);
    expect(res.niveau).toBe('EXEMPLAIRE');
    expect(res.badges.map((b) => b.code)).toContain('DIASPORA_ACTIF');
  });

  it('penalise les retards, amendes impayees et pret en retard avec avis DECONSEILLE', () => {
    const cotisations = [
      makeCotisation('c1', 'm2', 'EN_RETARD', '2026-09-01'),
      makeCotisation('c2', 'm2', 'PENALISE', '2026-10-01'),
    ];
    const penalites: Penalite[] = [
      {
        id: 'pen1',
        groupeId: 'grp-1',
        sessionId: 'ses-1',
        membreId: 'm2',
        membreNom: 'Retardataire',
        typeInfraction: 'RETARD_PAIEMENT',
        motif: 'Retard octobre',
        montantXaf: 2500,
        statut: 'EN_ATTENTE',
        dateApplication: '2026-10-05',
        appliqueParNom: 'Président',
      },
    ];
    const reunions = [makeReunion('r1', 'm2', 'ABSENT_NON_JUSTIFIE')];
    const prets: PretCaisseItem[] = [
      {
        id: 'p2',
        groupeId: 'grp-1',
        emprunteurId: 'm2',
        emprunteurNom: 'Retardataire',
        montantPrincipalXaf: 50000,
        tauxInteretMensuel: 5,
        dureeMois: 1,
        montantInteretsXaf: 2500,
        montantTotalDuXaf: 52500,
        montantRembourseXaf: 0,
        resteAPayerXaf: 52500,
        statut: 'EN_RETARD',
        dateOctroi: '2026-08-01',
        dateEcheance: '2026-09-01',
      },
    ];

    const res = service.calculerScoreMembre('m2', {
      cotisations,
      penalites,
      reunions,
      prets,
    });

    expect(res.score).toBeLessThan(35);
    expect(res.niveau).toBe('RISQUE');
    expect(res.avisPret).toBe('DECONSEILLE');
    expect(res.resteDuTotalXaf).toBe(52500);
    expect(res.nbPretsEnRetard).toBe(1);
  });
});
