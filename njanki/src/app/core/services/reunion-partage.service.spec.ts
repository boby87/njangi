import { TestBed } from '@angular/core/testing';
import { Groupe } from '@shared/models/groupe.model';
import { Reunion } from '@shared/models/reunion.model';
import { ReunionPartageService } from './reunion-partage.service';

describe('ReunionPartageService (F-33)', () => {
  let service: ReunionPartageService;

  const groupeDemo: Groupe = {
    id: 'grp-1',
    nom: 'Cercle Élite Douala',
    slug: 'cercle-elite-douala',
    description: 'Tontine mensuelle',
    createurMembreId: 'u1',
    typeSiege: 'ROTATIF',
    frequenceReunion: 'MENSUELLE',
    devise: 'XAF',
    nombreMembresMax: 20,
    nombreMembresActuels: 14,
    statut: 'ACTIF',
    premierBureauElu: true,
    soldeCaisseCashXaf: 250000,
    soldeCaisseMobileMoneyXaf: 400000,
    dateCreation: '2026-01-01',
  };

  const reunionDemo: Reunion = {
    id: 'reu-42',
    groupeId: 'grp-1',
    sessionId: 'ses-1',
    numeroOrdre: 4,
    titre: 'Séance #4 — Décembre',
    dateReunion: '2026-12-20',
    heureDebut: '17:30',
    typeSiege: 'ROTATIF',
    hoteNom: 'Jean-Paul Kamga',
    lieuAdresse: 'Bonapriso, Douala',
    ordreDuJour: ['1. Appel nominal', '2. Cotisations & Pot du jour'],
    presences: [],
    totalCollecteSeanceXaf: 500000,
    totalAmendesSeanceXaf: 5000,
    compteRenduRedige: 'Séance tenue dans la convivialité. Pot remis à Clarisse Ngo Bika.',
    statut: 'EN_COURS',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(ReunionPartageService);
  });

  it('genere une convocation WhatsApp formatee avec date, hote, ordre du jour et lien vitrine', () => {
    const msg = service.genererMessageConvocationWhatsApp({
      groupe: groupeDemo,
      reunion: reunionDemo,
      ordreDuJour: reunionDemo.ordreDuJour,
      baseUrl: 'https://njangi.kopsdev.com',
    });

    expect(msg).toContain('CONVOCATION DE SÉANCE — CERCLE ÉLITE DOUALA');
    expect(msg).toContain('20/12/2026 à 17:30');
    expect(msg).toContain('Jean-Paul Kamga');
    expect(msg).toContain('1. Appel nominal');
    expect(msg).toContain('https://njangi.kopsdev.com/tontine/cercle-elite-douala');
  });

  it('genere un bilan de seance WhatsApp incluant quorum, montant encaisse, beneficiaire et prochaine date', () => {
    const msg = service.genererMessageBilanWhatsApp({
      groupe: groupeDemo,
      reunion: reunionDemo,
      ordreDuJour: reunionDemo.ordreDuJour,
      quorum: {
        presents: 12,
        retards: 1,
        excuses: 1,
        absents: 0,
        totalMembres: 14,
        pourcentage: 93,
        quorumAtteint: true,
      },
      totalCollecteXaf: 500000,
      beneficiairePotNom: 'Clarisse Ngo Bika',
      prochaineSeanceDate: '2027-01-17',
      prochaineSeanceLieu: 'Akwa, Douala',
      baseUrl: 'https://njangi.kopsdev.com',
    });

    expect(msg).toContain('BILAN DE SÉANCE — CERCLE ÉLITE DOUALA');
    expect(msg).toContain('93 %');
    expect(msg).toContain('500 000 XAF');
    expect(msg).toContain('Clarisse Ngo Bika');
    expect(msg).toContain('17/01/2027');
  });

  it('genere un fichier iCalendar RFC 5545 (.ics) valide avec rappels J-1 et H-1', () => {
    const ics = service.genererContenuIcs({
      groupe: groupeDemo,
      reunion: reunionDemo,
      ordreDuJour: reunionDemo.ordreDuJour,
      baseUrl: 'https://njangi.kopsdev.com',
    });

    expect(ics).toContain('BEGIN:VCALENDAR');
    expect(ics).toContain('BEGIN:VEVENT');
    expect(ics).toContain('DTSTART:20261220T173000');
    expect(ics).toContain('DTEND:20261220T193000');
    expect(ics).toContain('SUMMARY:Cercle Élite Douala — Séance #4 — Décembre');
    expect(ics).toContain('TRIGGER:-P1D');
    expect(ics).toContain('TRIGGER:-PT1H');
    expect(ics).toContain('END:VCALENDAR');
  });
});
