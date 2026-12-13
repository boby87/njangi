import {
  Injectable,
  PLATFORM_ID,
  DestroyRef,
  signal,
  computed,
  effect,
  inject,
  untracked,
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, catchError, finalize, forkJoin, map, of, switchMap, tap } from 'rxjs';
import { AuthService } from './auth.service';
import { ApiService } from './api.service';
import { environment } from '../../../environments/environment';
import {
  Groupe,
  MandatBureau,
  SessionTontine,
  TypeSiege,
  FrequenceReunion,
  StatutGroupe,
} from '@shared/models/groupe.model';
import { Membre, RoleMembre } from '@shared/models/membre.model';
import {
  Cotisation,
  StatutCotisation,
  StatutPot,
  TourPot,
  TypeCotisation,
} from '@shared/models/cotisation.model';
import {
  Paiement,
  EnregistrerPaiementRequest,
  ModePaiement,
  StatutPaiement,
} from '@shared/models/paiement.model';
import { PresenceMembre, Reunion, StatutPresence, StatutReunion } from '@shared/models/reunion.model';
import {
  Penalite,
  StatutPenalite,
  TarificationPenalite,
  TypeInfraction,
} from '@shared/models/penalite.model';

interface BackendGroupeDto {
  id: string;
  nom: string;
  description?: string;
  createurMembreId?: string;
  typeSiege?: TypeSiege;
  adresseSiege?: string;
  montantCotisationPrincipale?: number;
  frequenceReunion?: FrequenceReunion;
  nombreMembresMax?: number;
  codeInvitation?: string;
  slug?: string;
  statut?: StatutGroupe;
  premierBureauElu?: boolean;
  approbationManuelle?: boolean;
  logoUrl?: string;
  reglementInterieur?: string;
  statutsTexte?: string;
  statutsPdfUrl?: string;
  reglementPdfUrl?: string;
  createdAt?: string;
}

interface BackendGroupeMembreDto {
  id: string;
  groupeId: string;
  membreId: string;
  role: RoleMembre;
  statut?: string;
  dateAdhesion?: string;
}

interface BackendSessionDto {
  id: string;
  groupeId: string;
  libelle: string;
  dateDebut?: string;
  dateFin?: string;
  montantCagnotteParSeance?: number;
  nombreToursTotal?: number;
  statut?: string;
}

interface BackendMandatDto {
  id: string;
  groupeId: string;
  presidentMembreId: string;
  tresorierMembreId: string;
  secretaireMembreId: string;
  dateDebut?: string;
  dateFin?: string;
  actif?: boolean;
  statut?: string;
}

export interface GroupeApercuInvitation {
  id: string;
  nom: string;
  description: string;
  typeSiege: TypeSiege;
  adresseSiege?: string;
  frequenceReunion: FrequenceReunion;
  montantCotisationPrincipale?: number;
  nombreMembresMax: number;
  codeInvitation: string;
  approbationManuelle?: boolean;
  logoUrl?: string;
}

export interface DemandeAdhesionItem {
  id: string;
  groupeId: string;
  membreId: string;
  nomComplet: string;
  role: RoleMembre;
  statut: string;
  dateAdhesion: string;
}

export interface MembreGroupeItem extends Membre {
  role: RoleMembre;
  dateAdhesion?: string;
}

interface BackendMembreDto {
  id: string;
  nom: string;
  prenom: string;
  telephone: string;
  email: string;
  photoUrl?: string;
  ville?: string;
  createdAt?: string;
}

interface BackendReunionDto {
  id: string;
  groupeId: string;
  sessionTontineId?: string;
  titre: string;
  dateReunion?: string;
  typeSiege?: TypeSiege;
  hoteId?: string;
  lieuReunion?: string;
  ordreJour?: string;
  compteRendu?: string;
  statut?: StatutReunion;
}

interface BackendPresenceDto {
  id: string;
  reunionId: string;
  membreId: string;
  statut: StatutPresence;
  heureArrivee?: string;
  justification?: string;
  procuration?: boolean;
  mandataireId?: string;
}

export interface PlanifierReunionPayload {
  titre: string;
  dateReunion: string; // YYYY-MM-DD
  heureDebut: string; // HH:mm
  lieuAdresse: string;
  typeSiege?: TypeSiege;
  hoteMembreId?: string;
  ordreDuJour: string[];
}

interface BackendCotisationDto {
  id: string;
  groupeId: string;
  membreId: string;
  sessionId?: string;
  reunionId?: string;
  typeCotisation?: TypeCotisation;
  montantDu?: number;
  montantPaye?: number;
  statut?: StatutCotisation;
  dateLimitePaiement?: string;
  datePaiement?: string;
}

interface BackendPaiementDto {
  id: string;
  cotisationId?: string;
  membreId: string;
  groupeId: string;
  sessionId?: string;
  montant?: number;
  modePaiement?: ModePaiement;
  typeCotisation?: TypeCotisation;
  cleIdempotence?: string;
  reference?: string;
  pieceJointeUrl?: string;
  statut?: StatutPaiement;
  validePar?: string;
  dateValidation?: string;
  commentaire?: string;
  datePaiement?: string;
  createdAt?: string;
}

interface BackendPenaliteDto {
  id: string;
  membreId: string;
  groupeId: string;
  sessionId?: string;
  reunionId?: string;
  typeInfraction?: TypeInfraction;
  montant?: number;
  statut?: StatutPenalite;
  motif?: string;
  datePaiement?: string;
  creeLe?: string;
}

interface BackendTarificationDto {
  id: string;
  groupeId: string;
  typeInfraction: TypeInfraction;
  libelle?: string;
  montant?: number;
  actif?: boolean;
}

export interface CollecteEvenementielle {
  id: string;
  groupeId: string;
  libelle: string;
  description?: string;
  evenementMotif?: string;
  dateEvenement?: string;
  montantMinimumXaf?: number;
  estMontantLibre: boolean;
}

interface BackendTypeCotisationDto {
  id: string;
  groupeId: string;
  libelle: string;
  description?: string;
  categorie?: string;
  montant?: number;
  estRotatif?: boolean;
  estObligatoire?: boolean;
  estMontantLibre?: boolean;
  evenementMotif?: string;
  dateEvenement?: string;
  montantMinimum?: number;
  statut?: string;
}

interface BackendPotSessionDto {
  id: string;
  groupeId: string;
  sessionTontineId?: string;
  reunionId?: string;
  membreBeneficiaireId?: string;
  ordrePassage?: number;
  montantTotal?: number;
  montantNet?: number;
  fraisGestion?: number;
  statut?: string;
  modeVersement?: string;
  referencePaiement?: string;
  accuseReceptionConfirme?: boolean;
  dateAccuseReception?: string;
  commentaireReception?: string;
  modeOrdre?: string;
  dateAttribution?: string;
  dateVersement?: string;
}

const DEFAULT_AVATAR =
  'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?fit=crop&w=256&h=256&q=80';

export interface PresenceReunionMembre {
  reunionId: string;
  numeroOrdre: number;
  titre: string;
  dateReunion: string;
  heureDebut: string;
  lieuAdresse: string;
  statutReunion: StatutReunion;
  statutPresence: StatutPresence;
  heureArrivee?: string;
  motifAbsence?: string;
}

export interface BilanPersonnelMembre {
  totalCotiseXaf: number;
  totalAttenduCotisationsXaf: number;
  resteCotisationsXaf: number;
  totalPotCotiseXaf: number;
  totalSecoursCotiseXaf: number;
  totalReserveCotiseXaf: number;
  totalEvenementielCotiseXaf: number;
  nbCotisationsPayees: number;
  nbCotisationsEnAttente: number;
  nbCotisationsEnRetard: number;
  totalPenalitesDuesXaf: number;
  totalPenalitesPayeesXaf: number;
  nbPenalitesDues: number;
  resteTotalAPayerXaf: number;
  estAJour: boolean;
  potRecuXaf: number;
  potAttenduXaf: number;
  soldeNetXaf: number;
  nbReunionsEmargees: number;
  nbPresences: number;
  nbRetards: number;
  nbAbsences: number;
  nbExcuses: number;
  tauxAssiduitePct: number;
}

const EMPTY_GROUPE: Groupe = {
  id: '',
  nom: 'Aucune tontine',
  description: '',
  createurMembreId: '',
  typeSiege: 'ROTATIF',
  frequenceReunion: 'MENSUELLE',
  devise: 'XAF',
  nombreMembresMax: 0,
  nombreMembresActuels: 0,
  statut: 'ACTIF',
  premierBureauElu: false,
  soldeCaisseCashXaf: 0,
  soldeCaisseMobileMoneyXaf: 0,
  dateCreation: '',
};

@Injectable({
  providedIn: 'root',
})
export class TontineStateService {
  private readonly authService = inject(AuthService);
  private readonly apiService = inject(ApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly platformId = inject(PLATFORM_ID);

  // Jeu de données initial réaliste (Cameroun Njangi — repli SSR & hors-ligne)
  private readonly initialMembres: Membre[] = [
    {
      id: 'usr-1',
      nom: 'Mbarga',
      prenom: 'Jean-Paul',
      telephone: '+237699123456',
      email: 'jp.mbarga@njangi.cm',
      avatarUrl: DEFAULT_AVATAR,
      ville: 'Douala',
      pays: 'Cameroun',
      dateInscription: '2025-01-15',
      estVerifieKyc: true,
    },
    {
      id: 'usr-2',
      nom: 'Ngo Bikoï',
      prenom: 'Chantal',
      telephone: '+237677889900',
      email: 'chantal.ngo@njangi.cm',
      avatarUrl:
        'https://images.unsplash.com/photo-1573496359142-b8d87734a5a2?fit=crop&w=256&h=256&q=80',
      ville: 'Douala',
      pays: 'Cameroun',
      dateInscription: '2025-01-20',
      estVerifieKyc: true,
    },
    {
      id: 'usr-3',
      nom: 'Kamga',
      prenom: 'Pierre',
      telephone: '+237655443322',
      email: 'pierre.kamga@njangi.cm',
      avatarUrl:
        'https://images.unsplash.com/photo-1500648767791-00dcc994a43e?fit=crop&w=256&h=256&q=80',
      ville: 'Douala',
      pays: 'Cameroun',
      dateInscription: '2025-01-22',
      estVerifieKyc: true,
    },
    {
      id: 'usr-4',
      nom: "Eto'o Fils",
      prenom: 'Samuel',
      telephone: '+237699001122',
      email: 'samuel.etoo@njangi.cm',
      avatarUrl:
        'https://images.unsplash.com/photo-1472099645785-5658abf4ff4e?fit=crop&w=256&h=256&q=80',
      ville: 'Yaoundé',
      pays: 'Cameroun',
      dateInscription: '2025-01-10',
      estVerifieKyc: true,
    },
    {
      id: 'usr-5',
      nom: 'Fokou',
      prenom: 'Rodrigue',
      telephone: '+237670112233',
      email: 'rodrigue.fokou@njangi.cm',
      avatarUrl:
        'https://images.unsplash.com/photo-1519085360753-af0119f7cbe7?fit=crop&w=256&h=256&q=80',
      ville: 'Douala',
      pays: 'Cameroun',
      dateInscription: '2025-02-05',
      estVerifieKyc: true,
    },
    {
      id: 'usr-6',
      nom: 'Fotso',
      prenom: 'Christelle',
      telephone: '+237691223344',
      email: 'christelle.fotso@njangi.cm',
      avatarUrl:
        'https://images.unsplash.com/photo-1534528741775-53994a69daeb?fit=crop&w=256&h=256&q=80',
      ville: 'Bafoussam',
      pays: 'Cameroun',
      dateInscription: '2025-02-10',
      estVerifieKyc: true,
    },
  ];

  private readonly initialMandat1: MandatBureau = {
    id: 'man-1',
    groupeId: 'grp-1',
    presidentMembreId: 'usr-1',
    presidentNom: 'Jean-Paul Mbarga',
    tresorierMembreId: 'usr-2',
    tresorierNom: 'Chantal Ngo Bikoï',
    secretaireMembreId: 'usr-3',
    secretaireNom: 'Pierre Kamga',
    dateDebut: '2025-02-01',
    dateFinPrevue: '2027-01-31',
    estActif: true,
  };

  private readonly initialSession1: SessionTontine = {
    id: 'ses-1',
    groupeId: 'grp-1',
    numeroSession: 2,
    libelle: 'Session Annuelle 2026-2027',
    dateDebut: '2026-02-01',
    dateFinPrevue: '2027-01-31',
    montantPotParTourXaf: 100000,
    montantSecoursXaf: 5000,
    montantReserveXaf: 2000,
    estActive: true,
    totalCollecteXaf: 1284000,
    totalDistribueXaf: 600000,
  };

  private readonly initialGroupes: Groupe[] = [
    {
      id: 'grp-1',
      nom: 'Solidarité Douala Akwa',
      description:
        "Tontine d'entraide et épargne rotative pour entrepreneurs et cadres du Littoral",
      createurMembreId: 'usr-4',
      typeSiege: 'ROTATIF',
      ordreRotationSiege: ['usr-1', 'usr-2', 'usr-3', 'usr-5'],
      frequenceReunion: 'MENSUELLE',
      devise: 'XAF',
      nombreMembresMax: 15,
      nombreMembresActuels: 6,
      statut: 'ACTIF',
      premierBureauElu: true,
      mandatActif: this.initialMandat1,
      sessionActive: this.initialSession1,
      soldeCaisseCashXaf: 450000,
      soldeCaisseMobileMoneyXaf: 834000,
      dateCreation: '2025-01-15',
    },
    {
      id: 'grp-2',
      nom: 'Njangi Diaspora Yaoundé',
      description: "Réseau d'investissement et caisse d'entraide communautaire",
      createurMembreId: 'usr-1',
      typeSiege: 'FIXE',
      adresseSiegeFixe: 'Maison de la Culture Bamiléké, Bastos, Yaoundé',
      frequenceReunion: 'BIMENSUELLE',
      devise: 'XAF',
      nombreMembresMax: 20,
      nombreMembresActuels: 12,
      statut: 'ACTIF',
      premierBureauElu: true,
      soldeCaisseCashXaf: 320000,
      soldeCaisseMobileMoneyXaf: 1250000,
      dateCreation: '2025-03-01',
    },
    {
      id: 'grp-3',
      nom: 'Tontine Jeunes Entrepreneurs',
      description:
        "Groupe en cours d'initialisation, en attente de l'élection du premier bureau",
      createurMembreId: 'usr-1',
      typeSiege: 'FIXE',
      adresseSiegeFixe: 'Immeuble Kouam, Rue Castelnau, Akwa',
      frequenceReunion: 'MENSUELLE',
      devise: 'XAF',
      nombreMembresMax: 10,
      nombreMembresActuels: 3,
      statut: 'EN_CREATION',
      premierBureauElu: false,
      soldeCaisseCashXaf: 0,
      soldeCaisseMobileMoneyXaf: 0,
      dateCreation: '2026-01-05',
    },
  ];

  // Cotisations initiales (multi-caisses simultanées)
  private readonly initialCotisations: Cotisation[] = [
    {
      id: 'cot-1',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      reunionId: 'reu-1',
      membreId: 'usr-1',
      membreNom: 'Jean-Paul Mbarga',
      typeCotisation: 'ROTATIVE_POT',
      montantAttenduXaf: 100000,
      montantPayeXaf: 100000,
      dateEcheance: '2026-09-15',
      datePaiement: '2026-09-10',
      statut: 'PAYE',
    },
    {
      id: 'cot-2',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      reunionId: 'reu-1',
      membreId: 'usr-1',
      membreNom: 'Jean-Paul Mbarga',
      typeCotisation: 'SECOURS_DECES',
      montantAttenduXaf: 5000,
      montantPayeXaf: 5000,
      dateEcheance: '2026-09-15',
      datePaiement: '2026-09-10',
      statut: 'PAYE',
    },
    {
      id: 'cot-3',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      reunionId: 'reu-1',
      membreId: 'usr-2',
      membreNom: 'Chantal Ngo Bikoï',
      typeCotisation: 'ROTATIVE_POT',
      montantAttenduXaf: 100000,
      montantPayeXaf: 100000,
      dateEcheance: '2026-09-15',
      datePaiement: '2026-09-11',
      statut: 'PAYE',
    },
    {
      id: 'cot-4',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      reunionId: 'reu-1',
      membreId: 'usr-3',
      membreNom: 'Pierre Kamga',
      typeCotisation: 'ROTATIVE_POT',
      montantAttenduXaf: 100000,
      montantPayeXaf: 0,
      dateEcheance: '2026-09-15',
      statut: 'EN_ATTENTE',
    },
    {
      id: 'cot-5',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      reunionId: 'reu-1',
      membreId: 'usr-5',
      membreNom: 'Rodrigue Fokou',
      typeCotisation: 'ROTATIVE_POT',
      montantAttenduXaf: 100000,
      montantPayeXaf: 0,
      dateEcheance: '2026-09-10',
      statut: 'EN_RETARD',
      penaliteAppliqueeXaf: 2000,
    },
    {
      id: 'cot-6',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      reunionId: 'reu-1',
      membreId: 'usr-6',
      membreNom: 'Christelle Fotso',
      typeCotisation: 'ROTATIVE_POT',
      montantAttenduXaf: 100000,
      montantPayeXaf: 0,
      dateEcheance: '2026-09-05',
      statut: 'PENALISE',
      penaliteAppliqueeXaf: 5000,
    },
  ];

  // Ordre de passage de la cagnotte (le Pot)
  private readonly initialToursPot: TourPot[] = [
    {
      id: 'pot-1',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      numeroTour: 1,
      beneficiaireMembreId: 'usr-2',
      beneficiaireNom: 'Chantal Ngo Bikoï',
      montantTheoriqueXaf: 600000,
      montantReelVerseXaf: 600000,
      dateAttribution: '2026-08-15',
      dateVersementEffective: '2026-08-16',
      statut: 'VERSE',
      modeVersement: 'MTN Mobile Money',
      observations: 'Versement complet validé en séance sans retenue.',
    },
    {
      id: 'pot-2',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      numeroTour: 2,
      beneficiaireMembreId: 'usr-1',
      beneficiaireNom: 'Jean-Paul Mbarga',
      montantTheoriqueXaf: 600000,
      montantReelVerseXaf: 500000,
      dateAttribution: '2026-09-15',
      statut: 'PRET_POUR_VERSEMENT',
      observations: 'Tour actuel ! En attente de finalisation des paiements de 2 membres.',
    },
    {
      id: 'pot-3',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      numeroTour: 3,
      beneficiaireMembreId: 'usr-3',
      beneficiaireNom: 'Pierre Kamga',
      montantTheoriqueXaf: 600000,
      montantReelVerseXaf: 0,
      dateAttribution: '2026-10-15',
      statut: 'A_VENIR',
    },
    {
      id: 'pot-4',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      numeroTour: 4,
      beneficiaireMembreId: 'usr-5',
      beneficiaireNom: 'Rodrigue Fokou',
      montantTheoriqueXaf: 600000,
      montantReelVerseXaf: 0,
      dateAttribution: '2026-11-15',
      statut: 'A_VENIR',
    },
  ];

  // Réunions
  private readonly initialReunions: Reunion[] = [
    {
      id: 'reu-1',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      numeroOrdre: 8,
      titre: 'Séance Ordinaire de Septembre 2026',
      dateReunion: '2026-09-15',
      heureDebut: '17:30',
      heureFin: '20:00',
      typeSiege: 'ROTATIF',
      hoteMembreId: 'usr-2',
      hoteNom: 'Mme Chantal Ngo Bikoï',
      lieuAdresse: 'Résidence Ngo, Rue des Palmiers, Bonapriso, Douala',
      ordreDuJour: [
        '1. Ouverture de séance & prière',
        '2. Appel & vérification du quorum',
        '3. Lecture & approbation du PV précédent',
        '4. Collecte des cotisations (Pot, Secours, Réserve)',
        '5. Décaissement du pot à M. Jean-Paul Mbarga',
        '6. Examen des demandes de prêt de secours',
        '7. Divers & fixation de la prochaine réunion',
      ],
      presences: [
        {
          membreId: 'usr-1',
          membreNom: 'Jean-Paul Mbarga',
          statut: 'PRESENT',
          heureArrivee: '17:25',
        },
        {
          membreId: 'usr-2',
          membreNom: 'Chantal Ngo Bikoï',
          statut: 'PRESENT',
          heureArrivee: '17:15',
        },
        {
          membreId: 'usr-3',
          membreNom: 'Pierre Kamga',
          statut: 'RETARD',
          heureArrivee: '18:10',
          sanctionAppliquee: true,
        },
        {
          membreId: 'usr-4',
          membreNom: "Samuel Eto'o Fils",
          statut: 'ABSENT_JUSTIFIE',
          motifAbsence: 'Voyage officiel CAF',
        },
        {
          membreId: 'usr-5',
          membreNom: 'Rodrigue Fokou',
          statut: 'PRESENT',
          heureArrivee: '17:30',
        },
        {
          membreId: 'usr-6',
          membreNom: 'Christelle Fotso',
          statut: 'ABSENT_NON_JUSTIFIE',
          sanctionAppliquee: true,
        },
      ],
      totalCollecteSeanceXaf: 214000,
      totalAmendesSeanceXaf: 6000,
      compteRenduRedige:
        "Séance ouverte à 17h35 par le Président Mbarga. Quorum atteint avec 4 membres présents physiquement. Mme Ngo a reçu ses félicitations pour l'accueil au siège rotatif. Les cotisations ont été enregistrées avec rigueur par la Trésorière.",
      statut: 'EN_COURS',
    },
    {
      id: 'reu-2',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      numeroOrdre: 7,
      titre: "Séance Ordinaire d'Août 2026",
      dateReunion: '2026-08-15',
      heureDebut: '17:00',
      heureFin: '19:45',
      typeSiege: 'ROTATIF',
      hoteMembreId: 'usr-1',
      hoteNom: 'M. Jean-Paul Mbarga',
      lieuAdresse: 'Domicile Mbarga, Bali, Douala',
      ordreDuJour: [
        '1. Ouverture de séance',
        '2. Présences',
        '3. Décaissement du pot à Mme Ngo Bikoï (600 000 XAF)',
        '4. Clôture',
      ],
      presences: [
        { membreId: 'usr-1', membreNom: 'Jean-Paul Mbarga', statut: 'PRESENT' },
        { membreId: 'usr-2', membreNom: 'Chantal Ngo Bikoï', statut: 'PRESENT' },
        { membreId: 'usr-3', membreNom: 'Pierre Kamga', statut: 'PRESENT' },
        { membreId: 'usr-5', membreNom: 'Rodrigue Fokou', statut: 'PRESENT' },
      ],
      totalCollecteSeanceXaf: 614000,
      totalAmendesSeanceXaf: 1000,
      compteRenduRedige:
        "La séance s'est tenue dans une ambiance fraternelle. Versement intégral du pot de 600 000 XAF à Mme Ngo Bikoï par Mobile Money, avec quittance signée par la Trésorière.",
      statut: 'CLOTUREE',
    },
  ];

  // Paiements enregistrés (avec preuves reçus signés)
  private readonly initialPaiements: Paiement[] = [
    {
      id: 'pay-1',
      cotisationId: 'cot-1',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      membreId: 'usr-1',
      membreNom: 'Jean-Paul Mbarga',
      montantXaf: 100000,
      modePaiement: 'CASH',
      typeCotisation: 'ROTATIVE_POT',
      statut: 'VALIDE',
      cleIdempotence: 'idemp-pay-001',
      preuveUrl:
        'https://images.unsplash.com/photo-1554224155-8d04cb21cd6c?fit=crop&w=600&h=400&q=80',
      commentaire: 'Remise en espèces à la Trésorière Ngo Bikoï',
      valideParTresorierId: 'usr-2',
      datePaiement: '2026-09-10 14:20',
      dateValidation: '2026-09-10 14:25',
    },
    {
      id: 'pay-2',
      cotisationId: 'cot-2',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      membreId: 'usr-1',
      membreNom: 'Jean-Paul Mbarga',
      montantXaf: 5000,
      modePaiement: 'MTN_MOMO',
      typeCotisation: 'SECOURS_DECES',
      statut: 'VALIDE',
      cleIdempotence: 'idemp-pay-002',
      referenceTransaction: 'MTN-CI-20260910-88902',
      datePaiement: '2026-09-10 14:30',
      dateValidation: '2026-09-10 14:31',
    },
    {
      id: 'pay-3',
      cotisationId: 'cot-3',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      membreId: 'usr-2',
      membreNom: 'Chantal Ngo Bikoï',
      montantXaf: 100000,
      modePaiement: 'ORANGE_MONEY',
      typeCotisation: 'ROTATIVE_POT',
      statut: 'VALIDE',
      cleIdempotence: 'idemp-pay-003',
      referenceTransaction: 'OM-CM-99482103',
      datePaiement: '2026-09-11 09:15',
      dateValidation: '2026-09-11 09:16',
    },
  ];

  // Pénalités
  private readonly initialPenalites: Penalite[] = [
    {
      id: 'pen-1',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      reunionId: 'reu-1',
      membreId: 'usr-3',
      membreNom: 'Pierre Kamga',
      typeInfraction: 'RETARD_REUNION',
      motif: 'Arrivée à 18h10 après début officiel à 17h30',
      montantXaf: 1000,
      statut: 'PAYEE',
      dateApplication: '2026-09-15 18:12',
      dateReglement: '2026-09-15 18:15',
      appliqueParNom: 'Jean-Paul Mbarga (Président)',
    },
    {
      id: 'pen-2',
      groupeId: 'grp-1',
      sessionId: 'ses-1',
      reunionId: 'reu-1',
      membreId: 'usr-6',
      membreNom: 'Christelle Fotso',
      typeInfraction: 'ABSENCE_NON_JUSTIFIEE',
      motif: 'Absence sans justification ni excuse adressée au Secrétaire',
      montantXaf: 5000,
      statut: 'EN_ATTENTE',
      dateApplication: '2026-09-15 18:00',
      appliqueParNom: 'Jean-Paul Mbarga (Président)',
    },
  ];

  private readonly initialTarifications: TarificationPenalite[] = [
    {
      id: 'tar-1',
      groupeId: 'grp-1',
      typeInfraction: 'RETARD_REUNION',
      libelle: 'Retard à la réunion (> 15 min)',
      montantForfaitaireXaf: 1000,
      estPourcentage: false,
    },
    {
      id: 'tar-2',
      groupeId: 'grp-1',
      typeInfraction: 'BAVARDAGE_SONNERIE',
      libelle: 'Sonnerie de téléphone ou bavardage en séance',
      montantForfaitaireXaf: 500,
      estPourcentage: false,
    },
    {
      id: 'tar-3',
      groupeId: 'grp-1',
      typeInfraction: 'ABSENCE_NON_JUSTIFIEE',
      libelle: "Absence sans mot d'excuse",
      montantForfaitaireXaf: 5000,
      estPourcentage: false,
    },
    {
      id: 'tar-4',
      groupeId: 'grp-1',
      typeInfraction: 'RETARD_PAIEMENT',
      libelle: 'Retard de cotisation après échéance',
      montantForfaitaireXaf: 2000,
      estPourcentage: false,
    },
    {
      id: 'tar-5',
      groupeId: 'grp-1',
      typeInfraction: 'NON_RESPECT_REGLE',
      libelle: 'Non-respect du code de conduite',
      montantForfaitaireXaf: 2500,
      estPourcentage: false,
    },
  ];

  // SIGNALS DE SYNCHRONISATION API
  readonly isLoading = signal<boolean>(false);
  readonly syncError = signal<string | null>(null);
  readonly lastSyncedAt = signal<string | null>(null);

  // SIGNALS PRINCIPAUX (État réactif pur)
  readonly membres = signal<Membre[]>(this.initialMembres);
  readonly membresGroupeActif = signal<MembreGroupeItem[]>([]);
  readonly groupes = signal<Groupe[]>(this.initialGroupes);
  readonly cotisations = signal<Cotisation[]>(this.initialCotisations);
  readonly toursPot = signal<TourPot[]>(this.initialToursPot);
  readonly reunions = signal<Reunion[]>(this.initialReunions);
  readonly paiements = signal<Paiement[]>(this.initialPaiements);
  readonly penalites = signal<Penalite[]>(this.initialPenalites);
  readonly tarifications = signal<TarificationPenalite[]>(this.initialTarifications);

  // Indique si l'utilisateur appartient à au moins une tontine
  readonly hasGroupes = computed<boolean>(() => this.groupes().length > 0);

  // Groupe actif sélectionné (sentinelle sûre si l'utilisateur n'a encore aucune tontine)
  readonly groupeActif = computed<Groupe>(() => {
    const gid = this.authService.groupeActifId();
    return this.groupes().find((g) => g.id === gid) || this.groupes()[0] || EMPTY_GROUPE;
  });

  // Rôle actif de l'utilisateur connecté dans le groupe actif
  readonly roleActif = computed<RoleMembre>(() => {
    const grp = this.groupeActif();
    const adhesions = this.authService.adhesions();
    const adh = adhesions.find((a) => a.groupeId === grp.id);
    return adh?.role || 'MEMBRE';
  });

  // Session active du groupe courant
  readonly sessionActive = computed<SessionTontine | undefined>(() => {
    return this.groupeActif().sessionActive;
  });

  // Mandat actif du groupe courant
  readonly mandatActif = computed<MandatBureau | undefined>(() => {
    return this.groupeActif().mandatActif;
  });

  // Statistiques calculées dynamiquement pour le groupe actif
  readonly statsGroupeActif = computed(() => {
    const grp = this.groupeActif();
    const cots = this.cotisations().filter((c) => c.groupeId === grp.id);
    const pens = this.penalites().filter((p) => p.groupeId === grp.id);

    const totalCollecte = cots.reduce((acc, c) => acc + c.montantPayeXaf, 0);
    const totalAttendu = cots.reduce((acc, c) => acc + c.montantAttenduXaf, 0);
    const tauxCollecte = totalAttendu > 0 ? Math.round((totalCollecte / totalAttendu) * 100) : 0;

    const totalPenalitesPayees = pens
      .filter((p) => p.statut === 'PAYEE')
      .reduce((acc, p) => acc + p.montantXaf, 0);
    const totalPenalitesImpayees = pens
      .filter((p) => p.statut === 'EN_ATTENTE')
      .reduce((acc, p) => acc + p.montantXaf, 0);

    const membresEnRetard = cots.filter(
      (c) => c.statut === 'EN_RETARD' || c.statut === 'PENALISE'
    );

    return {
      totalCollecte,
      totalAttendu,
      tauxCollecte,
      totalPenalitesPayees,
      totalPenalitesImpayees,
      soldeCash: grp.soldeCaisseCashXaf,
      soldeMobileMoney: grp.soldeCaisseMobileMoneyXaf,
      soldeTotal: grp.soldeCaisseCashXaf + grp.soldeCaisseMobileMoneyXaf,
      membresEnRetardCount: membresEnRetard.length,
      membresEnRetard,
    };
  });

  // Cotisations de l'utilisateur connecté dans le groupe actif
  readonly mesCotisations = computed<Cotisation[]>(() => {
    const uid = this.authService.utilisateur().id;
    const gid = this.groupeActif().id;
    return this.cotisations().filter((c) => c.membreId === uid && c.groupeId === gid);
  });

  // Toutes les réunions du groupe actif (en cours d'abord, puis planifiées, puis archivées récentes)
  readonly reunionsDuGroupe = computed<Reunion[]>(() => {
    const gid = this.groupeActif().id;
    const priorite = (statut: StatutReunion): number => {
      if (statut === 'EN_COURS') return 0;
      if (statut === 'PLANIFIEE') return 1;
      if (statut === 'TERMINEE' || statut === 'CLOTUREE') return 2;
      return 3;
    };
    return this.reunions()
      .filter((r) => r.groupeId === gid)
      .sort((a, b) => {
        const diffPrio = priorite(a.statut) - priorite(b.statut);
        if (diffPrio !== 0) {
          return diffPrio;
        }
        return (b.dateReunion || '').localeCompare(a.dateReunion || '');
      });
  });

  // Prochaine réunion du groupe actif (EN_COURS prioritaire sur PLANIFIEE)
  readonly prochaineReunion = computed<Reunion | undefined>(() => {
    const gid = this.groupeActif().id;
    const duGroupe = this.reunions().filter((r) => r.groupeId === gid);
    return (
      duGroupe.find((r) => r.statut === 'EN_COURS') ||
      duGroupe.find((r) => r.statut === 'PLANIFIEE')
    );
  });

  // Tour de pot en cours pour le groupe actif
  readonly potEnCours = computed<TourPot | undefined>(() => {
    const gid = this.groupeActif().id;
    return (
      this.toursPot().find((t) => t.groupeId === gid && t.statut === 'PRET_POUR_VERSEMENT') ||
      this.toursPot().find((t) => t.groupeId === gid && t.statut === 'A_VENIR')
    );
  });

  // Tour de pot de l'utilisateur connecté
  readonly monTourPot = computed<TourPot | undefined>(() => {
    const uid = this.authService.utilisateur().id;
    const gid = this.groupeActif().id;
    return this.toursPot().find((t) => t.beneficiaireMembreId === uid && t.groupeId === gid);
  });

  // Tous les tours de pot attribués à l'utilisateur connecté dans le groupe actif
  readonly mesToursPot = computed<TourPot[]>(() => {
    const uid = this.authService.utilisateur().id;
    const gid = this.groupeActif().id;
    return this.toursPot()
      .filter((t) => t.beneficiaireMembreId === uid && t.groupeId === gid)
      .sort((a, b) => a.numeroTour - b.numeroTour);
  });

  // Paiements personnels de l'utilisateur connecté dans le groupe actif
  readonly mesPaiements = computed<Paiement[]>(() => {
    const uid = this.authService.utilisateur().id;
    const gid = this.groupeActif().id;
    return this.paiements()
      .filter((p) => p.membreId === uid && p.groupeId === gid)
      .sort((a, b) => (b.datePaiement || '').localeCompare(a.datePaiement || ''));
  });

  // Pénalités personnelles de l'utilisateur connecté dans le groupe actif
  readonly mesPenalites = computed<Penalite[]>(() => {
    const uid = this.authService.utilisateur().id;
    const gid = this.groupeActif().id;
    return this.penalites()
      .filter((p) => p.membreId === uid && p.groupeId === gid)
      .sort((a, b) => (b.dateApplication || '').localeCompare(a.dateApplication || ''));
  });

  // Historique personnel d'assiduité aux réunions du groupe actif
  readonly mesPresences = computed<PresenceReunionMembre[]>(() => {
    const uid = this.authService.utilisateur().id;
    const gid = this.groupeActif().id;
    const items: PresenceReunionMembre[] = [];
    for (const reunion of this.reunions()) {
      if (reunion.groupeId !== gid) {
        continue;
      }
      const presence = reunion.presences.find((p) => p.membreId === uid);
      if (presence) {
        items.push({
          reunionId: reunion.id,
          numeroOrdre: reunion.numeroOrdre,
          titre: reunion.titre,
          dateReunion: reunion.dateReunion,
          heureDebut: reunion.heureDebut,
          lieuAdresse: reunion.lieuAdresse,
          statutReunion: reunion.statut,
          statutPresence: presence.statut,
          heureArrivee: presence.heureArrivee,
          motifAbsence: presence.motifAbsence,
        });
      }
    }
    return items.sort((a, b) => (b.dateReunion || '').localeCompare(a.dateReunion || ''));
  });

  // Bilan financier et disciplinaire 100 % personnel du membre connecté dans le groupe actif
  readonly monBilanPersonnel = computed<BilanPersonnelMembre>(() => {
    const cots = this.mesCotisations();
    const pens = this.mesPenalites();
    const tours = this.mesToursPot();
    const presences = this.mesPresences();

    let totalCotiseXaf = 0;
    let totalAttenduCotisationsXaf = 0;
    let resteCotisationsXaf = 0;
    let totalPotCotiseXaf = 0;
    let totalSecoursCotiseXaf = 0;
    let totalReserveCotiseXaf = 0;
    let totalEvenementielCotiseXaf = 0;
    let nbCotisationsPayees = 0;
    let nbCotisationsEnAttente = 0;
    let nbCotisationsEnRetard = 0;

    for (const c of cots) {
      totalCotiseXaf += c.montantPayeXaf;
      totalAttenduCotisationsXaf += c.montantAttenduXaf;
      if (c.statut === 'PAYE') {
        nbCotisationsPayees++;
      } else {
        resteCotisationsXaf += Math.max(0, c.montantAttenduXaf - c.montantPayeXaf);
        if (c.statut === 'EN_RETARD' || c.statut === 'PENALISE') {
          nbCotisationsEnRetard++;
        } else {
          nbCotisationsEnAttente++;
        }
      }
      switch (c.typeCotisation) {
        case 'ROTATIVE_POT':
          totalPotCotiseXaf += c.montantPayeXaf;
          break;
        case 'SECOURS_DECES':
          totalSecoursCotiseXaf += c.montantPayeXaf;
          break;
        case 'CAISSE_RESERVE':
          totalReserveCotiseXaf += c.montantPayeXaf;
          break;
        case 'EVENEMENTIELLE':
          totalEvenementielCotiseXaf += c.montantPayeXaf;
          break;
      }
    }

    const penalitesDues = pens.filter((p) => p.statut === 'EN_ATTENTE');
    const totalPenalitesDuesXaf = penalitesDues.reduce((acc, p) => acc + p.montantXaf, 0);
    const totalPenalitesPayeesXaf = pens
      .filter((p) => p.statut === 'PAYEE')
      .reduce((acc, p) => acc + p.montantXaf, 0);
    const nbPenalitesDues = penalitesDues.length;

    const resteTotalAPayerXaf = resteCotisationsXaf + totalPenalitesDuesXaf;
    const estAJour =
      resteTotalAPayerXaf === 0 && nbCotisationsEnRetard === 0 && nbPenalitesDues === 0;

    const potRecuXaf = tours
      .filter((t) => t.statut === 'VERSE')
      .reduce((acc, t) => acc + (t.montantReelVerseXaf || t.montantTheoriqueXaf), 0);
    const potAttenduXaf = tours
      .filter((t) => t.statut !== 'VERSE')
      .reduce((acc, t) => acc + t.montantTheoriqueXaf, 0);
    const soldeNetXaf = potRecuXaf - totalCotiseXaf - totalPenalitesPayeesXaf;

    let nbPresences = 0;
    let nbRetards = 0;
    let nbAbsences = 0;
    let nbExcuses = 0;
    for (const pr of presences) {
      if (pr.statutPresence === 'PRESENT') {
        nbPresences++;
      } else if (pr.statutPresence === 'RETARD') {
        nbRetards++;
      } else if (pr.statutPresence === 'EXCUSE' || pr.statutPresence === 'ABSENT_JUSTIFIE') {
        nbExcuses++;
      } else {
        nbAbsences++;
      }
    }
    const nbReunionsEmargees = presences.length;
    const tauxAssiduitePct =
      nbReunionsEmargees > 0
        ? Math.round(((nbPresences + nbRetards) / nbReunionsEmargees) * 100)
        : 100;

    return {
      totalCotiseXaf,
      totalAttenduCotisationsXaf,
      resteCotisationsXaf,
      totalPotCotiseXaf,
      totalSecoursCotiseXaf,
      totalReserveCotiseXaf,
      totalEvenementielCotiseXaf,
      nbCotisationsPayees,
      nbCotisationsEnAttente,
      nbCotisationsEnRetard,
      totalPenalitesDuesXaf,
      totalPenalitesPayeesXaf,
      nbPenalitesDues,
      resteTotalAPayerXaf,
      estAJour,
      potRecuXaf,
      potAttenduXaf,
      soldeNetXaf,
      nbReunionsEmargees,
      nbPresences,
      nbRetards,
      nbAbsences,
      nbExcuses,
      tauxAssiduitePct,
    };
  });

  constructor() {
    if (isPlatformBrowser(this.platformId)) {
      effect(() => {
        const estConnecte = this.authService.estConnecte();
        const estModeDemo = this.authService.estModeDemo();
        if (estConnecte && estModeDemo) {
          untracked(() => this.restaurerDonneesDemo());
        } else if (estConnecte && !estModeDemo) {
          untracked(() => {
            this.reinitialiserEtatReelVide();
            this.chargerDonneesReelles();
          });
        }
      });

      effect(() => {
        const estConnecte = this.authService.estConnecte();
        const estModeDemo = this.authService.estModeDemo();
        const groupeId = this.authService.groupeActifId();
        if (estConnecte && !estModeDemo && groupeId) {
          untracked(() => this.chargerDonneesGroupe(groupeId));
        }
      });
    }
  }

  private restaurerDonneesDemo(): void {
    this.membres.set(this.initialMembres);
    this.membresGroupeActif.set(
      this.initialMembres.map((m) => ({
        ...m,
        role:
          m.id === 'usr-1'
            ? 'PRESIDENT'
            : m.id === 'usr-2'
              ? 'TRESORIER'
              : m.id === 'usr-3'
                ? 'SECRETAIRE'
                : 'MEMBRE',
      }))
    );
    this.groupes.set(this.initialGroupes);
    this.cotisations.set(this.initialCotisations);
    this.toursPot.set(this.initialToursPot);
    this.reunions.set(this.initialReunions);
    this.paiements.set(this.initialPaiements);
    this.penalites.set(this.initialPenalites);
    this.tarifications.set(this.initialTarifications);
  }

  private reinitialiserEtatReelVide(): void {
    this.membresGroupeActif.set([]);
    this.groupes.set([]);
    this.cotisations.set([]);
    this.toursPot.set([]);
    this.reunions.set([]);
    this.paiements.set([]);
    this.penalites.set([]);
    this.tarifications.set([]);
  }

  // Chargement réactif des données réelles depuis PostgreSQL via API Gateway (strictement filtré par utilisateur)
  chargerDonneesReelles(): void {
    this.isLoading.set(true);
    this.syncError.set(null);

    const erreurs: string[] = [];

    forkJoin({
      groupes: this.apiService.get<BackendGroupeDto[]>('/groupes/mes-groupes').pipe(
        catchError((err: Error) => {
          erreurs.push(err.message);
          return of(null);
        })
      ),
      membres: this.apiService.get<BackendMembreDto[]>('/membres').pipe(
        catchError((err: Error) => {
          erreurs.push(err.message);
          return of(null);
        })
      ),
      reunions: this.apiService.get<BackendReunionDto[]>('/reunions').pipe(
        catchError((err: Error) => {
          erreurs.push(err.message);
          return of(null);
        })
      ),
    })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.isLoading.set(false))
      )
      .subscribe((result) => {
        // 1. Membres réels (ms-identite)
        const membresData = this.extraireListe<BackendMembreDto>(result.membres);
        if (membresData.length > 0) {
          const mappedMembres: Membre[] = membresData.map((m) => ({
            id: m.id,
            nom: m.nom,
            prenom: m.prenom,
            telephone: m.telephone,
            email: m.email,
            avatarUrl: m.photoUrl || DEFAULT_AVATAR,
            photoUrl: m.photoUrl,
            ville: m.ville || 'Douala',
            pays: 'Cameroun',
            dateInscription: m.createdAt ? m.createdAt.substring(0, 10) : '',
            estVerifieKyc: true,
          }));
          this.membres.set(mappedMembres);
        }

        // 2. Groupes réels de l'utilisateur connecté uniquement (ms-gouvernance)
        const groupesData = this.extraireListe<BackendGroupeDto>(result.groupes);
        if (groupesData.length > 0) {
          const mappedGroupes: Groupe[] = groupesData.map((g) => ({
            id: g.id,
            nom: g.nom,
            description: g.description || '',
            createurMembreId: g.createurMembreId || '',
            typeSiege: g.typeSiege || 'ROTATIF',
            adresseSiegeFixe: g.adresseSiege,
            codeInvitation: g.codeInvitation,
            slug: g.slug,
            montantCotisationBaseXaf: g.montantCotisationPrincipale
              ? Number(g.montantCotisationPrincipale)
              : undefined,
            frequenceReunion: g.frequenceReunion || 'MENSUELLE',
            devise: 'XAF',
            nombreMembresMax: g.nombreMembresMax || 15,
            nombreMembresActuels: 1,
            statut: g.statut || 'ACTIF',
            premierBureauElu: g.premierBureauElu ?? false,
            approbationManuelle: Boolean(g.approbationManuelle),
            logoUrl: this.resoudreLogoUrl(g.logoUrl),
            reglementInterieur: g.reglementInterieur || undefined,
            statutsTexte: g.statutsTexte || undefined,
            statutsPdfUrl: this.resoudreLogoUrl(g.statutsPdfUrl),
            reglementPdfUrl: this.resoudreLogoUrl(g.reglementPdfUrl),
            soldeCaisseCashXaf: 0,
            soldeCaisseMobileMoneyXaf: 0,
            dateCreation: g.createdAt ? g.createdAt.substring(0, 10) : '',
          }));
          this.groupes.set(mappedGroupes);

          const actifId = this.authService.groupeActifId();
          if (!actifId || !mappedGroupes.some((g) => g.id === actifId)) {
            this.authService.setGroupeActif(mappedGroupes[0].id);
          }

          // 3. Réunions filtrées sur les groupes de l'utilisateur uniquement
          const mesGroupeIds = new Set(mappedGroupes.map((g) => g.id));
          const reunionsData = this.extraireListe<BackendReunionDto>(result.reunions).filter((r) =>
            mesGroupeIds.has(r.groupeId)
          );
          this.reunions.set(
            reunionsData.map((r, idx) => ({
              id: r.id,
              groupeId: r.groupeId,
              sessionId: r.sessionTontineId || '',
              numeroOrdre: idx + 1,
              titre: r.titre,
              dateReunion: r.dateReunion ? r.dateReunion.substring(0, 10) : '',
              heureDebut: r.dateReunion ? r.dateReunion.substring(11, 16) : '17:30',
              typeSiege: r.typeSiege || 'ROTATIF',
              hoteMembreId: r.hoteId,
              hoteNom: this.nomCompletMembre(r.hoteId),
              lieuAdresse: r.lieuReunion || 'À confirmer',
              ordreDuJour: r.ordreJour ? r.ordreJour.split('\n').filter((l) => l.trim().length > 0) : [],
              presences: [],
              totalCollecteSeanceXaf: 0,
              totalAmendesSeanceXaf: 0,
              compteRenduRedige: r.compteRendu,
              statut: r.statut || 'PLANIFIEE',
            }))
          );
        } else {
          // Nouvel utilisateur sans tontine : état propre vide (aucune tontine d'autrui exposée)
          this.reinitialiserEtatReelVide();
          this.authService.setGroupeActif('');
        }

        if (erreurs.length > 0) {
          this.syncError.set(erreurs[0]);
        } else {
          this.lastSyncedAt.set(new Date().toISOString());
        }
      });
  }

  consulterGroupeParCode(codeInvitation: string): Observable<GroupeApercuInvitation | null> {
    const code = codeInvitation.trim().toUpperCase();
    if (!code) {
      return of(null);
    }
    return this.apiService.get<BackendGroupeDto>(`/groupes/code/${encodeURIComponent(code)}`).pipe(
      map((res) => {
        const g = res?.data;
        if (!g?.id) {
          return null;
        }
        return {
          id: g.id,
          nom: g.nom,
          description: g.description || '',
          typeSiege: g.typeSiege || 'ROTATIF',
          adresseSiege: g.adresseSiege,
          frequenceReunion: g.frequenceReunion || 'MENSUELLE',
          montantCotisationPrincipale: g.montantCotisationPrincipale
            ? Number(g.montantCotisationPrincipale)
            : undefined,
          nombreMembresMax: g.nombreMembresMax || 15,
          codeInvitation: g.codeInvitation || code,
          approbationManuelle: Boolean(g.approbationManuelle),
          logoUrl: this.resoudreLogoUrl(g.logoUrl),
        };
      }),
      catchError(() => of(null))
    );
  }

  creerEtDemarrerSession(
    groupeId: string,
    payload: {
      libelle: string;
      dateDebut: string;
      dateFin?: string;
      montantCagnotteParSeance: number;
      nombreToursTotal: number;
    }
  ): Observable<{ succes: boolean; message: string }> {
    return this.apiService
      .post<BackendSessionDto>(`/groupes/${groupeId}/sessions`, {
        libelle: payload.libelle.trim(),
        dateDebut: payload.dateDebut,
        dateFin: payload.dateFin || null,
        montantCagnotteParSeance: payload.montantCagnotteParSeance,
        nombreToursTotal: payload.nombreToursTotal,
      })
      .pipe(
        switchMap((createdRes) => {
          const sessionId = createdRes?.data?.id;
          if (!sessionId) {
            return of({ succes: false, message: 'Impossible de créer la session.' });
          }
          return this.apiService
            .put<BackendSessionDto>(`/groupes/sessions/${sessionId}/demarrer`, {})
            .pipe(
              map((startedRes) => {
                const s = startedRes?.data || createdRes.data;
                if (s) {
                  this.appliquerSessionActiveAuGroupe(groupeId, s);
                }
                return { succes: true, message: `Session « ${payload.libelle} » démarrée avec succès !` };
              })
            );
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de démarrer la session financière.',
          })
        )
      );
  }

  private appliquerSessionActiveAuGroupe(groupeId: string, s: BackendSessionDto): void {
    const sessionMapped: SessionTontine = {
      id: s.id,
      groupeId,
      numeroSession: 1,
      libelle: s.libelle,
      dateDebut: s.dateDebut || '',
      dateFinPrevue: s.dateFin || '',
      montantPotParTourXaf: Number(s.montantCagnotteParSeance ?? 0),
      montantSecoursXaf: 5000,
      montantReserveXaf: 2000,
      nombreToursPrevu: s.nombreToursTotal,
      estActive: s.statut === 'EN_COURS',
      totalCollecteXaf: 0,
      totalDistribueXaf: 0,
    };

    this.groupes.update((list) =>
      list.map((g) => (g.id === groupeId ? { ...g, sessionActive: sessionMapped } : g))
    );
  }

  rejoindreGroupeParCode(
    codeInvitation: string
  ): Observable<{ succes: boolean; enAttente?: boolean; message: string }> {
    const code = codeInvitation.trim().toUpperCase();
    const membreId = this.authService.utilisateur().id;
    if (!code) {
      return of({ succes: false, message: "Veuillez saisir un code d'invitation valide." });
    }

    const query = membreId
      ? `/groupes/rejoindre?codeInvitation=${encodeURIComponent(code)}&membreId=${encodeURIComponent(membreId)}`
      : `/groupes/rejoindre?codeInvitation=${encodeURIComponent(code)}`;

    return this.apiService.post<BackendGroupeMembreDto>(query, {}).pipe(
      map((res) => {
        const enAttente = res?.data?.statut === 'EN_ATTENTE';
        if (!enAttente) {
          this.chargerDonneesReelles();
        }
        return {
          succes: true,
          enAttente,
          message:
            res?.message ||
            (enAttente
              ? "Demande d'adhésion enregistrée. En attente d'approbation manuelle par le Président."
              : 'Vous avez rejoint la tontine avec succès !'),
        };
      }),
      catchError((err: Error) =>
        of({
          succes: false,
          message: err.message || "Code d'invitation introuvable ou invalide.",
        })
      )
    );
  }

  listerDemandesAdhesion(groupeId: string): Observable<DemandeAdhesionItem[]> {
    if (!groupeId || groupeId.startsWith('grp-')) {
      return of([]);
    }
    return this.apiService.get<BackendGroupeMembreDto[]>(`/groupes/${groupeId}/demandes-adhesion`).pipe(
      map((res) => {
        const items = this.extraireListe<BackendGroupeMembreDto>(res);
        return items.map((gm) => ({
          id: gm.id,
          groupeId: gm.groupeId,
          membreId: gm.membreId,
          nomComplet: this.nomCompletMembre(gm.membreId),
          role: gm.role || 'MEMBRE',
          statut: gm.statut || 'EN_ATTENTE',
          dateAdhesion: gm.dateAdhesion ? gm.dateAdhesion.substring(0, 10) : '',
        }));
      }),
      catchError(() => of([]))
    );
  }

  traiterDemandeAdhesion(
    groupeId: string,
    membreId: string,
    approuve: boolean
  ): Observable<{ succes: boolean; message: string }> {
    return this.apiService
      .put<BackendGroupeMembreDto>(`/groupes/${groupeId}/membres/${membreId}/approbation`, {
        approuve,
      })
      .pipe(
        tap(() => {
          if (approuve) {
            this.chargerDonneesGroupe(groupeId);
          }
        }),
        map((res) => ({
          succes: true,
          message:
            res?.message ||
            (approuve ? 'Membre approuvé et ajouté à la tontine.' : 'Demande d’adhésion refusée.'),
        })),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de traiter cette demande d’adhésion.',
          })
        )
      );
  }

  televerserBlasonGroupe(
    groupeId: string,
    fichier: File
  ): Observable<{ succes: boolean; logoUrl?: string; message: string }> {
    if (this.authService.estModeDemo()) {
      const localUrl = isPlatformBrowser(this.platformId) ? URL.createObjectURL(fichier) : undefined;
      if (localUrl) {
        this.groupes.update((list) =>
          list.map((g) => (g.id === groupeId ? { ...g, logoUrl: localUrl } : g))
        );
      }
      return of({
        succes: true,
        logoUrl: localUrl,
        message: 'Blason de la tontine mis à jour (mode démo).',
      });
    }

    const formData = new FormData();
    formData.append('fichier', fichier);

    return this.apiService.postFormData<BackendGroupeDto>(`/groupes/${groupeId}/blason`, formData).pipe(
      map((res) => {
        const resolvedUrl = this.resoudreLogoUrl(res?.data?.logoUrl);
        if (resolvedUrl) {
          this.groupes.update((list) =>
            list.map((g) => (g.id === groupeId ? { ...g, logoUrl: resolvedUrl } : g))
          );
        }
        return {
          succes: true,
          logoUrl: resolvedUrl,
          message: res?.message || 'Blason de la tontine mis à jour avec succès.',
        };
      }),
      catchError((err: Error) =>
        of({
          succes: false,
          message: err.message || 'Impossible de téléverser le blason (JPEG, PNG ou WebP, max 2 Mo).',
        })
      )
    );
  }

  televerserDocumentGroupe(
    groupeId: string,
    type: 'statuts' | 'reglement',
    fichier: File
  ): Observable<{ succes: boolean; documentUrl?: string; message: string }> {
    const libelle = type === 'statuts' ? 'Statuts (PDF)' : 'Règlement intérieur (PDF)';
    if (this.authService.estModeDemo()) {
      const localUrl = isPlatformBrowser(this.platformId) ? URL.createObjectURL(fichier) : undefined;
      if (localUrl) {
        this.groupes.update((list) =>
          list.map((g) =>
            g.id === groupeId
              ? type === 'statuts'
                ? { ...g, statutsPdfUrl: localUrl }
                : { ...g, reglementPdfUrl: localUrl }
              : g
          )
        );
      }
      return of({
        succes: true,
        documentUrl: localUrl,
        message: `${libelle} enregistré (mode démo).`,
      });
    }

    const formData = new FormData();
    formData.append('fichier', fichier);

    return this.apiService
      .postFormData<BackendGroupeDto>(`/groupes/${groupeId}/documents/${type}`, formData)
      .pipe(
        map((res) => {
          const rawUrl = type === 'statuts' ? res?.data?.statutsPdfUrl : res?.data?.reglementPdfUrl;
          const resolvedUrl = this.resoudreLogoUrl(rawUrl);
          if (resolvedUrl) {
            this.groupes.update((list) =>
              list.map((g) =>
                g.id === groupeId
                  ? type === 'statuts'
                    ? { ...g, statutsPdfUrl: resolvedUrl }
                    : { ...g, reglementPdfUrl: resolvedUrl }
                  : g
              )
            );
          }
          return {
            succes: true,
            documentUrl: resolvedUrl,
            message: res?.message || `${libelle} mis à jour avec succès.`,
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || `Impossible de téléverser le fichier ${libelle} (format PDF, max 5 Mo).`,
          })
        )
      );
  }

  modifierDocumentsTexteGroupe(
    groupeId: string,
    statutsTexte: string,
    reglementInterieur: string
  ): Observable<{ succes: boolean; message: string }> {
    const cleanStatuts = statutsTexte.trim() || undefined;
    const cleanReglement = reglementInterieur.trim() || undefined;

    if (this.authService.estModeDemo()) {
      this.groupes.update((list) =>
        list.map((g) =>
          g.id === groupeId
            ? { ...g, statutsTexte: cleanStatuts, reglementInterieur: cleanReglement }
            : g
        )
      );
      return of({ succes: true, message: 'Statuts et règlement intérieur mis à jour (mode démo).' });
    }

    return this.apiService
      .put<BackendGroupeDto>(`/groupes/${groupeId}/documents/texte`, {
        statutsTexte: cleanStatuts ?? '',
        reglementInterieur: cleanReglement ?? '',
      })
      .pipe(
        map((res) => {
          this.groupes.update((list) =>
            list.map((g) =>
              g.id === groupeId
                ? {
                  ...g,
                  statutsTexte: res?.data?.statutsTexte || undefined,
                  reglementInterieur: res?.data?.reglementInterieur || undefined,
                }
                : g
            )
          );
          return {
            succes: true,
            message: res?.message || 'Statuts et règlement intérieur enregistrés.',
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de mettre à jour les textes officiels.',
          })
        )
      );
  }

  private resoudreLogoUrl(logoUrl?: string): string | undefined {
    if (!logoUrl) {
      return undefined;
    }
    if (
      logoUrl.startsWith('http://') ||
      logoUrl.startsWith('https://') ||
      logoUrl.startsWith('data:')
    ) {
      return logoUrl;
    }
    const baseOrigin = environment.apiUrl.replace(/\/api\/v1\/?$/, '');
    return `${baseOrigin}${logoUrl.startsWith('/') ? '' : '/'}${logoUrl}`;
  }

  // Chargement des données financières et membres pour le groupe actif (ms-gouvernance + ms-finances)
  chargerDonneesGroupe(groupeId: string): void {
    if (!groupeId || groupeId.startsWith('grp-')) {
      return;
    }

    const erreurs: string[] = [];

    forkJoin({
      membresGroupe: this.apiService
        .get<BackendGroupeMembreDto[]>(`/groupes/${groupeId}/membres`)
        .pipe(
          catchError((err: Error) => {
            erreurs.push(err.message);
            return of(null);
          })
        ),
      sessionActive: this.apiService
        .get<BackendSessionDto>(`/groupes/${groupeId}/sessions/active`)
        .pipe(catchError(() => of(null))),
      mandatActif: this.apiService
        .get<BackendMandatDto>(`/groupes/${groupeId}/bureau/actif`)
        .pipe(catchError(() => of(null))),
      cotisations: this.apiService
        .get<BackendCotisationDto[]>(`/cotisations/groupe/${groupeId}`)
        .pipe(
          catchError((err: Error) => {
            erreurs.push(err.message);
            return of(null);
          })
        ),
      paiements: this.apiService
        .get<BackendPaiementDto[]>(`/paiements/groupe/${groupeId}`)
        .pipe(
          catchError((err: Error) => {
            erreurs.push(err.message);
            return of(null);
          })
        ),
      penalites: this.apiService
        .get<BackendPenaliteDto[]>(`/penalites/groupe/${groupeId}`)
        .pipe(
          catchError((err: Error) => {
            erreurs.push(err.message);
            return of(null);
          })
        ),
      tarifs: this.apiService
        .get<BackendTarificationDto[]>(`/penalites/tarifs/groupe/${groupeId}`)
        .pipe(
          catchError((err: Error) => {
            erreurs.push(err.message);
            return of(null);
          })
        ),
      pots: this.apiService
        .get<BackendPotSessionDto[]>(`/cotisations/pots/groupe/${groupeId}`)
        .pipe(
          catchError((err: Error) => {
            erreurs.push(err.message);
            return of(null);
          })
        ),
      prets: this.apiService
        .get<
          Array<{
            id: string;
            montantPrincipalXaf?: number;
            montantRembourseXaf?: number;
            statut?: string;
          }>
        >(`/cotisations/prets/groupe/${groupeId}`)
        .pipe(catchError(() => of(null))),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((result) => {
        // Membres réellement adhérents à CE groupe (isolation multi-tenant stricte)
        const membresGroupeData = this.extraireListe<BackendGroupeMembreDto>(result.membresGroupe);
        const utilisateurCourant = this.authService.utilisateur();
        const annuaire = this.membres();

        const mappedMembresGroupe: MembreGroupeItem[] = membresGroupeData.map((gm) => {
          const fromUser =
            utilisateurCourant.id && utilisateurCourant.id === gm.membreId
              ? utilisateurCourant
              : undefined;
          const fromDirectory = annuaire.find((m) => m.id === gm.membreId);
          const profil = fromUser || fromDirectory;

          return {
            id: gm.membreId,
            nom: profil?.nom || 'Membre',
            prenom: profil?.prenom || '',
            telephone: profil?.telephone || '',
            email: profil?.email || '',
            avatarUrl: profil?.avatarUrl || DEFAULT_AVATAR,
            ville: profil?.ville || '',
            pays: profil?.pays || 'Cameroun',
            dateInscription: gm.dateAdhesion ? gm.dateAdhesion.substring(0, 10) : '',
            estVerifieKyc: profil?.estVerifieKyc ?? false,
            role: gm.role || 'MEMBRE',
            dateAdhesion: gm.dateAdhesion ? gm.dateAdhesion.substring(0, 10) : undefined,
          };
        });

        this.membresGroupeActif.set(mappedMembresGroupe);
        this.enrichirProfilsMembresGroupe(groupeId, mappedMembresGroupe);
        if (mappedMembresGroupe.length > 0) {
          this.groupes.update((list) =>
            list.map((g) =>
              g.id === groupeId ? { ...g, nombreMembresActuels: mappedMembresGroupe.length } : g
            )
          );

          // Synchroniser le rôle réel de l'utilisateur courant dans ce groupe
          const monAdhesionGroupe = mappedMembresGroupe.find(
            (m) => m.id === utilisateurCourant.id
          );
          if (monAdhesionGroupe) {
            this.authService.session.update((s) => {
              const existe = s.adhesions.some((a) => a.groupeId === groupeId);
              const adhesions = existe
                ? s.adhesions.map((a) =>
                  a.groupeId === groupeId ? { ...a, role: monAdhesionGroupe.role } : a
                )
                : [
                  ...s.adhesions,
                  {
                    id: `adh-${groupeId}`,
                    groupeId,
                    groupeNom: this.groupeActif().nom,
                    membreId: utilisateurCourant.id,
                    role: monAdhesionGroupe.role,
                    statut: 'ACTIF' as const,
                    totalCotiseXaf: 0,
                    totalPenalitesXaf: 0,
                    aRecuPot: false,
                    dateAdhesion: monAdhesionGroupe.dateAdhesion || '',
                  },
                ];
              return { ...s, adhesions };
            });
          }
        }

        // Session active réelle (ms-gouvernance)
        const sessionServer = result.sessionActive?.data;
        if (sessionServer?.id) {
          this.appliquerSessionActiveAuGroupe(groupeId, sessionServer);
        } else {
          this.groupes.update((list) =>
            list.map((g) => (g.id === groupeId ? { ...g, sessionActive: undefined } : g))
          );
        }

        // Mandat de bureau actif réel (ms-gouvernance)
        const mandatServer = result.mandatActif?.data;
        if (mandatServer?.id) {
          const resolveNom = (id: string): string => {
            const m = mappedMembresGroupe.find((item) => item.id === id);
            return m ? `${m.prenom} ${m.nom}`.trim() : this.nomCompletMembre(id);
          };
          const mandatMapped: MandatBureau = {
            id: mandatServer.id,
            groupeId,
            presidentMembreId: mandatServer.presidentMembreId,
            presidentNom: resolveNom(mandatServer.presidentMembreId),
            tresorierMembreId: mandatServer.tresorierMembreId,
            tresorierNom: resolveNom(mandatServer.tresorierMembreId),
            secretaireMembreId: mandatServer.secretaireMembreId,
            secretaireNom: resolveNom(mandatServer.secretaireMembreId),
            dateDebut: mandatServer.dateDebut || '',
            dateFinPrevue: mandatServer.dateFin || '',
            estActif: Boolean(mandatServer.actif ?? true),
          };
          this.groupes.update((list) =>
            list.map((g) =>
              g.id === groupeId ? { ...g, mandatActif: mandatMapped, premierBureauElu: true } : g
            )
          );
        } else {
          this.groupes.update((list) =>
            list.map((g) =>
              g.id === groupeId ? { ...g, mandatActif: undefined, premierBureauElu: false } : g
            )
          );
        }

        const cotisationsData = this.extraireListe<BackendCotisationDto>(result.cotisations);
        if (cotisationsData.length > 0) {
          this.cotisations.set(
            cotisationsData.map((c) => ({
              id: c.id,
              groupeId: c.groupeId,
              sessionId: c.sessionId || this.sessionActive()?.id || 'ses-1',
              reunionId: c.reunionId,
              membreId: c.membreId,
              membreNom: this.nomCompletMembre(c.membreId),
              typeCotisation: c.typeCotisation || 'ROTATIVE_POT',
              montantAttenduXaf: Number(c.montantDu ?? 0),
              montantPayeXaf: Number(c.montantPaye ?? 0),
              dateEcheance: c.dateLimitePaiement ? c.dateLimitePaiement.substring(0, 10) : '',
              datePaiement: c.datePaiement ? c.datePaiement.substring(0, 10) : undefined,
              statut: c.statut || 'EN_ATTENTE',
            }))
          );
        }

        const paiementsData = this.extraireListe<BackendPaiementDto>(result.paiements);
        if (paiementsData.length > 0) {
          const mappedPaiements: Paiement[] = paiementsData.map((p) => ({
            id: p.id,
            cotisationId: p.cotisationId,
            groupeId: p.groupeId,
            sessionId: p.sessionId || this.sessionActive()?.id || 'ses-1',
            membreId: p.membreId,
            membreNom: this.nomCompletMembre(p.membreId),
            montantXaf: Number(p.montant ?? 0),
            modePaiement: p.modePaiement || 'CASH',
            typeCotisation: p.typeCotisation || 'ROTATIVE_POT',
            statut: p.statut || 'VALIDE',
            cleIdempotence: p.cleIdempotence || p.id,
            referenceTransaction: p.reference,
            preuveUrl: p.pieceJointeUrl,
            commentaire: p.commentaire,
            valideParTresorierId: p.validePar,
            datePaiement: this.formaterDateHeure(p.datePaiement || p.createdAt),
            dateValidation: p.dateValidation ? this.formaterDateHeure(p.dateValidation) : undefined,
          }));
          this.paiements.set(mappedPaiements);
        }

        const penalitesData = this.extraireListe<BackendPenaliteDto>(result.penalites);
        if (penalitesData.length > 0) {
          this.penalites.set(
            penalitesData.map((p) => ({
              id: p.id,
              groupeId: p.groupeId,
              sessionId: p.sessionId || this.sessionActive()?.id || 'ses-1',
              reunionId: p.reunionId,
              membreId: p.membreId,
              membreNom: this.nomCompletMembre(p.membreId),
              typeInfraction: p.typeInfraction || 'AUTRE',
              motif: p.motif || 'Sanction disciplinaire',
              montantXaf: Number(p.montant ?? 0),
              statut: p.statut || 'EN_ATTENTE',
              dateApplication: this.formaterDateHeure(p.creeLe),
              dateReglement: p.datePaiement ? this.formaterDateHeure(p.datePaiement) : undefined,
              appliqueParNom: 'Bureau exécutif',
            }))
          );
        }

        const tarifsData = this.extraireListe<BackendTarificationDto>(result.tarifs);
        if (tarifsData.length > 0) {
          this.tarifications.set(
            tarifsData.map((t) => ({
              id: t.id,
              groupeId: t.groupeId,
              typeInfraction: t.typeInfraction,
              libelle: t.libelle || t.typeInfraction.replace(/_/g, ' '),
              montantForfaitaireXaf: Number(t.montant ?? 0),
              estPourcentage: false,
              actif: t.actif ?? true,
            }))
          );
        }

        const potsData = this.extraireListe<BackendPotSessionDto>(result.pots);
        if (potsData.length > 0) {
          this.toursPot.set(
            potsData
              .map((pot, idx) => this.mapperBackendPot(pot, idx))
              .sort((a, b) => a.numeroTour - b.numeroTour)
          );
        }

        // Recalcul comptable net de la caisse : Entrées (paiements validés + pénalités payées + remboursements prêts)
        // - Sorties (pots décaissés + principal des prêts décaissés)
        const pretsData = this.extraireListe<{
          id: string;
          montantPrincipalXaf?: number;
          montantRembourseXaf?: number;
          statut?: string;
        }>(result.prets);
        this.recalculerSoldesCaisse(groupeId, pretsData);

        if (erreurs.length === 0) {
          this.lastSyncedAt.set(new Date().toISOString());
        } else {
          this.syncError.set(erreurs[0]);
        }
      });
  }

  // ACTIONS RÉACTIVES (Signaux optimistes + synchronisation API Gateway via RxJS)

  // Enregistrer un paiement (Cash avec preuve obligatoire ou Mobile Money)
  enregistrerPaiement(req: EnregistrerPaiementRequest): void {
    const cleIdempotence = req.cleIdempotence || 'idemp-' + Date.now();
    const cotisationAssociee = this.cotisations().find(
      (c) =>
        c.groupeId === req.groupeId &&
        c.membreId === req.membreId &&
        c.typeCotisation === req.typeCotisation
    );
    const membre = this.membres().find((m) => m.id === req.membreId);
    const preuveUrl =
      req.preuveRecuBase64 ||
      'https://images.unsplash.com/photo-1554224155-8d04cb21cd6c?fit=crop&w=600&h=400&q=80';

    const nouveauPaiement: Paiement = {
      id: 'pay-' + Date.now(),
      cotisationId: cotisationAssociee?.id,
      groupeId: req.groupeId,
      sessionId: req.sessionId,
      membreId: req.membreId,
      membreNom: membre ? `${membre.prenom} ${membre.nom}` : 'Membre',
      montantXaf: req.montantXaf,
      modePaiement: req.modePaiement,
      typeCotisation: req.typeCotisation,
      statut: 'VALIDE',
      cleIdempotence,
      referenceTransaction: req.referenceTransaction,
      preuveUrl,
      commentaire: req.commentaire,
      valideParTresorierId: this.authService.utilisateur().id,
      datePaiement: new Date().toISOString().replace('T', ' ').substring(0, 16),
      dateValidation: new Date().toISOString().replace('T', ' ').substring(0, 16),
    };

    // Mise à jour optimiste
    this.paiements.update((list) => [nouveauPaiement, ...list]);

    this.cotisations.update((list) =>
      list.map((c) => {
        if (
          c.groupeId === req.groupeId &&
          c.membreId === req.membreId &&
          c.typeCotisation === req.typeCotisation
        ) {
          return {
            ...c,
            montantPayeXaf: c.montantPayeXaf + req.montantXaf,
            statut: 'PAYE',
            datePaiement: new Date().toISOString().substring(0, 10),
          };
        }
        return c;
      })
    );

    this.groupes.update((list) =>
      list.map((g) => {
        if (g.id === req.groupeId) {
          return {
            ...g,
            soldeCaisseCashXaf:
              req.modePaiement === 'CASH'
                ? g.soldeCaisseCashXaf + req.montantXaf
                : g.soldeCaisseCashXaf,
            soldeCaisseMobileMoneyXaf:
              req.modePaiement !== 'CASH'
                ? g.soldeCaisseMobileMoneyXaf + req.montantXaf
                : g.soldeCaisseMobileMoneyXaf,
          };
        }
        return g;
      })
    );

    const endpoint = req.modePaiement === 'CASH' ? '/paiements/cash' : '/paiements/mobile-money';
    const payload =
      req.modePaiement === 'CASH'
        ? {
          cotisationId: cotisationAssociee?.id ?? null,
          membreId: req.membreId,
          groupeId: req.groupeId,
          montant: req.montantXaf,
          cleIdempotence,
          pieceJointeUrl: preuveUrl,
          commentaire: req.commentaire ?? null,
        }
        : {
          cotisationId: cotisationAssociee?.id ?? null,
          membreId: req.membreId,
          groupeId: req.groupeId,
          montant: req.montantXaf,
          cleIdempotence,
          numeroTelephone: membre?.telephone || this.authService.utilisateur().telephone,
          modePaiement: req.modePaiement,
        };

    this.apiService
      .post<BackendPaiementDto>(endpoint, payload)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
          if (res?.data?.id) {
            this.paiements.update((list) =>
              list.map((p) => (p.id === nouveauPaiement.id ? { ...p, id: res.data.id } : p))
            );
          }
        },
        error: (err: Error) => {
          this.syncError.set(err.message);
        },
      });
  }

  // Appliquer une sanction / amende
  appliquerSanction(param: {
    membreId: string;
    typeInfraction: TypeInfraction;
    montantXaf: number;
    motif: string;
  }): void {
    const membre = this.membres().find((m) => m.id === param.membreId);
    const grp = this.groupeActif();
    const ses = this.sessionActive();
    const reunion = this.prochaineReunion();

    const nouvellePenalite: Penalite = {
      id: 'pen-' + Date.now(),
      groupeId: grp.id,
      sessionId: ses?.id || 'ses-1',
      reunionId: reunion?.id,
      membreId: param.membreId,
      membreNom: membre ? `${membre.prenom} ${membre.nom}` : 'Membre',
      typeInfraction: param.typeInfraction,
      motif: param.motif,
      montantXaf: param.montantXaf,
      statut: 'EN_ATTENTE',
      dateApplication: new Date().toISOString().replace('T', ' ').substring(0, 16),
      appliqueParNom: `${this.authService.utilisateur().prenom} ${this.authService.utilisateur().nom} (${this.roleActif()})`,
    };

    this.penalites.update((list) => [nouvellePenalite, ...list]);

    this.apiService
      .post<BackendPenaliteDto>('/penalites', {
        membreId: param.membreId,
        groupeId: grp.id,
        sessionId: ses?.id ?? null,
        reunionId: reunion?.id ?? null,
        typeInfraction: param.typeInfraction,
        montant: param.montantXaf,
        motif: param.motif,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
          if (res?.data?.id) {
            this.penalites.update((list) =>
              list.map((p) => (p.id === nouvellePenalite.id ? { ...p, id: res.data.id } : p))
            );
          }
        },
        error: (err: Error) => {
          this.syncError.set(err.message);
        },
      });
  }

  // Régler une amende
  reglerSanction(penaliteId: string): void {
    this.penalites.update((list) =>
      list.map((p) => {
        if (p.id === penaliteId) {
          return {
            ...p,
            statut: 'PAYEE',
            dateReglement: new Date().toISOString().replace('T', ' ').substring(0, 16),
          };
        }
        return p;
      })
    );

    this.apiService
      .put<BackendPenaliteDto>(`/penalites/${penaliteId}/payer`, {})
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
        },
        error: (err: Error) => {
          this.syncError.set(err.message);
        },
      });
  }

  private formaterLocalDateTimeSansZ(date: Date): string {
    const pad = (n: number): string => String(n).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
  }

  private normaliserStatutPresenceBackend(statut: StatutPresence): 'PRESENT' | 'RETARD' | 'EXCUSE' | 'ABSENT' {
    if (statut === 'ABSENT_JUSTIFIE') return 'EXCUSE';
    if (statut === 'ABSENT_NON_JUSTIFIE') return 'ABSENT';
    return statut;
  }

  // Charger le registre des présences d'une réunion depuis ms-gouvernance
  chargerPresencesReunion(reunionId: string): Observable<PresenceMembre[]> {
    const locale = this.reunions().find((r) => r.id === reunionId);
    if (!reunionId || this.authService.estModeDemo() || reunionId.startsWith('reu-')) {
      return of(locale?.presences || []);
    }

    return this.apiService.get<BackendPresenceDto[]>(`/reunions/${reunionId}/presences`).pipe(
      map((res) => {
        const list = this.extraireListe<BackendPresenceDto>(res);
        const mapped: PresenceMembre[] = list.map((p) => ({
          id: p.id,
          reunionId: p.reunionId,
          membreId: p.membreId,
          membreNom: this.nomCompletMembre(p.membreId),
          statut: p.statut,
          heureArrivee: p.heureArrivee ? p.heureArrivee.substring(11, 16) : undefined,
          motifAbsence: p.justification,
          procuration: Boolean(p.procuration),
          mandataireId: p.mandataireId,
          mandataireNom: p.mandataireId ? this.nomCompletMembre(p.mandataireId) : undefined,
        }));
        this.reunions.update((items) =>
          items.map((r) => (r.id === reunionId ? { ...r, presences: mapped } : r))
        );
        return mapped;
      }),
      catchError(() => of(locale?.presences || []))
    );
  }

  // Planifier une nouvelle séance de réunion (Président / Secrétaire / Créateur)
  planifierReunion(
    groupeId: string,
    payload: PlanifierReunionPayload
  ): Observable<{ succes: boolean; reunion?: Reunion; message: string }> {
    const groupe = this.groupes().find((g) => g.id === groupeId) || this.groupeActif();
    const session = groupe.sessionActive;
    const titre = payload.titre.trim();
    const dateStr = payload.dateReunion.trim();
    const heureStr = (payload.heureDebut || '17:30').trim().substring(0, 5);
    const lieuAdresse = payload.lieuAdresse.trim() || groupe.adresseSiegeFixe || 'Siège de la tontine';
    const typeSiege = payload.typeSiege || groupe.typeSiege || 'FIXE';
    const pointsPropres = payload.ordreDuJour.map((p) => p.trim()).filter((p) => p.length > 0);
    const numeroOrdre = this.reunions().filter((r) => r.groupeId === groupeId).length + 1;

    if (!titre || !dateStr) {
      return of({ succes: false, message: 'Veuillez renseigner le titre et la date de la séance.' });
    }

    if (this.authService.estModeDemo()) {
      const nouvelleReunion: Reunion = {
        id: `reu-${Date.now()}`,
        groupeId,
        sessionId: session?.id || '',
        numeroOrdre,
        titre,
        dateReunion: dateStr,
        heureDebut: heureStr,
        typeSiege,
        hoteMembreId: payload.hoteMembreId || undefined,
        hoteNom: payload.hoteMembreId ? this.nomCompletMembre(payload.hoteMembreId) : groupe.nom,
        lieuAdresse,
        ordreDuJour: pointsPropres,
        presences: [],
        totalCollecteSeanceXaf: 0,
        totalAmendesSeanceXaf: 0,
        statut: 'PLANIFIEE',
      };
      this.reunions.update((list) => [nouvelleReunion, ...list]);
      return of({
        succes: true,
        reunion: nouvelleReunion,
        message: `Séance « ${titre} » planifiée avec succès (mode démo).`,
      });
    }

    const body = {
      groupeId,
      sessionTontineId: session?.id || null,
      titre,
      dateReunion: `${dateStr}T${heureStr}:00`,
      lieuReunion: lieuAdresse,
      typeSiege,
      hoteId: payload.hoteMembreId || null,
      ordreJour: pointsPropres.length > 0 ? pointsPropres.join('\n') : null,
    };

    return this.apiService.post<BackendReunionDto>('/reunions', body).pipe(
      map((res) => {
        const dto = res?.data;
        const creee: Reunion = {
          id: dto?.id || `reu-${Date.now()}`,
          groupeId: dto?.groupeId || groupeId,
          sessionId: dto?.sessionTontineId || session?.id || '',
          numeroOrdre,
          titre: dto?.titre || titre,
          dateReunion: dto?.dateReunion ? dto.dateReunion.substring(0, 10) : dateStr,
          heureDebut: dto?.dateReunion ? dto.dateReunion.substring(11, 16) : heureStr,
          typeSiege: dto?.typeSiege || typeSiege,
          hoteMembreId: dto?.hoteId || payload.hoteMembreId,
          hoteNom: (dto?.hoteId || payload.hoteMembreId)
            ? this.nomCompletMembre(dto?.hoteId || payload.hoteMembreId)
            : groupe.nom,
          lieuAdresse: dto?.lieuReunion || lieuAdresse,
          ordreDuJour: dto?.ordreJour
            ? dto.ordreJour.split('\n').filter((l) => l.trim().length > 0)
            : pointsPropres,
          presences: [],
          totalCollecteSeanceXaf: 0,
          totalAmendesSeanceXaf: 0,
          compteRenduRedige: dto?.compteRendu,
          statut: dto?.statut || 'PLANIFIEE',
        };
        this.reunions.update((list) => [creee, ...list.filter((r) => r.id !== creee.id)]);
        this.syncError.set(null);
        this.lastSyncedAt.set(new Date().toISOString());
        return {
          succes: true,
          reunion: creee,
          message: res?.message || `Séance « ${creee.titre} » planifiée avec succès.`,
        };
      }),
      catchError((err: Error) =>
        of({
          succes: false,
          message: err.message || 'Impossible de planifier la séance.',
        })
      )
    );
  }

  // Ouvrir / Démarrer une séance en direct (déclenche aussi la génération automatique des cotisations)
  demarrerReunion(reunionId: string): Observable<{ succes: boolean; message: string }> {
    const cible = this.reunions().find((r) => r.id === reunionId);
    if (!cible) {
      return of({ succes: false, message: 'Séance introuvable.' });
    }

    if (this.authService.estModeDemo()) {
      this.reunions.update((list) =>
        list.map((r) => (r.id === reunionId ? { ...r, statut: 'EN_COURS' } : r))
      );
      return of({ succes: true, message: 'Séance ouverte en direct (mode démo).' });
    }

    return this.apiService.put<BackendReunionDto>(`/reunions/${reunionId}/demarrer`, {}).pipe(
      tap(() => {
        this.reunions.update((list) =>
          list.map((r) => (r.id === reunionId ? { ...r, statut: 'EN_COURS' } : r))
        );
        this.syncError.set(null);
        this.lastSyncedAt.set(new Date().toISOString());
        if (cible.groupeId) {
          this.chargerDonneesGroupe(cible.groupeId);
        }
      }),
      map((res) => ({
        succes: true,
        message:
          res?.message ||
          'Séance ouverte en direct ! Les cotisations de la réunion sont générées automatiquement.',
      })),
      catchError((err: Error) =>
        of({
          succes: false,
          message: err.message || 'Impossible de démarrer la séance.',
        })
      )
    );
  }

  // Mettre à jour l'ordre du jour d'une séance
  mettreAJourOrdreDuJour(
    reunionId: string,
    points: string[]
  ): Observable<{ succes: boolean; message: string }> {
    const pointsPropres = points.map((p) => p.trim()).filter((p) => p.length > 0);
    if (pointsPropres.length === 0) {
      return of({ succes: false, message: 'Ajoutez au moins un point à l’ordre du jour.' });
    }

    this.reunions.update((list) =>
      list.map((r) => (r.id === reunionId ? { ...r, ordreDuJour: pointsPropres } : r))
    );

    if (this.authService.estModeDemo()) {
      return of({ succes: true, message: 'Ordre du jour enregistré (mode démo).' });
    }

    return this.apiService
      .put<BackendReunionDto>(`/reunions/${reunionId}/ordre-du-jour`, {
        ordreJour: pointsPropres.join('\n'),
      })
      .pipe(
        map((res) => {
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
          return {
            succes: true,
            message: res?.message || 'Ordre du jour enregistré avec succès.',
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de mettre à jour l’ordre du jour.',
          })
        )
      );
  }

  // Marquer une présence pendant la réunion en direct (upsert si membre pas encore dans presences)
  mettreAJourPresence(
    reunionId: string,
    membreId: string,
    nouveauStatut: StatutPresence
  ): void {
    const statutNormalise = this.normaliserStatutPresenceBackend(nouveauStatut);
    const estArrive = statutNormalise === 'PRESENT' || statutNormalise === 'RETARD';
    const maintenant = new Date();
    const heureAffichage = estArrive ? maintenant.toTimeString().substring(0, 5) : undefined;
    const membreNom = this.nomCompletMembre(membreId);

    this.reunions.update((list) =>
      list.map((r) => {
        if (r.id !== reunionId) {
          return r;
        }
        const existe = r.presences.some((p) => p.membreId === membreId);
        const presencesMaj: PresenceMembre[] = existe
          ? r.presences.map((p) =>
            p.membreId === membreId
              ? {
                ...p,
                statut: statutNormalise,
                heureArrivee: heureAffichage,
              }
              : p
          )
          : [
            ...r.presences,
            {
              reunionId,
              membreId,
              membreNom,
              statut: statutNormalise,
              heureArrivee: heureAffichage,
            },
          ];
        return {
          ...r,
          presences: presencesMaj,
        };
      })
    );

    if (this.authService.estModeDemo()) {
      return;
    }

    this.apiService
      .post<BackendPresenceDto>(`/reunions/${reunionId}/presences`, {
        membreId,
        statut: statutNormalise,
        heureArrivee: estArrive ? this.formaterLocalDateTimeSansZ(maintenant) : null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
        },
        error: (err: Error) => {
          this.syncError.set(err.message);
        },
      });
  }

  // Enregistrer une procuration / représentation en séance (F-34 : Diaspora & Absents excusés)
  enregistrerProcuration(
    reunionId: string,
    membreId: string,
    mandataireId: string,
    justification?: string
  ): Observable<{ succes: boolean; message: string }> {
    if (!reunionId || !membreId || !mandataireId) {
      return of({ succes: false, message: 'Veuillez sélectionner un mandataire valide.' });
    }
    if (membreId === mandataireId) {
      return of({ succes: false, message: 'Un membre ne peut pas se donner procuration à lui-même.' });
    }

    const reunionCourante = this.reunions().find((r) => r.id === reunionId);
    const nbProcurationsMandataire = (reunionCourante?.presences || []).filter(
      (p) => p.procuration && p.mandataireId === mandataireId && p.membreId !== membreId
    ).length;
    if (nbProcurationsMandataire >= 2) {
      return of({
        succes: false,
        message: 'Un même mandataire ne peut détenir plus de 2 procurations dans une même séance.',
      });
    }

    const membreNom = this.nomCompletMembre(membreId);
    const mandataireNom = this.nomCompletMembre(mandataireId);
    const motifPropre = justification?.trim() || 'Représenté par procuration';

    const appliquerLocal = (): void => {
      this.reunions.update((list) =>
        list.map((r) => {
          if (r.id !== reunionId) {
            return r;
          }
          const existe = r.presences.some((p) => p.membreId === membreId);
          const entree: PresenceMembre = {
            reunionId,
            membreId,
            membreNom,
            statut: 'EXCUSE',
            motifAbsence: motifPropre,
            procuration: true,
            mandataireId,
            mandataireNom,
          };
          const presencesMaj = existe
            ? r.presences.map((p) => (p.membreId === membreId ? { ...p, ...entree } : p))
            : [...r.presences, entree];
          return { ...r, presences: presencesMaj };
        })
      );
    };

    if (this.authService.estModeDemo()) {
      appliquerLocal();
      return of({
        succes: true,
        message: `Procuration enregistrée : ${membreNom} est représenté(e) par ${mandataireNom} (mode démo).`,
      });
    }

    return this.apiService
      .post<BackendPresenceDto>(`/reunions/${reunionId}/procuration`, {
        membreId,
        mandataireId,
        justification: motifPropre,
      })
      .pipe(
        map((res) => {
          appliquerLocal();
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
          return {
            succes: true,
            message:
              res?.message ||
              `Procuration enregistrée : ${membreNom} représenté(e) par ${mandataireNom}.`,
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible d’enregistrer cette procuration.',
          })
        )
      );
  }

  // Annuler une procuration enregistrée avant la clôture de séance
  annulerProcuration(
    reunionId: string,
    membreId: string
  ): Observable<{ succes: boolean; message: string }> {
    const retirerLocal = (): void => {
      this.reunions.update((list) =>
        list.map((r) => {
          if (r.id !== reunionId) {
            return r;
          }
          return {
            ...r,
            presences: r.presences.map((p) =>
              p.membreId === membreId
                ? { ...p, procuration: false, mandataireId: undefined, mandataireNom: undefined }
                : p
            ),
          };
        })
      );
    };

    if (this.authService.estModeDemo()) {
      retirerLocal();
      return of({ succes: true, message: 'Procuration annulée (mode démo).' });
    }

    return this.apiService
      .delete<BackendPresenceDto>(`/reunions/${reunionId}/procuration?membreId=${encodeURIComponent(membreId)}`)
      .pipe(
        map((res) => {
          retirerLocal();
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
          return {
            succes: true,
            message: res?.message || 'Procuration annulée avec succès.',
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible d’annuler cette procuration.',
          })
        )
      );
  }

  // F-37 : Générer un jeton signé temporaire pour le QR Code d'émargement express en séance
  genererTokenQrEmargement(
    reunionId: string,
    dureeMinutes = 240
  ): Observable<{
    succes: boolean;
    token?: string;
    expireLe?: string;
    urlRelative?: string;
    message: string;
  }> {
    if (!reunionId) {
      return of({ succes: false, message: 'Séance introuvable.' });
    }
    if (this.authService.estModeDemo()) {
      const expireLe = new Date(Date.now() + dureeMinutes * 60000).toISOString();
      const demoToken = `demo-${reunionId.slice(0, 8)}.signed`;
      return of({
        succes: true,
        token: demoToken,
        expireLe,
        urlRelative: `/reunions/emarger/${reunionId}?token=${demoToken}`,
        message: 'QR Code d’émargement généré (mode démo).',
      });
    }

    return this.apiService
      .post<{ reunionId: string; token: string; expireLe: string; urlRelative: string }>(
        `/reunions/${reunionId}/emargement-qr/token?dureeMinutes=${dureeMinutes}`,
        {}
      )
      .pipe(
        map((res) => {
          const data = res?.data;
          if (!data?.token) {
            return { succes: false, message: 'Réponse invalide lors de la génération du QR Code.' };
          }
          return {
            succes: true,
            token: data.token,
            expireLe: data.expireLe,
            urlRelative: data.urlRelative,
            message: res?.message || 'QR Code d’émargement généré.',
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de générer le QR Code d’émargement.',
          })
        )
      );
  }

  // F-37 : Valider sa présence PRESENT en scannant le QR Code signé de la séance
  validerEmargementQr(
    reunionId: string,
    token: string
  ): Observable<{ succes: boolean; message: string; heureArrivee?: string }> {
    if (!reunionId || !token.trim()) {
      return of({ succes: false, message: 'QR Code d’émargement incomplet ou invalide.' });
    }

    const uid = this.authService.utilisateur().id;
    const maintenant = new Date();
    const heureStr = `${String(maintenant.getHours()).padStart(2, '0')}:${String(maintenant.getMinutes()).padStart(2, '0')}`;

    const appliquerPresenceLocale = (): void => {
      if (!uid) {
        return;
      }
      const nom = this.nomCompletMembre(uid);
      this.reunions.update((list) =>
        list.map((r) => {
          if (r.id !== reunionId) {
            return r;
          }
          const existe = r.presences.some((p) => p.membreId === uid);
          const entree: PresenceMembre = {
            reunionId,
            membreId: uid,
            membreNom: nom,
            statut: 'PRESENT',
            heureArrivee: heureStr,
            motifAbsence: 'Émargement express QR Code',
            procuration: false,
          };
          return {
            ...r,
            presences: existe
              ? r.presences.map((p) => (p.membreId === uid ? { ...p, ...entree } : p))
              : [...r.presences, entree],
          };
        })
      );
    };

    if (this.authService.estModeDemo()) {
      appliquerPresenceLocale();
      return of({
        succes: true,
        message: 'Présence confirmée par QR Code (mode démo) !',
        heureArrivee: heureStr,
      });
    }

    return this.apiService
      .post<BackendPresenceDto>(`/reunions/${reunionId}/emargement-qr/valider`, {
        token: token.trim(),
      })
      .pipe(
        map((res) => {
          appliquerPresenceLocale();
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
          return {
            succes: true,
            message: res?.message || 'Présence confirmée par QR Code !',
            heureArrivee: heureStr,
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de valider cet émargement par QR Code.',
          })
        )
      );
  }

  // Enregistrer le rapport / procès-verbal du Secrétaire (brouillon ou clôture définitive)
  enregistrerRapportReunion(
    reunionId: string,
    texte: string,
    cloturer: boolean
  ): Observable<{ succes: boolean; message: string }> {
    const contenu = texte.trim();
    const nouveauStatut: StatutReunion | undefined = cloturer ? 'TERMINEE' : undefined;

    this.reunions.update((list) =>
      list.map((r) => {
        if (r.id !== reunionId) {
          return r;
        }
        return {
          ...r,
          compteRenduRedige: contenu,
          statut: nouveauStatut || r.statut,
          heureFin: cloturer ? new Date().toTimeString().substring(0, 5) : r.heureFin,
        };
      })
    );

    if (this.authService.estModeDemo()) {
      return of({
        succes: true,
        message: cloturer
          ? 'Séance clôturée et procès-verbal archivé (mode démo).'
          : 'Brouillon du rapport enregistré (mode démo).',
      });
    }

    const endpoint = cloturer
      ? `/reunions/${reunionId}/cloturer`
      : `/reunions/${reunionId}/compte-rendu`;

    return this.apiService.put<BackendReunionDto>(endpoint, { compteRendu: contenu }).pipe(
      map((res) => {
        const dto = res?.data;
        if (dto?.id) {
          this.reunions.update((list) =>
            list.map((r) =>
              r.id === reunionId
                ? {
                  ...r,
                  compteRenduRedige: dto.compteRendu ?? contenu,
                  statut: dto.statut || (cloturer ? 'TERMINEE' : r.statut),
                }
                : r
            )
          );
        }
        this.syncError.set(null);
        this.lastSyncedAt.set(new Date().toISOString());
        return {
          succes: true,
          message:
            res?.message ||
            (cloturer
              ? 'Séance clôturée et procès-verbal officiel archivé.'
              : 'Rapport du secrétaire sauvegardé.'),
        };
      }),
      catchError((err: Error) =>
        of({
          succes: false,
          message:
            err.message ||
            (cloturer
              ? 'Impossible de clôturer la séance.'
              : 'Impossible d’enregistrer le rapport du secrétaire.'),
        })
      )
    );
  }

  // Sauvegarder le compte-rendu de réunion (compatibilité)
  sauvegarderCompteRendu(reunionId: string, texte: string, cloturer: boolean): void {
    this.enregistrerRapportReunion(reunionId, texte, cloturer)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe();
  }

  readonly collectesEvenementielles = signal<CollecteEvenementielle[]>([]);

  chargerCollectesEvenementielles(groupeId: string): Observable<CollecteEvenementielle[]> {
    if (!groupeId || this.authService.estModeDemo()) {
      return of(this.collectesEvenementielles());
    }
    return this.apiService
      .get<BackendTypeCotisationDto[]>(`/cotisations/types/groupe/${groupeId}/actifs`)
      .pipe(
        map((res) => {
          const list = this.extraireListe<BackendTypeCotisationDto>(res);
          const events: CollecteEvenementielle[] = list
            .filter((t) => t.categorie === 'EVENEMENTIELLE' || t.estMontantLibre)
            .map((t) => ({
              id: t.id,
              groupeId: t.groupeId,
              libelle: t.libelle,
              description: t.description,
              evenementMotif: t.evenementMotif || 'SOLIDARITE',
              dateEvenement: t.dateEvenement,
              montantMinimumXaf: t.montantMinimum ? Number(t.montantMinimum) : undefined,
              estMontantLibre: Boolean(t.estMontantLibre ?? true),
            }));
          this.collectesEvenementielles.set(events);
          return events;
        }),
        catchError(() => of([]))
      );
  }

  creerCollecteEvenementielle(payload: {
    libelle: string;
    description?: string;
    evenementMotif: string;
    dateEvenement?: string;
    montantMinimumXaf?: number;
  }): Observable<{ succes: boolean; message: string }> {
    const groupeId = this.groupeActif().id;
    if (!groupeId) {
      return of({ succes: false, message: 'Aucun groupe actif sélectionné.' });
    }

    if (this.authService.estModeDemo()) {
      const nouvelle: CollecteEvenementielle = {
        id: 'evt-' + Date.now(),
        groupeId,
        libelle: payload.libelle.trim(),
        description: payload.description?.trim(),
        evenementMotif: payload.evenementMotif,
        dateEvenement: payload.dateEvenement,
        montantMinimumXaf: payload.montantMinimumXaf,
        estMontantLibre: true,
      };
      this.collectesEvenementielles.update((list) => [nouvelle, ...list]);
      return of({ succes: true, message: 'Collecte événementielle créée (mode démo).' });
    }

    return this.apiService
      .post<BackendTypeCotisationDto>('/cotisations/types', {
        groupeId,
        libelle: payload.libelle.trim(),
        description: payload.description?.trim() || null,
        categorie: 'EVENEMENTIELLE',
        montant: 0,
        estRotatif: false,
        estObligatoire: false,
        estMontantLibre: true,
        evenementMotif: payload.evenementMotif,
        dateEvenement: payload.dateEvenement || null,
        montantMinimum: payload.montantMinimumXaf && payload.montantMinimumXaf > 0 ? payload.montantMinimumXaf : null,
      })
      .pipe(
        map((res) => {
          const t = res.data;
          if (t) {
            this.collectesEvenementielles.update((list) => [
              {
                id: t.id,
                groupeId: t.groupeId,
                libelle: t.libelle,
                description: t.description,
                evenementMotif: t.evenementMotif || payload.evenementMotif,
                dateEvenement: t.dateEvenement || payload.dateEvenement,
                montantMinimumXaf: t.montantMinimum ? Number(t.montantMinimum) : payload.montantMinimumXaf,
                estMontantLibre: true,
              },
              ...list,
            ]);
          }
          return { succes: true, message: res.message || 'Collecte événementielle créée avec succès.' };
        }),
        catchError((err: Error) =>
          of({ succes: false, message: err.message || 'Impossible de créer la collecte événementielle.' })
        )
      );
  }

  contribuerEvenementielle(payload: {
    typeCotisationId: string;
    montantLibreXaf: number;
  }): Observable<{ succes: boolean; message: string }> {
    const groupeId = this.groupeActif().id;
    const utilisateur = this.authService.utilisateur();
    if (!groupeId) {
      return of({ succes: false, message: 'Aucun groupe actif sélectionné.' });
    }

    const montant = Math.round(payload.montantLibreXaf);
    if (montant <= 0) {
      return of({ succes: false, message: 'Veuillez saisir un montant strictement positif en XAF.' });
    }

    if (this.authService.estModeDemo()) {
      const nouvelle: Cotisation = {
        id: 'cot-evt-' + Date.now(),
        groupeId,
        sessionId: this.sessionActive()?.id || 'ses-1',
        membreId: utilisateur.id,
        membreNom: `${utilisateur.prenom} ${utilisateur.nom}`.trim(),
        typeCotisation: 'EVENEMENTIELLE',
        montantAttenduXaf: montant,
        montantPayeXaf: 0,
        dateEcheance: new Date().toISOString().substring(0, 10),
        statut: 'EN_ATTENTE',
      };
      this.cotisations.update((list) => [nouvelle, ...list]);
      return of({ succes: true, message: `Contribution libre de ${montant.toLocaleString('fr-FR')} XAF enregistrée (mode démo).` });
    }

    return this.apiService
      .post<BackendCotisationDto>('/cotisations/evenementielle/contribuer', {
        groupeId,
        typeCotisationId: payload.typeCotisationId,
        membreId: utilisateur.id || null,
        reunionId: this.prochaineReunion()?.id || null,
        montantLibre: montant,
      })
      .pipe(
        map((res) => {
          const c = res.data;
          if (c) {
            this.cotisations.update((list) => [
              {
                id: c.id,
                groupeId: c.groupeId,
                sessionId: this.sessionActive()?.id || '',
                reunionId: c.reunionId,
                membreId: c.membreId,
                membreNom: this.nomCompletMembre(c.membreId),
                typeCotisation: 'EVENEMENTIELLE',
                montantAttenduXaf: Number(c.montantDu ?? montant),
                montantPayeXaf: Number(c.montantPaye ?? 0),
                dateEcheance: c.dateLimitePaiement || new Date().toISOString().substring(0, 10),
                statut: 'EN_ATTENTE',
              },
              ...list,
            ]);
          }
          return { succes: true, message: res.message || 'Contribution libre enregistrée avec succès.' };
        }),
        catchError((err: Error) =>
          of({ succes: false, message: err.message || "Impossible d'enregistrer votre contribution libre." })
        )
      );
  }

  genererCotisationsSeance(reunionId?: string): Observable<{ succes: boolean; message: string }> {
    const groupeId = this.groupeActif().id;
    const cibleReunionId = reunionId || this.prochaineReunion()?.id || this.reunions()[0]?.id;
    if (!groupeId || !cibleReunionId) {
      return of({ succes: false, message: 'Aucune réunion active trouvée pour générer les cotisations.' });
    }

    if (this.authService.estModeDemo()) {
      return of({ succes: true, message: 'Cotisations obligatoires de la séance déjà à jour (mode démo).' });
    }

    return this.apiService
      .post<BackendCotisationDto[]>(
        `/cotisations/reunion/${cibleReunionId}/generer-auto?groupeId=${encodeURIComponent(groupeId)}`,
        {}
      )
      .pipe(
        map((res) => {
          const creees = this.extraireListe<BackendCotisationDto>(res);
          if (creees.length > 0) {
            this.chargerDonneesGroupe(groupeId);
          }
          return {
            succes: true,
            message: res.message || `${creees.length} cotisation(s) générée(s) pour la séance.`,
          };
        }),
        catchError((err: Error) =>
          of({ succes: false, message: err.message || 'Impossible de générer les cotisations de séance.' })
        )
      );
  }

  // Décaisser le pot au bénéficiaire du tour avec 2FA OTP & frais de gestion (F-10, F-23b)
  decaisserPot(
    tourPotId: string,
    mode: string,
    options?: { fraisGestionXaf?: number; codeOtp2fa?: string }
  ): Observable<{ succes: boolean; message: string }> {
    const tour = this.toursPot().find((t) => t.id === tourPotId);
    const frais = Math.max(0, Math.round(options?.fraisGestionXaf ?? 0));
    const montantTotal = tour?.montantTheoriqueXaf ?? 0;
    const montantNet = Math.max(0, montantTotal - frais);

    if (this.authService.estModeDemo()) {
      this.toursPot.update((list) =>
        list.map((t) =>
          t.id === tourPotId
            ? {
              ...t,
              statut: 'VERSE',
              fraisGestionXaf: frais,
              montantReelVerseXaf: montantNet,
              dateVersementEffective: new Date().toISOString().substring(0, 10),
              modeVersement: mode,
            }
            : t
        )
      );
      return of({ succes: true, message: 'Décaissement simulé (mode démo) enregistré.' });
    }

    return this.apiService
      .put<BackendPotSessionDto>(`/cotisations/pots/${tourPotId}/decaisser`, {
        modeVersement: this.normaliserModeVersement(mode),
        referencePaiement: `POT-${Date.now()}`,
        montantNet,
        fraisGestion: frais,
        codeOtp2fa: options?.codeOtp2fa?.trim() || null,
      })
      .pipe(
        map((res) => {
          const updated = res.data;
          this.toursPot.update((list) =>
            list.map((t, idx) =>
              t.id === tourPotId
                ? updated
                  ? this.mapperBackendPot(updated, idx)
                  : {
                    ...t,
                    statut: 'VERSE',
                    fraisGestionXaf: frais,
                    montantReelVerseXaf: montantNet,
                    dateVersementEffective: new Date().toISOString().substring(0, 10),
                    modeVersement: mode,
                  }
                : t
            )
          );
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
          return { succes: true, message: res.message || 'Décaissement du pot validé avec 2FA.' };
        }),
        catchError((err: Error) => {
          this.syncError.set(err.message);
          return of({ succes: false, message: err.message || 'Échec du décaissement du pot.' });
        })
      );
  }

  // Confirmer l'accusé de réception d'un pot par le bénéficiaire (F-10)
  confirmerReceptionPot(
    tourPotId: string,
    commentaire = 'Fonds bien reçus'
  ): Observable<{ succes: boolean; message: string }> {
    if (this.authService.estModeDemo()) {
      this.toursPot.update((list) =>
        list.map((t) =>
          t.id === tourPotId
            ? {
              ...t,
              accuseReceptionConfirme: true,
              dateAccuseReception: new Date().toISOString().substring(0, 10),
              commentaireReception: commentaire,
            }
            : t
        )
      );
      return of({ succes: true, message: 'Accusé de réception enregistré (mode démo).' });
    }

    return this.apiService
      .put<BackendPotSessionDto>(`/cotisations/pots/${tourPotId}/accuse-reception`, { commentaire })
      .pipe(
        map((res) => {
          const updated = res.data;
          this.toursPot.update((list) =>
            list.map((t, idx) =>
              t.id === tourPotId
                ? updated
                  ? this.mapperBackendPot(updated, idx)
                  : {
                    ...t,
                    accuseReceptionConfirme: true,
                    dateAccuseReception: new Date().toISOString().substring(0, 10),
                    commentaireReception: commentaire,
                  }
                : t
            )
          );
          return { succes: true, message: res.message || 'Accusé de réception confirmé.' };
        }),
        catchError((err: Error) =>
          of({ succes: false, message: err.message || "Impossible de confirmer l'accusé de réception." })
        )
      );
  }

  // Tirage au sort cryptographique de l'ordre des tours planifiés (F-06)
  tirerAuSortTours(sessionId: string): Observable<{ succes: boolean; message: string }> {
    if (this.authService.estModeDemo()) {
      this.toursPot.update((list) => {
        const verrouilles = list.filter((t) => t.statut === 'VERSE');
        const planifies = list.filter((t) => t.statut !== 'VERSE');
        const melanges = [...planifies].sort(() => Math.random() - 0.5);
        const rangs = planifies.map((p) => p.numeroTour).sort((a, b) => a - b);
        const reordonnes = melanges.map((p, i) => ({
          ...p,
          numeroTour: rangs[i],
          modeOrdre: 'TIRAGE_AU_SORT',
        }));
        return [...verrouilles, ...reordonnes].sort((a, b) => a.numeroTour - b.numeroTour);
      });
      return of({ succes: true, message: 'Tirage au sort exécuté (mode démo).' });
    }

    return this.apiService
      .post<BackendPotSessionDto[]>(`/cotisations/pots/session/${sessionId}/tirage-au-sort`, {})
      .pipe(
        map((res) => {
          const list = this.extraireListe<BackendPotSessionDto>(res);
          if (list.length > 0) {
            this.toursPot.set(
              list
                .map((pot, idx) => this.mapperBackendPot(pot, idx))
                .sort((a, b) => a.numeroTour - b.numeroTour)
            );
          }
          return { succes: true, message: res.message || 'Tirage au sort cryptographique appliqué.' };
        }),
        catchError((err: Error) =>
          of({ succes: false, message: err.message || 'Impossible de lancer le tirage au sort.' })
        )
      );
  }

  // Échanger l'ordre de passage entre deux tours planifiés (F-06)
  echangerToursPot(
    potSessionIdA: string,
    potSessionIdB: string,
    motif = 'Accord mutuel'
  ): Observable<{ succes: boolean; message: string }> {
    if (this.authService.estModeDemo()) {
      const a = this.toursPot().find((t) => t.id === potSessionIdA);
      const b = this.toursPot().find((t) => t.id === potSessionIdB);
      if (!a || !b) {
        return of({ succes: false, message: 'Tours sélectionnés introuvables.' });
      }
      this.toursPot.update((list) =>
        list
          .map((t) => {
            if (t.id === potSessionIdA) return { ...t, numeroTour: b.numeroTour, modeOrdre: 'ECHANGE' };
            if (t.id === potSessionIdB) return { ...t, numeroTour: a.numeroTour, modeOrdre: 'ECHANGE' };
            return t;
          })
          .sort((x, y) => x.numeroTour - y.numeroTour)
      );
      return of({ succes: true, message: 'Échange de tours enregistré (mode démo).' });
    }

    return this.apiService
      .post<BackendPotSessionDto[]>(`/cotisations/pots/echanger`, {
        potSessionIdA,
        potSessionIdB,
        motif,
      })
      .pipe(
        map((res) => {
          const updated = this.extraireListe<BackendPotSessionDto>(res);
          if (updated.length > 0) {
            const byId = new Map(updated.map((p, idx) => [p.id, this.mapperBackendPot(p, idx)]));
            this.toursPot.update((list) =>
              list
                .map((t) => byId.get(t.id) ?? t)
                .sort((a, b) => a.numeroTour - b.numeroTour)
            );
          }
          return { succes: true, message: res.message || 'Échange de tours effectué avec succès.' };
        }),
        catchError((err: Error) =>
          of({ succes: false, message: err.message || "Impossible d'échanger ces deux tours." })
        )
      );
  }

  private mapperBackendPot(pot: BackendPotSessionDto, idx: number): TourPot {
    return {
      id: pot.id,
      groupeId: pot.groupeId,
      sessionId: pot.sessionTontineId || this.sessionActive()?.id || 'ses-1',
      reunionId: pot.reunionId,
      numeroTour: pot.ordrePassage ?? idx + 1,
      beneficiaireMembreId: pot.membreBeneficiaireId || '',
      beneficiaireNom: this.nomCompletMembre(pot.membreBeneficiaireId),
      montantTheoriqueXaf: Number(pot.montantTotal ?? 0),
      montantReelVerseXaf: Number(pot.montantNet ?? 0),
      fraisGestionXaf: Number(pot.fraisGestion ?? 0),
      dateAttribution: pot.dateAttribution ? pot.dateAttribution.substring(0, 10) : '',
      dateVersementEffective: pot.dateVersement ? pot.dateVersement.substring(0, 10) : undefined,
      statut: this.mapperStatutPot(pot.statut),
      modeVersement: pot.modeVersement,
      accuseReceptionConfirme: Boolean(pot.accuseReceptionConfirme),
      dateAccuseReception: pot.dateAccuseReception
        ? pot.dateAccuseReception.substring(0, 10)
        : undefined,
      commentaireReception: pot.commentaireReception,
      modeOrdre: pot.modeOrdre,
    };
  }

  /**
   * Calcule le solde net réel de la caisse du groupe :
   * Entrées (paiements validés + pénalités payées + remboursements de prêts)
   * moins Sorties (pots versés + prêts décaissés non annulés).
   */
  recalculerSoldesCaisse(
    groupeId: string,
    prets?: Array<{ montantPrincipalXaf?: number; montantRembourseXaf?: number; statut?: string }>
  ): void {
    const paiementsGroupe = this.paiements().filter(
      (p) => p.groupeId === groupeId && p.statut === 'VALIDE'
    );
    const penalitesPayees = this.penalites()
      .filter((p) => p.groupeId === groupeId && p.statut === 'PAYEE')
      .reduce((acc, p) => acc + p.montantXaf, 0);
    const potsVerses = this.toursPot().filter(
      (t) => t.groupeId === groupeId && t.statut === 'VERSE'
    );

    const entreesCashPaiements = paiementsGroupe
      .filter((p) => p.modePaiement === 'CASH')
      .reduce((acc, p) => acc + p.montantXaf, 0);
    const entreesMoMoPaiements = paiementsGroupe
      .filter((p) => p.modePaiement !== 'CASH')
      .reduce((acc, p) => acc + p.montantXaf, 0);

    const sortiesCashPots = potsVerses
      .filter((t) => !t.modeVersement || t.modeVersement === 'CASH')
      .reduce((acc, t) => acc + (t.montantReelVerseXaf || t.montantTheoriqueXaf || 0), 0);
    const sortiesMoMoPots = potsVerses
      .filter((t) => Boolean(t.modeVersement) && t.modeVersement !== 'CASH')
      .reduce((acc, t) => acc + (t.montantReelVerseXaf || t.montantTheoriqueXaf || 0), 0);

    const pretsActifsOuSoldes = (prets ?? []).filter((p) => p.statut !== 'ANNULE');
    const sortiesCashPrets = pretsActifsOuSoldes.reduce(
      (acc, p) => acc + Number(p.montantPrincipalXaf ?? 0),
      0
    );
    const entreesCashPrets = pretsActifsOuSoldes.reduce(
      (acc, p) => acc + Number(p.montantRembourseXaf ?? 0),
      0
    );

    const soldeCash = Math.max(
      0,
      Math.round(entreesCashPaiements + penalitesPayees + entreesCashPrets - sortiesCashPots - sortiesCashPrets)
    );
    const soldeMoMo = Math.max(0, Math.round(entreesMoMoPaiements - sortiesMoMoPots));

    this.groupes.update((list) =>
      list.map((g) =>
        g.id === groupeId
          ? {
            ...g,
            soldeCaisseCashXaf: soldeCash,
            soldeCaisseMobileMoneyXaf: soldeMoMo,
          }
          : g
      )
    );
  }

  // Créer un nouveau groupe (avec multi-caisses Pot/Secours/Réserve, logo, statuts, règlement et UUID serveur réel)
  creerGroupe(data: {
    nom: string;
    description: string;
    typeSiege: TypeSiege;
    adresseSiegeFixe?: string;
    frequenceReunion: FrequenceReunion;
    nombreMembresMax: number;
    montantPotTourXaf: number;
    montantSecoursXaf?: number;
    montantReserveXaf?: number;
    approbationManuelle?: boolean;
    logoFichier?: File | null;
    logoPreviewUrl?: string;
    statutsTexte?: string;
    reglementInterieur?: string;
    statutsPdfFichier?: File | null;
    reglementPdfFichier?: File | null;
  }): Observable<{ succes: boolean; groupeId?: string; message?: string }> {
    const createur = this.authService.utilisateur();
    const cleanStatuts = data.statutsTexte?.trim() || undefined;
    const cleanReglement = data.reglementInterieur?.trim() || undefined;
    const today = new Date().toISOString().substring(0, 10);

    if (this.authService.estModeDemo()) {
      const demoId = 'grp-' + Date.now();
      const demoStatutsUrl =
        data.statutsPdfFichier && isPlatformBrowser(this.platformId)
          ? URL.createObjectURL(data.statutsPdfFichier)
          : undefined;
      const demoReglementUrl =
        data.reglementPdfFichier && isPlatformBrowser(this.platformId)
          ? URL.createObjectURL(data.reglementPdfFichier)
          : undefined;

      const nouveauGroupe: Groupe = {
        id: demoId,
        nom: data.nom,
        description: data.description,
        createurMembreId: createur.id,
        typeSiege: data.typeSiege,
        adresseSiegeFixe: data.adresseSiegeFixe,
        montantCotisationBaseXaf: data.montantPotTourXaf,
        frequenceReunion: data.frequenceReunion,
        devise: 'XAF',
        nombreMembresMax: data.nombreMembresMax,
        nombreMembresActuels: 1,
        statut: 'ACTIF',
        premierBureauElu: false,
        approbationManuelle: Boolean(data.approbationManuelle),
        logoUrl: data.logoPreviewUrl || undefined,
        statutsTexte: cleanStatuts,
        reglementInterieur: cleanReglement,
        statutsPdfUrl: demoStatutsUrl,
        reglementPdfUrl: demoReglementUrl,
        soldeCaisseCashXaf: 0,
        soldeCaisseMobileMoneyXaf: 0,
        dateCreation: today,
      };
      this.groupes.update((list) => [...list, nouveauGroupe]);
      this.membresGroupeActif.set([{ ...createur, role: 'CREATEUR', dateAdhesion: today }]);
      this.authService.session.update((s) => ({
        ...s,
        adhesions: [
          ...s.adhesions,
          {
            id: 'adh-' + Date.now(),
            groupeId: demoId,
            groupeNom: data.nom,
            membreId: createur.id,
            role: 'CREATEUR',
            statut: 'ACTIF',
            totalCotiseXaf: 0,
            totalPenalitesXaf: 0,
            aRecuPot: false,
            dateAdhesion: today,
          },
        ],
        groupeActifId: demoId,
      }));
      return of({ succes: true, groupeId: demoId });
    }

    return this.apiService
      .post<BackendGroupeDto>('/groupes', {
        nom: data.nom,
        description: data.description,
        createurMembreId: createur.id,
        typeSiege: data.typeSiege,
        adresseSiege: data.adresseSiegeFixe ?? null,
        montantCotisationPrincipale: data.montantPotTourXaf,
        frequenceReunion: data.frequenceReunion,
        nombreMembresMax: data.nombreMembresMax,
        reglementInterieur: cleanReglement ?? null,
        statutsTexte: cleanStatuts ?? null,
        approbationManuelle: Boolean(data.approbationManuelle),
      })
      .pipe(
        switchMap((res) => {
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
          const serverGroup = res?.data;
          const serverId = serverGroup?.id;
          if (!serverId) {
            return of({
              succes: false,
              message: res?.message || 'Réponse serveur invalide lors de la création de la tontine.',
            });
          }

          const groupeCree: Groupe = {
            id: serverId,
            nom: serverGroup.nom || data.nom,
            description: serverGroup.description || data.description,
            createurMembreId: serverGroup.createurMembreId || createur.id,
            typeSiege: serverGroup.typeSiege || data.typeSiege,
            adresseSiegeFixe: serverGroup.adresseSiege || data.adresseSiegeFixe,
            codeInvitation: serverGroup.codeInvitation,
            slug: serverGroup.slug,
            montantCotisationBaseXaf: serverGroup.montantCotisationPrincipale
              ? Number(serverGroup.montantCotisationPrincipale)
              : data.montantPotTourXaf,
            frequenceReunion: serverGroup.frequenceReunion || data.frequenceReunion,
            devise: 'XAF',
            nombreMembresMax: serverGroup.nombreMembresMax || data.nombreMembresMax,
            nombreMembresActuels: 1,
            statut: serverGroup.statut || 'ACTIF',
            premierBureauElu: false,
            approbationManuelle: Boolean(serverGroup.approbationManuelle ?? data.approbationManuelle),
            logoUrl: this.resoudreLogoUrl(serverGroup.logoUrl) || data.logoPreviewUrl || undefined,
            statutsTexte: serverGroup.statutsTexte || cleanStatuts,
            reglementInterieur: serverGroup.reglementInterieur || cleanReglement,
            soldeCaisseCashXaf: 0,
            soldeCaisseMobileMoneyXaf: 0,
            dateCreation: serverGroup.createdAt ? serverGroup.createdAt.substring(0, 10) : today,
          };

          this.groupes.update((list) => [...list, groupeCree]);
          this.membresGroupeActif.set([{ ...createur, role: 'CREATEUR', dateAdhesion: today }]);
          this.authService.session.update((s) => ({
            ...s,
            adhesions: [
              ...s.adhesions,
              {
                id: 'adh-' + Date.now(),
                groupeId: serverId,
                groupeNom: groupeCree.nom,
                membreId: createur.id,
                role: 'CREATEUR',
                statut: 'ACTIF',
                totalCotiseXaf: 0,
                totalPenalitesXaf: 0,
                aRecuPot: false,
                dateAdhesion: today,
              },
            ],
            groupeActifId: serverId,
          }));
          this.authService.setGroupeActif(serverId);

          // Initialisation automatique des multi-caisses (Pot Rotatif + Secours + Réserve) + pièces jointes
          const tachesPostCreation: Observable<unknown>[] = [
            this.apiService
              .post('/cotisations/types', {
                groupeId: serverId,
                libelle: 'Cotisation Pot Rotatif',
                description: 'Cotisation principale rotative attribuée à chaque séance',
                categorie: 'ROTATIVE_POT',
                montant: data.montantPotTourXaf,
                estRotatif: true,
                estObligatoire: true,
                estMontantLibre: false,
              })
              .pipe(catchError(() => of(null))),
          ];

          if ((data.montantSecoursXaf ?? 0) > 0) {
            tachesPostCreation.push(
              this.apiService
                .post('/cotisations/types', {
                  groupeId: serverId,
                  libelle: 'Caisse Secours & Décès',
                  description: "Caisse d'entraide et de solidarité en cas d'événement malheureux",
                  categorie: 'SECOURS_DECES',
                  montant: data.montantSecoursXaf,
                  estRotatif: false,
                  estObligatoire: true,
                  estMontantLibre: false,
                })
                .pipe(catchError(() => of(null)))
            );
          }

          if ((data.montantReserveXaf ?? 0) > 0) {
            tachesPostCreation.push(
              this.apiService
                .post('/cotisations/types', {
                  groupeId: serverId,
                  libelle: 'Caisse de Réserve / Épargne',
                  description: 'Épargne collective disponible pour les prêts et la Cassation',
                  categorie: 'CAISSE_RESERVE',
                  montant: data.montantReserveXaf,
                  estRotatif: false,
                  estObligatoire: true,
                  estMontantLibre: false,
                })
                .pipe(catchError(() => of(null)))
            );
          }

          if (data.logoFichier) {
            tachesPostCreation.push(
              this.televerserBlasonGroupe(serverId, data.logoFichier).pipe(catchError(() => of(null)))
            );
          }
          if (data.statutsPdfFichier) {
            tachesPostCreation.push(
              this.televerserDocumentGroupe(serverId, 'statuts', data.statutsPdfFichier).pipe(
                catchError(() => of(null))
              )
            );
          }
          if (data.reglementPdfFichier) {
            tachesPostCreation.push(
              this.televerserDocumentGroupe(serverId, 'reglement', data.reglementPdfFichier).pipe(
                catchError(() => of(null))
              )
            );
          }

          return forkJoin(tachesPostCreation).pipe(
            map(() => ({ succes: true, groupeId: serverId }))
          );
        }),
        catchError((err: Error) => {
          this.syncError.set(err.message);
          return of({
            succes: false,
            message: err.message || 'Impossible de créer la tontine. Vérifiez votre connexion.',
          });
        })
      );
  }

  // Modifier les paramètres d'un groupe existant (Président / Créateur)
  modifierGroupe(
    groupeId: string,
    payload: {
      nom: string;
      description: string;
      typeSiege: TypeSiege;
      adresseSiegeFixe?: string;
      frequenceReunion: FrequenceReunion;
      montantCotisationBaseXaf: number;
      nombreMembresMax: number;
      approbationManuelle: boolean;
    }
  ): Observable<{ succes: boolean; message: string }> {
    const actuel = this.groupes().find((g) => g.id === groupeId);
    const appliquerLocal = (server?: BackendGroupeDto) => {
      this.groupes.update((list) =>
        list.map((g) =>
          g.id === groupeId
            ? {
              ...g,
              nom: server?.nom ?? payload.nom.trim(),
              description: server?.description ?? payload.description.trim(),
              typeSiege: server?.typeSiege ?? payload.typeSiege,
              adresseSiegeFixe:
                payload.typeSiege === 'FIXE'
                  ? (server?.adresseSiege ?? payload.adresseSiegeFixe?.trim())
                  : undefined,
              frequenceReunion: server?.frequenceReunion ?? payload.frequenceReunion,
              montantCotisationBaseXaf: server?.montantCotisationPrincipale
                ? Number(server.montantCotisationPrincipale)
                : payload.montantCotisationBaseXaf,
              nombreMembresMax: server?.nombreMembresMax ?? payload.nombreMembresMax,
              approbationManuelle: Boolean(server?.approbationManuelle ?? payload.approbationManuelle),
            }
            : g
        )
      );
    };

    if (this.authService.estModeDemo()) {
      appliquerLocal();
      return of({ succes: true, message: 'Paramètres de la réunion mis à jour (mode démo).' });
    }

    return this.apiService
      .put<BackendGroupeDto>(`/groupes/${groupeId}`, {
        nom: payload.nom.trim(),
        description: payload.description.trim(),
        typeSiege: payload.typeSiege,
        adresseSiege: payload.typeSiege === 'FIXE' ? (payload.adresseSiegeFixe?.trim() || null) : null,
        montantCotisationPrincipale: payload.montantCotisationBaseXaf,
        frequenceReunion: payload.frequenceReunion,
        nombreMembresMax: payload.nombreMembresMax,
        reglementInterieur: actuel?.reglementInterieur ?? null,
        approbationManuelle: payload.approbationManuelle,
        statutsTexte: actuel?.statutsTexte ?? null,
      })
      .pipe(
        map((res) => {
          appliquerLocal(res?.data);
          return {
            succes: true,
            message: res?.message || 'Paramètres de la réunion mis à jour avec succès.',
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de modifier les paramètres de la réunion.',
          })
        )
      );
  }

  // Clôturer la session active pour pouvoir démarrer la session suivante
  cloturerSessionActive(
    groupeId: string,
    sessionId: string
  ): Observable<{ succes: boolean; message: string }> {
    const clearSession = () => {
      this.groupes.update((list) =>
        list.map((g) => (g.id === groupeId ? { ...g, sessionActive: undefined } : g))
      );
    };

    if (this.authService.estModeDemo()) {
      clearSession();
      return of({
        succes: true,
        message: 'Session clôturée. Vous pouvez maintenant démarrer la session suivante.',
      });
    }

    return this.apiService
      .put<BackendSessionDto>(`/groupes/sessions/${sessionId}/cloturer`, {})
      .pipe(
        map((res) => {
          clearSession();
          return {
            succes: true,
            message:
              res?.message ||
              'Session clôturée avec succès. Vous pouvez désormais lancer la session suivante.',
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de clôturer cette session.',
          })
        )
      );
  }

  // Élection du premier bureau (entraîne la rétrogradation automatique du créateur)
  elireBureau(
    groupeId: string,
    presidentId: string,
    tresorierId: string,
    secretaireId: string
  ): void {
    const pres = this.membres().find((m) => m.id === presidentId);
    const tres = this.membres().find((m) => m.id === tresorierId);
    const sec = this.membres().find((m) => m.id === secretaireId);

    const dateDebut = new Date().toISOString().substring(0, 10);
    const dateFinPrevue = new Date(Date.now() + 365 * 24 * 60 * 60 * 1000)
      .toISOString()
      .substring(0, 10);

    const nouveauMandat: MandatBureau = {
      id: 'man-' + Date.now(),
      groupeId,
      presidentMembreId: presidentId,
      presidentNom: pres ? `${pres.prenom} ${pres.nom}` : 'Président',
      tresorierMembreId: tresorierId,
      tresorierNom: tres ? `${tres.prenom} ${tres.nom}` : 'Trésorier',
      secretaireMembreId: secretaireId,
      secretaireNom: sec ? `${sec.prenom} ${sec.nom}` : 'Secrétaire',
      dateDebut,
      dateFinPrevue,
      estActif: true,
    };

    this.groupes.update((list) =>
      list.map((g) => {
        if (g.id === groupeId) {
          return {
            ...g,
            premierBureauElu: true,
            mandatActif: nouveauMandat,
            statut: 'ACTIF',
          };
        }
        return g;
      })
    );

    const uid = this.authService.utilisateur().id;
    let nouveauRolePourMoi: RoleMembre = 'MEMBRE';
    if (uid === presidentId) nouveauRolePourMoi = 'PRESIDENT';
    else if (uid === tresorierId) nouveauRolePourMoi = 'TRESORIER';
    else if (uid === secretaireId) nouveauRolePourMoi = 'SECRETAIRE';

    this.authService.changerRoleActifDansGroupe(groupeId, nouveauRolePourMoi);

    this.apiService
      .post<unknown>(`/groupes/${groupeId}/bureau/election`, {
        presidentMembreId: presidentId,
        tresorierMembreId: tresorierId,
        secretaireMembreId: secretaireId,
        dateDebut,
        dateFin: dateFinPrevue,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.syncError.set(null);
          this.lastSyncedAt.set(new Date().toISOString());
        },
        error: (err: Error) => {
          this.syncError.set(err.message);
        },
      });
  }

  private extraireListe<T>(response: { data?: T[] } | T[] | null | undefined): T[] {
    if (!response) {
      return [];
    }
    if (Array.isArray(response)) {
      return response;
    }
    return Array.isArray(response.data) ? response.data : [];
  }

  modifierRoleMembre(
    groupeId: string,
    membreId: string,
    nouveauRole: RoleMembre
  ): Observable<{ succes: boolean; message: string }> {
    if (this.authService.estModeDemo()) {
      this.membresGroupeActif.update((list) =>
        list.map((m) => (m.id === membreId ? { ...m, role: nouveauRole } : m))
      );
      return of({ succes: true, message: `Rôle mis à jour en ${nouveauRole} (mode démo).` });
    }

    return this.apiService
      .put<BackendGroupeMembreDto>(`/groupes/${groupeId}/membres/${membreId}/role`, {
        role: nouveauRole,
      })
      .pipe(
        map((res) => {
          const roleFinal = res.data?.role || nouveauRole;
          this.membresGroupeActif.update((list) =>
            list.map((m) => (m.id === membreId ? { ...m, role: roleFinal } : m))
          );
          if (this.authService.utilisateur().id === membreId) {
            this.authService.changerRoleActifDansGroupe(groupeId, roleFinal);
          }
          return {
            succes: true,
            message: res.message || `Rôle mis à jour avec succès (${roleFinal}).`,
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de modifier le rôle de ce membre.',
          })
        )
      );
  }

  retirerMembreDuGroupe(
    groupeId: string,
    membreId: string
  ): Observable<{ succes: boolean; message: string }> {
    if (this.authService.estModeDemo()) {
      this.membresGroupeActif.update((list) => list.filter((m) => m.id !== membreId));
      return of({ succes: true, message: 'Membre retiré du groupe (mode démo).' });
    }

    return this.apiService
      .delete<void>(`/groupes/${groupeId}/membres/${membreId}`)
      .pipe(
        map((res) => {
          this.membresGroupeActif.update((list) => list.filter((m) => m.id !== membreId));
          const nouvelEffectif = this.membresGroupeActif().length;
          this.groupes.update((list) =>
            list.map((g) =>
              g.id === groupeId ? { ...g, nombreMembresActuels: nouvelEffectif } : g
            )
          );
          return {
            succes: true,
            message: res.message || 'Membre retiré de la tontine avec succès.',
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de retirer ce membre de la tontine.',
          })
        )
      );
  }

  private enrichirProfilsMembresGroupe(
    groupeId: string,
    membresInitiaux: MembreGroupeItem[]
  ): void {
    if (this.authService.estModeDemo() || membresInitiaux.length === 0) {
      return;
    }

    const ids = Array.from(new Set(membresInitiaux.map((m) => m.id).filter(Boolean)));
    if (ids.length === 0) {
      return;
    }

    interface BackendUtilisateurBatchDto {
      id: string;
      telephone?: string | null;
      email?: string | null;
      nom?: string | null;
      prenom?: string | null;
      photoUrl?: string | null;
      ville?: string | null;
      pays?: string | null;
      statut?: string | null;
    }

    this.apiService
      .post<BackendUtilisateurBatchDto[]>('/auth/utilisateurs/batch', ids)
      .pipe(
        catchError(() => of(null)),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe((res) => {
        const profils = this.extraireListe<BackendUtilisateurBatchDto>(res);
        if (profils.length === 0) {
          return;
        }

        const profilMap = new Map(profils.map((p) => [p.id, p]));

        this.membresGroupeActif.update((list) =>
          list.map((item) => {
            const p = profilMap.get(item.id);
            if (!p) {
              return item;
            }
            return {
              ...item,
              nom: p.nom?.trim() || item.nom,
              prenom: p.prenom?.trim() || item.prenom,
              email: p.email?.trim() || item.email,
              telephone: p.telephone?.trim() || item.telephone,
              avatarUrl: p.photoUrl?.trim() || item.avatarUrl,
              ville: p.ville?.trim() || item.ville,
              pays: p.pays?.trim() || item.pays,
              estVerifieKyc: p.statut === 'ACTIF' || item.estVerifieKyc,
            };
          })
        );

        // Mettre également à jour l'annuaire local et les noms du mandat actif
        this.membres.update((annuaire) => {
          const byId = new Map(annuaire.map((m) => [m.id, m]));
          for (const p of profils) {
            const existant = byId.get(p.id);
            byId.set(p.id, {
              id: p.id,
              authUtilisateurId: p.id,
              nom: p.nom?.trim() || existant?.nom || 'Membre',
              prenom: p.prenom?.trim() || existant?.prenom || '',
              telephone: p.telephone?.trim() || existant?.telephone || '',
              email: p.email?.trim() || existant?.email || '',
              avatarUrl: p.photoUrl?.trim() || existant?.avatarUrl || DEFAULT_AVATAR,
              ville: p.ville?.trim() || existant?.ville || '',
              pays: p.pays?.trim() || existant?.pays || 'Cameroun',
              dateInscription: existant?.dateInscription || '',
              estVerifieKyc: p.statut === 'ACTIF' || existant?.estVerifieKyc || false,
            });
          }
          return Array.from(byId.values());
        });

        this.groupes.update((list) =>
          list.map((g) => {
            if (g.id !== groupeId || !g.mandatActif) {
              return g;
            }
            const m = g.mandatActif;
            const resolve = (id: string, fallback: string): string => {
              const p = profilMap.get(id);
              if (!p) {
                return fallback;
              }
              const full = `${p.prenom || ''} ${p.nom || ''}`.trim();
              return full || fallback;
            };
            return {
              ...g,
              mandatActif: {
                ...m,
                presidentNom: resolve(m.presidentMembreId, m.presidentNom),
                tresorierNom: resolve(m.tresorierMembreId, m.tresorierNom),
                secretaireNom: resolve(m.secretaireMembreId, m.secretaireNom),
              },
            };
          })
        );
      });
  }

  private nomCompletMembre(membreId?: string): string {
    if (!membreId) {
      return 'Membre';
    }
    const found = this.membres().find((m) => m.id === membreId);
    return found ? `${found.prenom} ${found.nom}` : 'Membre';
  }

  private formaterDateHeure(iso?: string): string {
    if (!iso) {
      return new Date().toISOString().replace('T', ' ').substring(0, 16);
    }
    return iso.replace('T', ' ').substring(0, 16);
  }

  private mapperStatutPot(statut?: string): StatutPot {
    switch (statut) {
      case 'DECAISSE':
      case 'VERSE':
        return 'VERSE';
      case 'ATTRIBUE':
      case 'PRET_POUR_VERSEMENT':
        return 'PRET_POUR_VERSEMENT';
      case 'ANNULE':
      case 'REPORTE':
        return 'REPORTE';
      case 'PLANIFIE':
      case 'A_VENIR':
      default:
        return 'A_VENIR';
    }
  }

  private normaliserModeVersement(mode: string): 'CASH' | 'MTN_MOMO' | 'ORANGE_MONEY' | 'VIREMENT' {
    const upper = mode.toUpperCase();
    if (upper.includes('MTN') || upper.includes('MOMO')) {
      return 'MTN_MOMO';
    }
    if (upper.includes('ORANGE')) {
      return 'ORANGE_MONEY';
    }
    if (upper.includes('VIREMENT')) {
      return 'VIREMENT';
    }
    return 'CASH';
  }
}
