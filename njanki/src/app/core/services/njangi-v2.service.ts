import { Injectable, inject, signal } from '@angular/core';
import { Observable, map, of, throwError } from 'rxjs';
import { ApiService } from './api.service';
import { AuthService } from './auth.service';

export interface PartMembreItem {
  id: string;
  groupeId: string;
  sessionId?: string | null;
  membreId: string;
  membreNom: string;
  nombreParts: number;
  coTitulaireNom?: string | null;
  observations?: string | null;
  updatedAt?: string;
}

export interface DefinirPartMembrePayload {
  membreId: string;
  membreNom: string;
  sessionId?: string | null;
  nombreParts: number;
  coTitulaireNom?: string | null;
  observations?: string | null;
}

export type StatutPret = 'ACTIF' | 'REMBOURSE' | 'EN_RETARD' | 'ANNULE';

export interface PretCaisseItem {
  id: string;
  groupeId: string;
  sessionId?: string | null;
  emprunteurId: string;
  emprunteurNom: string;
  garantNom?: string | null;
  montantPrincipalXaf: number;
  tauxInteretMensuel: number;
  dureeMois: number;
  montantInteretsXaf: number;
  montantTotalDuXaf: number;
  montantRembourseXaf: number;
  resteAPayerXaf: number;
  statut: StatutPret;
  dateOctroi: string;
  dateEcheance: string;
  dateSolde?: string | null;
  motif?: string | null;
}

export interface AccorderPretPayload {
  groupeId: string;
  sessionId?: string | null;
  emprunteurId: string;
  emprunteurNom: string;
  garantNom?: string | null;
  montantPrincipalXaf: number;
  tauxInteretMensuel: number;
  dureeMois: number;
  motif?: string | null;
}

export interface QuotePartCassation {
  membreId: string;
  membreNom: string;
  nombreParts: number;
  pourcentageParts: number;
  beneficeAttribueXaf: number;
}

export interface BilanCassation {
  groupeId: string;
  totalPretsAccordesXaf: number;
  totalEncoursPretsXaf: number;
  totalInteretsPretsXaf: number;
  totalInteretsEncheresXaf: number;
  totalBeneficesDistribuablesXaf: number;
  totalPartsGroupe: number;
  repartitionMembres: QuotePartCassation[];
}

export type StatutEnchere = 'OUVERTE' | 'ADJUGEE' | 'ANNULEE';

export type TypeEvenementSecours =
  | 'DECES_MEMBRE'
  | 'DECES_PROCHE'
  | 'NAISSANCE'
  | 'MARIAGE'
  | 'HOSPITALISATION'
  | 'SINISTRE'
  | 'AUTRE';

export type StatutAideSecours = 'DEMANDEE' | 'APPROUVEE' | 'VERSEE' | 'REJETEE';

export interface AideSecoursItem {
  id: string;
  groupeId: string;
  sessionId?: string | null;
  beneficiaireId: string;
  beneficiaireNom: string;
  typeEvenement: TypeEvenementSecours;
  typeEvenementLibelle: string;
  description?: string | null;
  montantDemandeXaf: number;
  montantAccordeXaf?: number | null;
  statut: StatutAideSecours;
  justificatifUrl?: string | null;
  modeVersement?: string | null;
  referenceVersement?: string | null;
  motifDecision?: string | null;
  dateEvenement?: string | null;
  dateApprobation?: string | null;
  dateVersement?: string | null;
  createdAt?: string;
}

export interface BilanCaisseSecours {
  groupeId: string;
  totalCollecteSecoursXaf: number;
  totalAidesVerseesXaf: number;
  totalAidesEnAttenteXaf: number;
  soldeDisponibleSecoursXaf: number;
  nombreDemandesEnAttente: number;
  nombreAidesApprouvees: number;
  nombreAidesVersees: number;
  aides: AideSecoursItem[];
}

export interface DemanderAideSecoursPayload {
  groupeId: string;
  sessionId?: string | null;
  beneficiaireId: string;
  beneficiaireNom: string;
  typeEvenement: TypeEvenementSecours;
  description?: string | null;
  montantDemandeXaf: number;
  dateEvenement?: string | null;
  justificatifUrl?: string | null;
}

export interface DeciderAideSecoursPayload {
  approuvee: boolean;
  montantAccordeXaf?: number | null;
  motifDecision?: string | null;
}

export interface VerserAideSecoursPayload {
  modeVersement: 'CASH' | 'MTN_MOMO' | 'ORANGE_MONEY' | 'CARTE_BANCAIRE';
  referenceVersement?: string | null;
  montantVerseXaf?: number | null;
  commentaire?: string | null;
}

export const TYPES_EVENEMENT_SECOURS: ReadonlyArray<{
  code: TypeEvenementSecours;
  libelleFr: string;
  libelleEn: string;
}> = [
  { code: 'DECES_MEMBRE', libelleFr: 'Décès d’un membre', libelleEn: 'Member bereavement' },
  { code: 'DECES_PROCHE', libelleFr: 'Décès d’un proche (parent / conjoint / enfant)', libelleEn: 'Close family bereavement' },
  { code: 'NAISSANCE', libelleFr: 'Naissance / Baptême', libelleEn: 'Birth / Naming ceremony' },
  { code: 'MARIAGE', libelleFr: 'Mariage', libelleEn: 'Wedding' },
  { code: 'HOSPITALISATION', libelleFr: 'Hospitalisation / Maladie grave', libelleEn: 'Hospitalization / Serious illness' },
  { code: 'SINISTRE', libelleFr: 'Sinistre / Accident', libelleEn: 'Accident / Disaster' },
  { code: 'AUTRE', libelleFr: 'Autre cas de solidarité', libelleEn: 'Other solidarity support' },
];

export interface OffreEnchereItem {
  id: string;
  enchereId: string;
  membreId: string;
  membreNom: string;
  montantOffreXaf: number;
  dateOffre: string;
}

export interface EncherePotItem {
  id: string;
  groupeId: string;
  sessionId?: string | null;
  reunionId?: string | null;
  libelle: string;
  montantPotXaf: number;
  miseMinimaleXaf: number;
  meilleureOffreXaf: number;
  meilleurEncherisseurId?: string | null;
  meilleurEncherisseurNom?: string | null;
  montantNetGagnantXaf?: number | null;
  statut: StatutEnchere;
  ouverteLe: string;
  clotureeLe?: string | null;
  offres: OffreEnchereItem[];
}

export interface OuvrirEncherePayload {
  groupeId: string;
  sessionId?: string | null;
  reunionId?: string | null;
  libelle: string;
  montantPotXaf: number;
  miseMinimaleXaf: number;
}

export interface PlacerOffrePayload {
  membreId: string;
  membreNom: string;
  montantOffreXaf: number;
}

/**
 * Service métier Njangi V2 (F-26 Prêts & Cassation, F-27 Parts & Demi-parts, F-28 Enchères / Vente de la bouffe).
 * 100% RxJS / Signals — zéro Promise, mode démo autonome + mode API Gateway réel.
 */
@Injectable({
  providedIn: 'root',
})
export class NjangiV2Service {
  private readonly api = inject(ApiService);
  private readonly authService = inject(AuthService);

  // Stockage en mémoire pour le mode démo (permet de tester toute la V2 sans backend)
  private readonly demoParts = signal<PartMembreItem[]>([
    {
      id: 'part-demo-1',
      groupeId: 'grp-demo-1',
      membreId: 'usr-demo-1',
      membreNom: 'Jean-Paul Mbarga',
      nombreParts: 2,
      coTitulaireNom: null,
      observations: '2 noms (double cotisation et double tour de pot)',
      updatedAt: '2026-12-01T10:00:00',
    },
    {
      id: 'part-demo-2',
      groupeId: 'grp-demo-1',
      membreId: 'usr-demo-2',
      membreNom: 'Clarisse Nkomo',
      nombreParts: 1,
      coTitulaireNom: null,
      observations: 'Part standard',
      updatedAt: '2026-12-01T10:00:00',
    },
    {
      id: 'part-demo-3',
      groupeId: 'grp-demo-1',
      membreId: 'usr-demo-3',
      membreNom: 'Paul Kamga',
      nombreParts: 0.5,
      coTitulaireNom: 'Estelle Tchoumi',
      observations: 'Demi-part partagée en binôme',
      updatedAt: '2026-12-01T10:00:00',
    },
    {
      id: 'part-demo-4',
      groupeId: 'grp-demo-1',
      membreId: 'usr-demo-4',
      membreNom: 'Samuel Fotso',
      nombreParts: 1.5,
      coTitulaireNom: null,
      observations: '1 part et demie',
      updatedAt: '2026-12-01T10:00:00',
    },
  ]);

  private readonly demoPrets = signal<PretCaisseItem[]>([
    {
      id: 'pret-demo-1',
      groupeId: 'grp-demo-1',
      emprunteurId: 'usr-demo-3',
      emprunteurNom: 'Paul Kamga',
      garantNom: 'Jean-Paul Mbarga',
      montantPrincipalXaf: 200000,
      tauxInteretMensuel: 5,
      dureeMois: 3,
      montantInteretsXaf: 30000,
      montantTotalDuXaf: 230000,
      montantRembourseXaf: 100000,
      resteAPayerXaf: 130000,
      statut: 'ACTIF',
      dateOctroi: '2026-10-15',
      dateEcheance: '2027-01-15',
      dateSolde: null,
      motif: 'Réapprovisionnement boutique',
    },
    {
      id: 'pret-demo-2',
      groupeId: 'grp-demo-1',
      emprunteurId: 'usr-demo-2',
      emprunteurNom: 'Clarisse Nkomo',
      garantNom: 'Samuel Fotso',
      montantPrincipalXaf: 150000,
      tauxInteretMensuel: 5,
      dureeMois: 2,
      montantInteretsXaf: 15000,
      montantTotalDuXaf: 165000,
      montantRembourseXaf: 165000,
      resteAPayerXaf: 0,
      statut: 'REMBOURSE',
      dateOctroi: '2026-09-01',
      dateEcheance: '2026-11-01',
      dateSolde: '2026-10-28',
      motif: 'Rentrée scolaire',
    },
  ]);

  private readonly demoEncheres = signal<EncherePotItem[]>([
    {
      id: 'enc-demo-1',
      groupeId: 'grp-demo-1',
      libelle: 'Vente de la bouffe — Séance Décembre 2026',
      montantPotXaf: 500000,
      miseMinimaleXaf: 15000,
      meilleureOffreXaf: 40000,
      meilleurEncherisseurId: 'usr-demo-4',
      meilleurEncherisseurNom: 'Samuel Fotso',
      montantNetGagnantXaf: 460000,
      statut: 'OUVERTE',
      ouverteLe: '2026-12-09T10:00:00',
      clotureeLe: null,
      offres: [
        {
          id: 'off-demo-2',
          enchereId: 'enc-demo-1',
          membreId: 'usr-demo-4',
          membreNom: 'Samuel Fotso',
          montantOffreXaf: 40000,
          dateOffre: '2026-12-09T10:12:00',
        },
        {
          id: 'off-demo-1',
          enchereId: 'enc-demo-1',
          membreId: 'usr-demo-2',
          membreNom: 'Clarisse Nkomo',
          montantOffreXaf: 25000,
          dateOffre: '2026-12-09T10:05:00',
        },
      ],
    },
    {
      id: 'enc-demo-2',
      groupeId: 'grp-demo-1',
      libelle: 'Vente de la bouffe — Séance Novembre 2026',
      montantPotXaf: 500000,
      miseMinimaleXaf: 15000,
      meilleureOffreXaf: 35000,
      meilleurEncherisseurId: 'usr-demo-1',
      meilleurEncherisseurNom: 'Jean-Paul Mbarga',
      montantNetGagnantXaf: 465000,
      statut: 'ADJUGEE',
      ouverteLe: '2026-11-08T14:00:00',
      clotureeLe: '2026-11-08T14:20:00',
      offres: [
        {
          id: 'off-demo-3',
          enchereId: 'enc-demo-2',
          membreId: 'usr-demo-1',
          membreNom: 'Jean-Paul Mbarga',
          montantOffreXaf: 35000,
          dateOffre: '2026-11-08T14:15:00',
        },
      ],
    },
  ]);

  // =========================================================================
  // F-27 : PARTS MULTIPLES & DEMI-PARTS
  // =========================================================================

  listerParts(groupeId: string): Observable<PartMembreItem[]> {
    if (this.authService.estModeDemo()) {
      return of(this.demoParts().map((p) => ({ ...p, groupeId })));
    }
    return this.api
      .get<PartMembreItem[]>(`/cotisations/parts/groupe/${groupeId}`)
      .pipe(map((res) => res.data ?? []));
  }

  definirPart(groupeId: string, payload: DefinirPartMembrePayload): Observable<PartMembreItem> {
    if (this.authService.estModeDemo()) {
      const updated: PartMembreItem = {
        id: `part-${Date.now()}`,
        groupeId,
        sessionId: payload.sessionId ?? null,
        membreId: payload.membreId,
        membreNom: payload.membreNom.trim(),
        nombreParts: Number(payload.nombreParts),
        coTitulaireNom: payload.coTitulaireNom?.trim() || null,
        observations: payload.observations?.trim() || null,
        updatedAt: new Date().toISOString(),
      };
      this.demoParts.update((list) => {
        const idx = list.findIndex((p) => p.membreId === payload.membreId);
        if (idx >= 0) {
          const copy = [...list];
          copy[idx] = { ...updated, id: list[idx].id };
          return copy;
        }
        return [...list, updated];
      });
      return of(updated);
    }
    return this.api
      .put<PartMembreItem>(`/cotisations/parts/groupe/${groupeId}`, payload)
      .pipe(map((res) => res.data));
  }

  // =========================================================================
  // F-26 : PRÊTS SUR CAISSE & CASSATION
  // =========================================================================

  listerPrets(groupeId: string): Observable<PretCaisseItem[]> {
    if (this.authService.estModeDemo()) {
      return of(this.demoPrets().map((p) => ({ ...p, groupeId })));
    }
    return this.api
      .get<PretCaisseItem[]>(`/cotisations/prets/groupe/${groupeId}`)
      .pipe(map((res) => res.data ?? []));
  }

  accorderPret(payload: AccorderPretPayload): Observable<PretCaisseItem> {
    if (this.authService.estModeDemo()) {
      const principal = Math.round(payload.montantPrincipalXaf);
      const interets = Math.round((principal * payload.tauxInteretMensuel * payload.dureeMois) / 100);
      const totalDu = principal + interets;
      const now = new Date();
      const echeance = new Date(now);
      echeance.setMonth(echeance.getMonth() + payload.dureeMois);
      const created: PretCaisseItem = {
        id: `pret-${Date.now()}`,
        groupeId: payload.groupeId,
        sessionId: payload.sessionId ?? null,
        emprunteurId: payload.emprunteurId,
        emprunteurNom: payload.emprunteurNom.trim(),
        garantNom: payload.garantNom?.trim() || null,
        montantPrincipalXaf: principal,
        tauxInteretMensuel: payload.tauxInteretMensuel,
        dureeMois: payload.dureeMois,
        montantInteretsXaf: interets,
        montantTotalDuXaf: totalDu,
        montantRembourseXaf: 0,
        resteAPayerXaf: totalDu,
        statut: 'ACTIF',
        dateOctroi: now.toISOString().slice(0, 10),
        dateEcheance: echeance.toISOString().slice(0, 10),
        dateSolde: null,
        motif: payload.motif?.trim() || null,
      };
      this.demoPrets.update((list) => [created, ...list]);
      return of(created);
    }
    return this.api
      .post<PretCaisseItem>('/cotisations/prets', payload)
      .pipe(map((res) => res.data));
  }

  rembourserPret(pretId: string, montantXaf: number): Observable<PretCaisseItem> {
    if (this.authService.estModeDemo()) {
      const existing = this.demoPrets().find((p) => p.id === pretId);
      if (!existing) {
        return throwError(() => new Error('Prêt introuvable'));
      }
      const cumul = Math.min(existing.montantTotalDuXaf, existing.montantRembourseXaf + Math.round(montantXaf));
      const reste = Math.max(0, existing.montantTotalDuXaf - cumul);
      const statut: StatutPret = reste === 0 ? 'REMBOURSE' : existing.statut;
      const updated: PretCaisseItem = {
        ...existing,
        montantRembourseXaf: cumul,
        resteAPayerXaf: reste,
        statut,
        dateSolde: reste === 0 ? new Date().toISOString().slice(0, 10) : existing.dateSolde,
      };
      this.demoPrets.update((list) => list.map((p) => (p.id === pretId ? updated : p)));
      return of(updated);
    }
    return this.api
      .post<PretCaisseItem>(`/cotisations/prets/${pretId}/rembourser`, { montantXaf })
      .pipe(map((res) => res.data));
  }

  calculerBilanCassation(groupeId: string): Observable<BilanCassation> {
    if (this.authService.estModeDemo()) {
      const prets = this.demoPrets().filter((p) => p.statut !== 'ANNULE');
      const encheres = this.demoEncheres();
      const parts = this.demoParts();

      const totalPretsAccordesXaf = prets.reduce((s, p) => s + p.montantPrincipalXaf, 0);
      const totalEncoursPretsXaf = prets
        .filter((p) => p.statut === 'ACTIF' || p.statut === 'EN_RETARD')
        .reduce((s, p) => s + p.resteAPayerXaf, 0);
      const totalInteretsPretsXaf = prets.reduce((s, p) => s + p.montantInteretsXaf, 0);
      const totalInteretsEncheresXaf = encheres
        .filter((e) => e.statut === 'ADJUGEE')
        .reduce((s, e) => s + e.meilleureOffreXaf, 0);
      const totalBeneficesDistribuablesXaf = totalInteretsPretsXaf + totalInteretsEncheresXaf;
      const totalPartsGroupe = parts.reduce((s, p) => s + p.nombreParts, 0);

      const repartitionMembres: QuotePartCassation[] =
        totalPartsGroupe > 0
          ? parts.map((p) => ({
              membreId: p.membreId,
              membreNom: p.membreNom,
              nombreParts: p.nombreParts,
              pourcentageParts: Math.round((p.nombreParts / totalPartsGroupe) * 10000) / 100,
              beneficeAttribueXaf: Math.round((totalBeneficesDistribuablesXaf * p.nombreParts) / totalPartsGroupe),
            }))
          : [];

      return of({
        groupeId,
        totalPretsAccordesXaf,
        totalEncoursPretsXaf,
        totalInteretsPretsXaf,
        totalInteretsEncheresXaf,
        totalBeneficesDistribuablesXaf,
        totalPartsGroupe,
        repartitionMembres,
      });
    }
    return this.api
      .get<BilanCassation>(`/cotisations/prets/groupe/${groupeId}/cassation`)
      .pipe(map((res) => res.data));
  }

  // =========================================================================
  // F-28 : ENCHÈRES / VENTE DE LA BOUFFE
  // =========================================================================

  listerEncheres(groupeId: string): Observable<EncherePotItem[]> {
    if (this.authService.estModeDemo()) {
      return of(this.demoEncheres().map((e) => ({ ...e, groupeId })));
    }
    return this.api
      .get<EncherePotItem[]>(`/cotisations/encheres/groupe/${groupeId}`)
      .pipe(map((res) => res.data ?? []));
  }

  ouvrirEnchere(payload: OuvrirEncherePayload): Observable<EncherePotItem> {
    if (this.authService.estModeDemo()) {
      const created: EncherePotItem = {
        id: `enc-${Date.now()}`,
        groupeId: payload.groupeId,
        sessionId: payload.sessionId ?? null,
        reunionId: payload.reunionId ?? null,
        libelle: payload.libelle.trim(),
        montantPotXaf: Math.round(payload.montantPotXaf),
        miseMinimaleXaf: Math.round(payload.miseMinimaleXaf),
        meilleureOffreXaf: 0,
        meilleurEncherisseurId: null,
        meilleurEncherisseurNom: null,
        montantNetGagnantXaf: Math.round(payload.montantPotXaf),
        statut: 'OUVERTE',
        ouverteLe: new Date().toISOString(),
        clotureeLe: null,
        offres: [],
      };
      this.demoEncheres.update((list) => [created, ...list]);
      return of(created);
    }
    return this.api
      .post<EncherePotItem>('/cotisations/encheres', payload)
      .pipe(map((res) => res.data));
  }

  placerOffre(enchereId: string, payload: PlacerOffrePayload): Observable<EncherePotItem> {
    if (this.authService.estModeDemo()) {
      const existing = this.demoEncheres().find((e) => e.id === enchereId);
      if (!existing) {
        return throwError(() => new Error('Enchère introuvable'));
      }
      const montant = Math.round(payload.montantOffreXaf);
      const nouvelleOffre: OffreEnchereItem = {
        id: `off-${Date.now()}`,
        enchereId,
        membreId: payload.membreId,
        membreNom: payload.membreNom.trim(),
        montantOffreXaf: montant,
        dateOffre: new Date().toISOString(),
      };
      const updated: EncherePotItem = {
        ...existing,
        meilleureOffreXaf: montant,
        meilleurEncherisseurId: payload.membreId,
        meilleurEncherisseurNom: payload.membreNom.trim(),
        montantNetGagnantXaf: existing.montantPotXaf - montant,
        offres: [nouvelleOffre, ...existing.offres],
      };
      this.demoEncheres.update((list) => list.map((e) => (e.id === enchereId ? updated : e)));
      return of(updated);
    }
    return this.api
      .post<EncherePotItem>(`/cotisations/encheres/${enchereId}/offres`, payload)
      .pipe(map((res) => res.data));
  }

  adjugerEnchere(enchereId: string): Observable<EncherePotItem> {
    if (this.authService.estModeDemo()) {
      const existing = this.demoEncheres().find((e) => e.id === enchereId);
      if (!existing) {
        return throwError(() => new Error('Enchère introuvable'));
      }
      const closed: EncherePotItem = {
        ...existing,
        statut: 'ADJUGEE',
        clotureeLe: new Date().toISOString(),
        montantNetGagnantXaf: existing.montantPotXaf - existing.meilleureOffreXaf,
      };
      this.demoEncheres.update((list) => list.map((e) => (e.id === enchereId ? closed : e)));
      return of(closed);
    }
    return this.api
      .put<EncherePotItem>(`/cotisations/encheres/${enchereId}/adjuger`, {})
      .pipe(map((res) => res.data));
  }

  // =========================================================================
  // F-32 : CAISSE SECOURS / SOLIDARITÉ (DEMANDES & DÉCAISSEMENTS)
  // =========================================================================

  private readonly demoAidesSecours = signal<AideSecoursItem[]>([
    {
      id: 'sec-demo-1',
      groupeId: 'grp-1',
      beneficiaireId: 'u2',
      beneficiaireNom: 'Clarisse Ngo Bika',
      typeEvenement: 'NAISSANCE',
      typeEvenementLibelle: 'Naissance / Baptême',
      description: 'Naissance de la fille de notre sœur Clarisse à Douala.',
      montantDemandeXaf: 50000,
      montantAccordeXaf: 50000,
      statut: 'VERSEE',
      modeVersement: 'MTN_MOMO',
      referenceVersement: 'SEC-2026-001',
      dateEvenement: '2026-11-12',
      dateVersement: '2026-11-15T14:30:00',
    },
    {
      id: 'sec-demo-2',
      groupeId: 'grp-1',
      beneficiaireId: 'u3',
      beneficiaireNom: 'Patrick Tchoupo',
      typeEvenement: 'HOSPITALISATION',
      typeEvenementLibelle: 'Hospitalisation / Maladie grave',
      description: 'Hospitalisation suite à intervention chirurgicale (certificat médical joint).',
      montantDemandeXaf: 75000,
      montantAccordeXaf: null,
      statut: 'DEMANDEE',
      dateEvenement: '2026-12-08',
    },
  ]);

  chargerBilanSecours(groupeId: string): Observable<BilanCaisseSecours> {
    if (this.authService.estModeDemo()) {
      const aides = this.demoAidesSecours().filter((a) => !groupeId || a.groupeId === groupeId || a.groupeId === 'grp-1');
      const totalCollecte = 325000;
      const totalVerse = aides
        .filter((a) => a.statut === 'VERSEE')
        .reduce((acc, a) => acc + (a.montantAccordeXaf ?? a.montantDemandeXaf), 0);
      const totalEnAttente = aides
        .filter((a) => a.statut === 'DEMANDEE' || a.statut === 'APPROUVEE')
        .reduce((acc, a) => acc + (a.montantAccordeXaf ?? a.montantDemandeXaf), 0);
      return of({
        groupeId,
        totalCollecteSecoursXaf: totalCollecte,
        totalAidesVerseesXaf: totalVerse,
        totalAidesEnAttenteXaf: totalEnAttente,
        soldeDisponibleSecoursXaf: totalCollecte - totalVerse,
        nombreDemandesEnAttente: aides.filter((a) => a.statut === 'DEMANDEE').length,
        nombreAidesApprouvees: aides.filter((a) => a.statut === 'APPROUVEE').length,
        nombreAidesVersees: aides.filter((a) => a.statut === 'VERSEE').length,
        aides,
      });
    }
    return this.api
      .get<BilanCaisseSecours>(`/cotisations/secours/groupe/${groupeId}`)
      .pipe(map((res) => res.data));
  }

  demanderAideSecours(payload: DemanderAideSecoursPayload): Observable<AideSecoursItem> {
    if (this.authService.estModeDemo()) {
      const meta = TYPES_EVENEMENT_SECOURS.find((t) => t.code === payload.typeEvenement);
      const created: AideSecoursItem = {
        id: `sec-${Date.now()}`,
        groupeId: payload.groupeId,
        sessionId: payload.sessionId,
        beneficiaireId: payload.beneficiaireId,
        beneficiaireNom: payload.beneficiaireNom,
        typeEvenement: payload.typeEvenement,
        typeEvenementLibelle: meta?.libelleFr || payload.typeEvenement,
        description: payload.description || null,
        montantDemandeXaf: Math.round(payload.montantDemandeXaf),
        montantAccordeXaf: null,
        statut: 'DEMANDEE',
        justificatifUrl: payload.justificatifUrl || null,
        dateEvenement: payload.dateEvenement || new Date().toISOString().substring(0, 10),
        createdAt: new Date().toISOString(),
      };
      this.demoAidesSecours.update((list) => [created, ...list]);
      return of(created);
    }
    return this.api
      .post<AideSecoursItem>('/cotisations/secours', payload)
      .pipe(map((res) => res.data));
  }

  deciderAideSecours(aideId: string, payload: DeciderAideSecoursPayload): Observable<AideSecoursItem> {
    if (this.authService.estModeDemo()) {
      const existing = this.demoAidesSecours().find((a) => a.id === aideId);
      if (!existing) {
        return throwError(() => new Error('Demande d’aide introuvable'));
      }
      const updated: AideSecoursItem = {
        ...existing,
        statut: payload.approuvee ? 'APPROUVEE' : 'REJETEE',
        montantAccordeXaf: payload.approuvee
          ? Math.round(payload.montantAccordeXaf ?? existing.montantDemandeXaf)
          : null,
        motifDecision: payload.motifDecision || null,
        dateApprobation: new Date().toISOString(),
      };
      this.demoAidesSecours.update((list) => list.map((a) => (a.id === aideId ? updated : a)));
      return of(updated);
    }
    return this.api
      .put<AideSecoursItem>(`/cotisations/secours/${aideId}/decider`, payload)
      .pipe(map((res) => res.data));
  }

  verserAideSecours(aideId: string, payload: VerserAideSecoursPayload): Observable<AideSecoursItem> {
    if (this.authService.estModeDemo()) {
      const existing = this.demoAidesSecours().find((a) => a.id === aideId);
      if (!existing) {
        return throwError(() => new Error('Demande d’aide introuvable'));
      }
      const updated: AideSecoursItem = {
        ...existing,
        statut: 'VERSEE',
        montantAccordeXaf: Math.round(
          payload.montantVerseXaf ?? existing.montantAccordeXaf ?? existing.montantDemandeXaf
        ),
        modeVersement: payload.modeVersement,
        referenceVersement: payload.referenceVersement || `SEC-${Date.now().toString().slice(-6)}`,
        motifDecision: payload.commentaire || existing.motifDecision,
        dateVersement: new Date().toISOString(),
      };
      this.demoAidesSecours.update((list) => list.map((a) => (a.id === aideId ? updated : a)));
      return of(updated);
    }
    return this.api
      .put<AideSecoursItem>(`/cotisations/secours/${aideId}/verser`, payload)
      .pipe(map((res) => res.data));
  }

  televerserJustificatifSecours(fichier: File): Observable<{ url: string }> {
    if (this.authService.estModeDemo()) {
      return of({ url: `demo-justificatif://${fichier.name}` });
    }
    const formData = new FormData();
    formData.append('fichier', fichier);
    return this.api
      .postFormData<{ url?: string; pieceJointeUrl?: string }>('/paiements/preuves/upload', formData)
      .pipe(
        map((res) => ({
          url: res?.data?.url || res?.data?.pieceJointeUrl || '',
        }))
      );
  }
}
