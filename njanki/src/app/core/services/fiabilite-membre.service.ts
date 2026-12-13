import { Injectable } from '@angular/core';
import { Cotisation } from '@shared/models/cotisation.model';
import { Penalite } from '@shared/models/penalite.model';
import { Reunion } from '@shared/models/reunion.model';
import { PretCaisseItem } from './njangi-v2.service';

export type NiveauFiabilite = 'EXEMPLAIRE' | 'FIABLE' | 'VIGILANCE' | 'RISQUE';
export type AvisOctroiPret = 'RECOMMANDE' | 'AVEC_GARANT' | 'DECONSEILLE';

export interface BadgeFiabilite {
  code: string;
  icone: string;
  libelleFr: string;
  libelleEn: string;
  ton: 'emerald' | 'sky' | 'amber' | 'violet';
}

export interface ScoreFiabiliteMembre {
  membreId: string;
  score: number; // 0 à 100
  niveau: NiveauFiabilite;
  libelleFr: string;
  libelleEn: string;
  // Décomposition transparente sur 4 piliers
  scorePonctualite: number; // /45
  scoreAssiduite: number; // /25
  scoreDiscipline: number; // /15
  scoreCredits: number; // /15
  // Métriques factuelles
  tauxPonctualitePct: number;
  tauxAssiduitePct: number;
  serieCotisationsAJour: number;
  nbCotisationsTotal: number;
  nbCotisationsPayees: number;
  nbCotisationsEnRetard: number;
  nbPenalitesImpayees: number;
  resteDuCotisationsXaf: number;
  resteDuPenalitesXaf: number;
  resteDuTotalXaf: number;
  nbPretsRembourses: number;
  nbPretsActifs: number;
  nbPretsEnRetard: number;
  nbProcurationsValides: number;
  // Gamification & aide à la décision
  badges: BadgeFiabilite[];
  avisPret: AvisOctroiPret;
  avisPretFr: string;
  avisPretEn: string;
  conseilFr: string;
  conseilEn: string;
}

export interface DonneesFiabiliteGroupe {
  cotisations: readonly Cotisation[];
  penalites: readonly Penalite[];
  reunions: readonly Reunion[];
  prets?: readonly PretCaisseItem[];
}

@Injectable({
  providedIn: 'root',
})
export class FiabiliteMembreService {
  /**
   * Calcule l'Indice Njangi (0 à 100) d'un membre dans une tontine donnée
   * à partir de 4 piliers factuels : Ponctualité (/45), Assiduité (/25),
   * Discipline/Amendes (/15) et Crédits/Prêts (/15).
   */
  calculerScoreMembre(
    membreId: string,
    donnees: DonneesFiabiliteGroupe
  ): ScoreFiabiliteMembre {
    const cotisationsMembre = donnees.cotisations.filter((c) => c.membreId === membreId);
    const penalitesMembre = donnees.penalites.filter(
      (p) => p.membreId === membreId && p.statut !== 'ANNULEE'
    );
    const pretsMembre = (donnees.prets ?? []).filter(
      (p) => p.emprunteurId === membreId && p.statut !== 'ANNULE'
    );

    // -----------------------------------------------------------------------
    // PILIER 1 : Ponctualité des cotisations (/45)
    // -----------------------------------------------------------------------
    const nbCotisationsTotal = cotisationsMembre.length;
    const nbCotisationsPayees = cotisationsMembre.filter((c) => c.statut === 'PAYE').length;
    const nbCotisationsEnRetard = cotisationsMembre.filter(
      (c) => c.statut === 'EN_RETARD' || c.statut === 'PENALISE'
    ).length;

    const resteDuCotisationsXaf = cotisationsMembre
      .filter((c) => c.statut !== 'PAYE')
      .reduce((sum, c) => sum + Math.max(0, c.montantAttenduXaf - c.montantPayeXaf), 0);

    let scorePonctualite = 40; // Neutre bienveillant si aucune échéance encore générée
    let tauxPonctualitePct = 100;
    if (nbCotisationsTotal > 0) {
      const totalPointsCotis = cotisationsMembre.reduce((acc, c) => {
        if (c.statut === 'PAYE') return acc + 1;
        if (c.statut === 'EN_ATTENTE') return acc + 0.7; // Échéance pas encore en retard
        if (c.statut === 'PARTIEL') return acc + 0.5;
        return acc; // EN_RETARD ou PENALISE = 0
      }, 0);
      const ratio = totalPointsCotis / nbCotisationsTotal;
      tauxPonctualitePct = Math.round(ratio * 100);
      const malusRetards = Math.min(12, nbCotisationsEnRetard * 4);
      scorePonctualite = this.borner(Math.round(ratio * 45) - malusRetards, 0, 45);
    }

    // Série chronologique de cotisations PAYE consécutives (de la plus récente à la plus ancienne)
    const cotisationsTriees = [...cotisationsMembre].sort((a, b) =>
      (b.dateEcheance || '').localeCompare(a.dateEcheance || '')
    );
    let serieCotisationsAJour = 0;
    for (const c of cotisationsTriees) {
      if (c.statut === 'PAYE') {
        serieCotisationsAJour++;
      } else if (c.statut !== 'EN_ATTENTE') {
        break;
      }
    }

    // -----------------------------------------------------------------------
    // PILIER 2 : Assiduité aux réunions (/25) — valorise aussi la procuration Diaspora
    // -----------------------------------------------------------------------
    const presencesMembre = donnees.reunions
      .flatMap((r) => r.presences || [])
      .filter((p) => p.membreId === membreId);

    const nbProcurationsValides = presencesMembre.filter(
      (p) => Boolean(p.procuration) && Boolean(p.mandataireId)
    ).length;

    let scoreAssiduite = 22; // Neutre bienveillant si aucune séance émargée
    let tauxAssiduitePct = 100;
    if (presencesMembre.length > 0) {
      const pointsPresence = presencesMembre.reduce((acc, p) => {
        if (p.statut === 'PRESENT') return acc + 1;
        if (p.procuration && p.mandataireId) return acc + 0.9; // Représentation Diaspora valide
        if (p.statut === 'RETARD' || p.statut === 'EXCUSE' || p.statut === 'ABSENT_JUSTIFIE') {
          return acc + 0.6;
        }
        return acc; // ABSENT_NON_JUSTIFIE
      }, 0);
      const ratioPresence = pointsPresence / presencesMembre.length;
      tauxAssiduitePct = Math.round(ratioPresence * 100);
      scoreAssiduite = this.borner(Math.round(ratioPresence * 25), 0, 25);
    }

    // -----------------------------------------------------------------------
    // PILIER 3 : Discipline & Amendes (/15)
    // -----------------------------------------------------------------------
    const penalitesImpayees = penalitesMembre.filter((p) => p.statut === 'EN_ATTENTE');
    const penalitesPayees = penalitesMembre.filter((p) => p.statut === 'PAYEE');
    const nbPenalitesImpayees = penalitesImpayees.length;
    const resteDuPenalitesXaf = penalitesImpayees.reduce((sum, p) => sum + p.montantXaf, 0);

    const malusPenalitesImpayees = nbPenalitesImpayees * 5;
    const malusPenalitesHistorique = Math.min(6, penalitesPayees.length * 2);
    const scoreDiscipline = this.borner(
      15 - malusPenalitesImpayees - malusPenalitesHistorique,
      0,
      15
    );

    // -----------------------------------------------------------------------
    // PILIER 4 : Fiabilité Crédits / Prêts sur caisse (/15)
    // -----------------------------------------------------------------------
    const nbPretsRembourses = pretsMembre.filter((p) => p.statut === 'REMBOURSE').length;
    const nbPretsActifs = pretsMembre.filter((p) => p.statut === 'ACTIF').length;
    const nbPretsEnRetard = pretsMembre.filter((p) => p.statut === 'EN_RETARD').length;

    let scoreCredits = 13; // Base neutre positive
    if (nbPretsRembourses > 0) {
      scoreCredits += Math.min(2, nbPretsRembourses * 2);
    }
    if (nbPretsEnRetard > 0) {
      scoreCredits -= nbPretsEnRetard * 8;
    }
    scoreCredits = this.borner(scoreCredits, 0, 15);

    // -----------------------------------------------------------------------
    // SCORE FINAL, NIVEAU, BADGES & AVIS PRÊT
    // -----------------------------------------------------------------------
    const score = this.borner(
      scorePonctualite + scoreAssiduite + scoreDiscipline + scoreCredits,
      0,
      100
    );
    const resteDuTotalXaf = resteDuCotisationsXaf + resteDuPenalitesXaf;

    const { niveau, libelleFr, libelleEn } = this.determinerNiveau(score);
    const badges = this.construireBadges({
      score,
      serieCotisationsAJour,
      nbCotisationsPayees,
      resteDuTotalXaf,
      tauxAssiduitePct,
      nbPresences: presencesMembre.length,
      nbPretsRembourses,
      nbPretsEnRetard,
      nbProcurationsValides,
    });

    const { avisPret, avisPretFr, avisPretEn } = this.determinerAvisPret(
      score,
      resteDuTotalXaf,
      nbPretsEnRetard,
      nbPenalitesImpayees
    );

    const { conseilFr, conseilEn } = this.construireConseil(
      score,
      resteDuCotisationsXaf,
      nbPenalitesImpayees,
      nbPretsEnRetard,
      tauxAssiduitePct
    );

    return {
      membreId,
      score,
      niveau,
      libelleFr,
      libelleEn,
      scorePonctualite,
      scoreAssiduite,
      scoreDiscipline,
      scoreCredits,
      tauxPonctualitePct,
      tauxAssiduitePct,
      serieCotisationsAJour,
      nbCotisationsTotal,
      nbCotisationsPayees,
      nbCotisationsEnRetard,
      nbPenalitesImpayees,
      resteDuCotisationsXaf,
      resteDuPenalitesXaf,
      resteDuTotalXaf,
      nbPretsRembourses,
      nbPretsActifs,
      nbPretsEnRetard,
      nbProcurationsValides,
      badges,
      avisPret,
      avisPretFr,
      avisPretEn,
      conseilFr,
      conseilEn,
    };
  }

  calculerScoresMap(
    membreIds: readonly string[],
    donnees: DonneesFiabiliteGroupe
  ): Record<string, ScoreFiabiliteMembre> {
    const res: Record<string, ScoreFiabiliteMembre> = {};
    for (const id of membreIds) {
      res[id] = this.calculerScoreMembre(id, donnees);
    }
    return res;
  }

  calculerMoyenneGroupe(scores: readonly ScoreFiabiliteMembre[]): number {
    if (scores.length === 0) {
      return 0;
    }
    const total = scores.reduce((sum, s) => sum + s.score, 0);
    return Math.round(total / scores.length);
  }

  private determinerNiveau(score: number): {
    niveau: NiveauFiabilite;
    libelleFr: string;
    libelleEn: string;
  } {
    if (score >= 85) {
      return { niveau: 'EXEMPLAIRE', libelleFr: 'Membre Exemplaire', libelleEn: 'Exemplary Member' };
    }
    if (score >= 70) {
      return { niveau: 'FIABLE', libelleFr: 'Membre Fiable', libelleEn: 'Reliable Member' };
    }
    if (score >= 50) {
      return { niveau: 'VIGILANCE', libelleFr: 'À surveiller', libelleEn: 'Watchlist' };
    }
    return { niveau: 'RISQUE', libelleFr: 'Risque impayé', libelleEn: 'High Risk' };
  }

  private construireBadges(params: {
    score: number;
    serieCotisationsAJour: number;
    nbCotisationsPayees: number;
    resteDuTotalXaf: number;
    tauxAssiduitePct: number;
    nbPresences: number;
    nbPretsRembourses: number;
    nbPretsEnRetard: number;
    nbProcurationsValides: number;
  }): BadgeFiabilite[] {
    const badges: BadgeFiabilite[] = [];

    if (params.score >= 90) {
      badges.push({
        code: 'PILIER_TONTINE',
        icone: '🏅',
        libelleFr: 'Pilier de la Tontine',
        libelleEn: 'Tontine Pillar',
        ton: 'emerald',
      });
    }
    if (params.serieCotisationsAJour >= 2) {
      badges.push({
        code: 'SERIE_PONCTUALITE',
        icone: '🔥',
        libelleFr: `Série ${params.serieCotisationsAJour} cotisations à jour`,
        libelleEn: `${params.serieCotisationsAJour}-streak on time`,
        ton: 'amber',
      });
    }
    if (params.nbCotisationsPayees > 0 && params.resteDuTotalXaf === 0) {
      badges.push({
        code: 'ZERO_IMPAYE',
        icone: '💎',
        libelleFr: 'Zéro impayé',
        libelleEn: 'Zero arrears',
        ton: 'emerald',
      });
    }
    if (params.nbPresences >= 2 && params.tauxAssiduitePct >= 85) {
      badges.push({
        code: 'ASSIDU',
        icone: '🤝',
        libelleFr: 'Assidu en séance',
        libelleEn: 'Consistent attendance',
        ton: 'sky',
      });
    }
    if (params.nbPretsRembourses >= 1 && params.nbPretsEnRetard === 0) {
      badges.push({
        code: 'BON_EMPRUNTEUR',
        icone: '🏦',
        libelleFr: 'Emprunteur de confiance',
        libelleEn: 'Trusted borrower',
        ton: 'emerald',
      });
    }
    if (params.nbProcurationsValides >= 1) {
      badges.push({
        code: 'DIASPORA_ACTIF',
        icone: '🌍',
        libelleFr: 'Représenté par procuration',
        libelleEn: 'Active via proxy',
        ton: 'violet',
      });
    }

    return badges;
  }

  private determinerAvisPret(
    score: number,
    resteDuTotalXaf: number,
    nbPretsEnRetard: number,
    nbPenalitesImpayees: number
  ): { avisPret: AvisOctroiPret; avisPretFr: string; avisPretEn: string } {
    if (nbPretsEnRetard > 0 || score < 55) {
      return {
        avisPret: 'DECONSEILLE',
        avisPretFr: 'Vigilance élevée : retards ou impayés en cours, régularisation préalable conseillée.',
        avisPretEn: 'High caution: ongoing arrears or overdue loans; clearance recommended first.',
      };
    }
    if (score >= 80 && resteDuTotalXaf === 0 && nbPenalitesImpayees === 0) {
      return {
        avisPret: 'RECOMMANDE',
        avisPretFr: 'Profil très fiable (zéro impayé) : octroi de prêt recommandé.',
        avisPretEn: 'Highly reliable profile (zero arrears): loan approval recommended.',
      };
    }
    return {
      avisPret: 'AVEC_GARANT',
      avisPretFr: 'Profil éligible : désignation d’un membre garant / avaliste recommandée.',
      avisPretEn: 'Eligible profile: naming a guarantor / co-signer is recommended.',
    };
  }

  private construireConseil(
    score: number,
    resteDuCotisationsXaf: number,
    nbPenalitesImpayees: number,
    nbPretsEnRetard: number,
    tauxAssiduitePct: number
  ): { conseilFr: string; conseilEn: string } {
    if (nbPretsEnRetard > 0) {
      return {
        conseilFr: 'Soldez votre échéance de prêt en retard pour récupérer immédiatement jusqu’à +8 points.',
        conseilEn: 'Clear your overdue loan installment to immediately regain up to +8 points.',
      };
    }
    if (nbPenalitesImpayees > 0) {
      return {
        conseilFr: `Réglez ${nbPenalitesImpayees} amende(s) en attente pour restaurer votre pilier Discipline.`,
        conseilEn: `Settle ${nbPenalitesImpayees} pending fine(s) to restore your Discipline score.`,
      };
    }
    if (resteDuCotisationsXaf > 0) {
      return {
        conseilFr: `Régularisez ${resteDuCotisationsXaf.toLocaleString('fr-FR')} XAF de cotisations pour viser la mention Exemplaire.`,
        conseilEn: `Pay ${resteDuCotisationsXaf.toLocaleString('en-US')} XAF of due contributions to reach Exemplary status.`,
      };
    }
    if (tauxAssiduitePct < 80) {
      return {
        conseilFr: 'Participez aux prochaines séances (ou désignez une procuration) pour booster votre assiduité.',
        conseilEn: 'Attend upcoming meetings (or appoint a proxy) to boost your attendance score.',
      };
    }
    if (score >= 90) {
      return {
        conseilFr: 'Discipline exemplaire ! Votre profil renforce votre éligibilité aux prêts et mandats de bureau.',
        conseilEn: 'Exemplary discipline! Your profile strengthens your eligibility for loans and board roles.',
      };
    }
    return {
      conseilFr: 'Continuez vos paiements à temps pour conserver votre série et atteindre 95+/100.',
      conseilEn: 'Keep paying on time to maintain your streak and reach 95+/100.',
    };
  }

  private borner(val: number, min: number, max: number): number {
    return Math.max(min, Math.min(max, val));
  }
}
