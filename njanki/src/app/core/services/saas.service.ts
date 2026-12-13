import { Injectable, DestroyRef, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, catchError, map, of } from 'rxjs';
import { ApiService } from './api.service';
import { AuthService } from './auth.service';

export type CodeForfait = 'GRATUIT' | 'PRO' | 'FEDERATION';
export type CycleFacturation = 'MENSUEL' | 'ANNUEL';
export type StatutAbonnement = 'ACTIF' | 'ESSAI' | 'EN_ATTENTE_PAIEMENT' | 'EXPIRE' | 'SUSPENDU';
export type StatutFactureSaas = 'EN_ATTENTE' | 'PAYEE' | 'ANNULEE';

export interface PlanSaas {
  code: CodeForfait;
  libelle: string;
  description: string;
  prixMensuelXaf: number;
  prixAnnuelXaf: number;
  prixMensuelEur: number;
  prixAnnuelEur: number;
  limiteMembres: number;
  populaire: boolean;
  fonctionnalites: string[];
}

export interface AbonnementGroupe {
  id: string | null;
  groupeId: string;
  groupeNom: string;
  planCode: CodeForfait;
  planLibelle: string;
  cycle: CycleFacturation;
  statut: StatutAbonnement;
  prixXaf: number;
  limiteMembres: number;
  dateDebut?: string | null;
  dateFin?: string | null;
  autoRenouvellement: boolean;
  referenceDerniereFacture?: string | null;
  notesAdmin?: string | null;
}

export interface FactureSaas {
  id: string;
  abonnementId: string;
  groupeId: string;
  groupeNom: string;
  planCode: CodeForfait;
  cycle: CycleFacturation;
  montantXaf: number;
  modePaiement: string;
  statut: StatutFactureSaas;
  reference: string;
  referenceExterne?: string | null;
  dateEmission: string;
  datePaiement?: string | null;
}

export interface EtatAbonnementGroupe {
  abonnement: AbonnementGroupe;
  factures: FactureSaas[];
  plansDisponibles: PlanSaas[];
}

export interface DroitsForfaitGroupe {
  groupeId: string;
  planCode: CodeForfait;
  planEffectif: CodeForfait;
  planLibelle: string;
  statut: StatutAbonnement;
  actif: boolean;
  estExpire: boolean;
  limiteMembres: number;
  accesNjangiV2: boolean;
  accesVitrine: boolean;
  accesImportExcel: boolean;
  accesSondages: boolean;
  dateFin?: string | null;
}

export interface TontineSuperAdminItem {
  groupeId: string;
  nom: string;
  codeInvitation: string;
  statutGroupe: string;
  nombreMembresActuels: number;
  nombreMembresMax: number;
  volumeCollecteXaf: number;
  abonnement: AbonnementGroupe;
}

export interface SanteServiceItem {
  nom: string;
  disponible: boolean;
  detail: string;
}

export interface SuperAdminVueGlobale {
  totalTontines: number;
  tontinesPayantes: number;
  tontinesEssai: number;
  tontinesGratuites: number;
  totalMembresPlateforme: number;
  mrrEstimeXaf: number;
  revenusEncaissesXaf: number;
  revenusEnAttenteXaf: number;
  facturesEnAttenteCount: number;
  volumeTotalCotisationsXaf: number;
  totalEntreesAudit: number;
  auditIntegre: boolean;
  santeServices: SanteServiceItem[];
  tontines: TontineSuperAdminItem[];
  factures: FactureSaas[];
}

export interface SouscrireForfaitPayload {
  planCode: CodeForfait;
  cycle: CycleFacturation;
  modePaiement: string;
  referenceExterne?: string;
  groupeNom?: string;
  essaiGratuit: boolean;
}

export interface ModifierAbonnementAdminPayload {
  planCode: CodeForfait;
  cycle: CycleFacturation;
  statut: StatutAbonnement;
  dureeJours?: number;
  groupeNom?: string;
  notesAdmin?: string;
}

export const PLANS_SAAS_CATALOGUE: PlanSaas[] = [
  {
    code: 'GRATUIT',
    libelle: 'Découverte',
    description: 'Idéal pour démarrer jusqu’à 15 membres',
    prixMensuelXaf: 0,
    prixAnnuelXaf: 0,
    prixMensuelEur: 0,
    prixAnnuelEur: 0,
    limiteMembres: 15,
    populaire: false,
    fonctionnalites: [
      'Jusqu’à 15 membres actifs',
      'Séances live, ordre du jour, quorum & PV PDF',
      'Cotisations Pot, Secours, Réserve & reçus PDF',
      'Espace « Mon État » & journal d’audit SHA-256',
      'PWA installable 3G (Android, iPhone & Web)',
    ],
  },
  {
    code: 'PRO',
    libelle: 'Association Pro',
    description: 'Njangi V2 (Prêts, Parts, Enchères), Vitrine photos/vidéos & Import Excel',
    prixMensuelXaf: 5000,
    prixAnnuelXaf: 48000,
    prixMensuelEur: 8,
    prixAnnuelEur: 73,
    limiteMembres: 60,
    populaire: true,
    fonctionnalites: [
      'Jusqu’à 60 membres actifs',
      'Njangi V2 : Prêts, Cassation, Demi-parts/2 noms & Enchères',
      'Page Vitrine publique (/tontine/votre-nom) & Galerie Photos/Vidéos',
      'Assistant d’Import Excel (.xlsx) & CSV multi-onglets',
      'Votes & sondages, rappels automatiques Email & WhatsApp',
    ],
  },
  {
    code: 'FEDERATION',
    libelle: 'Fédération & Diaspora',
    description: 'Membres illimités, multi-sessions, accompagnement & support prioritaire',
    prixMensuelXaf: 15000,
    prixAnnuelXaf: 144000,
    prixMensuelEur: 23,
    prixAnnuelEur: 220,
    limiteMembres: 500,
    populaire: false,
    fonctionnalites: [
      'Membres illimités (jusqu’à 500 par tontine)',
      'Toutes les fonctionnalités Pro & Diaspora incluses',
      'Accompagnement dédié à la migration Excel',
      'Exports comptables complets CSV/PDF certifiés SHA-256',
      'Support prioritaire WhatsApp 7j/7 pour le bureau',
    ],
  },
];

@Injectable({
  providedIn: 'root',
})
export class SaasService {
  private readonly apiService = inject(ApiService);
  private readonly authService = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);

  readonly estSuperAdmin = signal<boolean>(false);
  readonly droitsGroupeActif = signal<DroitsForfaitGroupe | null>(null);

  // État local démo pour démonstration fluide sans backend
  private readonly demoAbonnement = signal<AbonnementGroupe>({
    id: 'abo-demo-1',
    groupeId: 'grp-1',
    groupeNom: 'Njangi Élite Douala',
    planCode: 'PRO',
    planLibelle: 'Association Pro',
    cycle: 'MENSUEL',
    statut: 'ESSAI',
    prixXaf: 5000,
    limiteMembres: 60,
    dateDebut: new Date().toISOString(),
    dateFin: new Date(Date.now() + 14 * 86400000).toISOString(),
    autoRenouvellement: false,
    referenceDerniereFacture: 'FACT-NJG-DEMO-01',
    notesAdmin: 'Essai pilote 14 jours',
  });

  private readonly demoFactures = signal<FactureSaas[]>([
    {
      id: 'fac-demo-1',
      abonnementId: 'abo-demo-1',
      groupeId: 'grp-1',
      groupeNom: 'Njangi Élite Douala',
      planCode: 'PRO',
      cycle: 'ANNUEL',
      montantXaf: 48000,
      modePaiement: 'MTN_MOMO',
      statut: 'EN_ATTENTE',
      reference: 'FACT-NJG-DEMO-02',
      referenceExterne: 'MOMO-699112233',
      dateEmission: new Date().toISOString(),
      datePaiement: null,
    },
  ]);

  constructor() {
    effect(() => {
      const connecte = this.authService.estConnecte();
      const estDemo = this.authService.estModeDemo();
      untracked(() => {
        if (!connecte) {
          this.estSuperAdmin.set(false);
          return;
        }
        if (estDemo) {
          this.estSuperAdmin.set(true);
          return;
        }
        this.verifierStatutSuperAdmin()
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe();
      });
    });
  }

  verifierStatutSuperAdmin(): Observable<boolean> {
    if (this.authService.estModeDemo()) {
      this.estSuperAdmin.set(true);
      return of(true);
    }
    return this.apiService
      .get<{ estSuperAdmin: boolean; email?: string }>('/statistiques/saas/super-admin/statut')
      .pipe(
        map((res) => {
          const ok = Boolean(res?.data?.estSuperAdmin);
          this.estSuperAdmin.set(ok);
          return ok;
        }),
        catchError(() => {
          this.estSuperAdmin.set(false);
          return of(false);
        })
      );
  }

  chargerAbonnementGroupe(groupeId: string, groupeNom?: string): Observable<EtatAbonnementGroupe> {
    if (!groupeId || this.authService.estModeDemo()) {
      const abo = { ...this.demoAbonnement(), groupeId: groupeId || 'grp-1', groupeNom: groupeNom || this.demoAbonnement().groupeNom };
      this.droitsGroupeActif.set(this.calculerDroitsDepuisAbonnement(abo));
      return of({
        abonnement: abo,
        factures: this.demoFactures(),
        plansDisponibles: PLANS_SAAS_CATALOGUE,
      });
    }

    const query = groupeNom ? `?groupeNom=${encodeURIComponent(groupeNom)}` : '';
    return this.apiService
      .get<EtatAbonnementGroupe>(`/statistiques/saas/groupe/${groupeId}${query}`)
      .pipe(
        map((res) => {
          if (res?.data) {
            this.droitsGroupeActif.set(this.calculerDroitsDepuisAbonnement(res.data.abonnement));
            return res.data;
          }
          const fb = this.fallbackGratuit(groupeId, groupeNom || 'Tontine');
          this.droitsGroupeActif.set(this.calculerDroitsDepuisAbonnement(fb.abonnement));
          return fb;
        }),
        catchError(() => {
          const fb = this.fallbackGratuit(groupeId, groupeNom || 'Tontine');
          this.droitsGroupeActif.set(this.calculerDroitsDepuisAbonnement(fb.abonnement));
          return of(fb);
        })
      );
  }

  chargerDroitsGroupe(groupeId: string): Observable<DroitsForfaitGroupe> {
    if (!groupeId || this.authService.estModeDemo()) {
      const abo = { ...this.demoAbonnement(), groupeId: groupeId || 'grp-1' };
      const droits = this.calculerDroitsDepuisAbonnement(abo);
      this.droitsGroupeActif.set(droits);
      return of(droits);
    }

    return this.apiService
      .get<DroitsForfaitGroupe>(`/statistiques/saas/groupe/${groupeId}/droits`)
      .pipe(
        map((res) => {
          const droits = res?.data ?? this.calculerDroitsDepuisAbonnement(this.fallbackGratuit(groupeId, 'Tontine').abonnement);
          this.droitsGroupeActif.set(droits);
          return droits;
        }),
        catchError(() => {
          const droits = this.calculerDroitsDepuisAbonnement(this.fallbackGratuit(groupeId, 'Tontine').abonnement);
          this.droitsGroupeActif.set(droits);
          return of(droits);
        })
      );
  }

  calculerDroitsDepuisAbonnement(abo: AbonnementGroupe): DroitsForfaitGroupe {
    const planDeclare: CodeForfait = abo.planCode || 'GRATUIT';
    const statut: StatutAbonnement = abo.statut || 'ACTIF';
    const dateDepassee =
      planDeclare !== 'GRATUIT' &&
      Boolean(abo.dateFin) &&
      new Date(abo.dateFin!).getTime() < Date.now();
    const estExpire = statut === 'EXPIRE' || dateDepassee;

    const payantActif =
      planDeclare !== 'GRATUIT' &&
      (statut === 'ACTIF' || statut === 'ESSAI') &&
      !dateDepassee;

    const actif = planDeclare === 'GRATUIT' ? statut !== 'SUSPENDU' : payantActif;
    const planEffectif: CodeForfait = payantActif ? planDeclare : 'GRATUIT';
    const planMeta = PLANS_SAAS_CATALOGUE.find((p) => p.code === planEffectif) || PLANS_SAAS_CATALOGUE[0];
    const limiteMembres = payantActif
      ? Math.max(abo.limiteMembres || 15, planMeta.limiteMembres)
      : 15;
    const accesPro = planEffectif === 'PRO' || planEffectif === 'FEDERATION';

    return {
      groupeId: abo.groupeId,
      planCode: planDeclare,
      planEffectif,
      planLibelle: planMeta.libelle,
      statut: dateDepassee ? 'EXPIRE' : statut,
      actif,
      estExpire,
      limiteMembres,
      accesNjangiV2: accesPro,
      accesVitrine: accesPro,
      accesImportExcel: accesPro,
      accesSondages: accesPro,
      dateFin: abo.dateFin ?? null,
    };
  }

  souscrireForfait(
    groupeId: string,
    payload: SouscrireForfaitPayload
  ): Observable<{ succes: boolean; etat?: EtatAbonnementGroupe; message: string }> {
    if (this.authService.estModeDemo()) {
      const plan = PLANS_SAAS_CATALOGUE.find((p) => p.code === payload.planCode) || PLANS_SAAS_CATALOGUE[0];
      const prix = payload.cycle === 'ANNUEL' ? plan.prixAnnuelXaf : plan.prixMensuelXaf;
      const ref = `FACT-NJG-${Math.floor(1000 + Math.random() * 9000)}`;
      const now = new Date();
      const fin =
        payload.planCode === 'GRATUIT'
          ? null
          : new Date(
              now.getTime() + (payload.essaiGratuit ? 14 : payload.cycle === 'ANNUEL' ? 365 : 30) * 86400000
            ).toISOString();

      const maj: AbonnementGroupe = {
        id: 'abo-demo-1',
        groupeId,
        groupeNom: payload.groupeNom || 'Tontine Démo',
        planCode: payload.planCode,
        planLibelle: plan.libelle,
        cycle: payload.cycle,
        statut:
          payload.planCode === 'GRATUIT'
            ? 'ACTIF'
            : payload.essaiGratuit
              ? 'ESSAI'
              : 'EN_ATTENTE_PAIEMENT',
        prixXaf: prix,
        limiteMembres: plan.limiteMembres,
        dateDebut: now.toISOString(),
        dateFin: fin,
        autoRenouvellement: false,
        referenceDerniereFacture: ref,
      };
      this.demoAbonnement.set(maj);
      this.droitsGroupeActif.set(this.calculerDroitsDepuisAbonnement(maj));

      if (payload.planCode !== 'GRATUIT') {
        const fac: FactureSaas = {
          id: `fac-${Date.now()}`,
          abonnementId: 'abo-demo-1',
          groupeId,
          groupeNom: maj.groupeNom,
          planCode: payload.planCode,
          cycle: payload.cycle,
          montantXaf: payload.essaiGratuit ? 0 : prix,
          modePaiement: payload.essaiGratuit ? 'ESSAI_14J' : payload.modePaiement,
          statut: payload.essaiGratuit ? 'PAYEE' : 'EN_ATTENTE',
          reference: ref,
          referenceExterne: payload.referenceExterne || null,
          dateEmission: now.toISOString(),
          datePaiement: payload.essaiGratuit ? now.toISOString() : null,
        };
        this.demoFactures.update((list) => [fac, ...list]);
      }

      return of({
        succes: true,
        etat: {
          abonnement: maj,
          factures: this.demoFactures(),
          plansDisponibles: PLANS_SAAS_CATALOGUE,
        },
        message: payload.essaiGratuit
          ? 'Essai gratuit de 14 jours activé (mode démo) !'
          : `Demande d’abonnement ${plan.libelle} enregistrée (mode démo).`,
      });
    }

    return this.apiService
      .post<EtatAbonnementGroupe>(`/statistiques/saas/groupe/${groupeId}/souscrire`, payload)
      .pipe(
        map((res) => {
          if (res?.data?.abonnement) {
            this.droitsGroupeActif.set(this.calculerDroitsDepuisAbonnement(res.data.abonnement));
          }
          return {
            succes: true,
            etat: res?.data ?? undefined,
            message: res?.message || 'Forfait mis à jour avec succès.',
          };
        }),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible d’enregistrer cette demande d’abonnement.',
          })
        )
      );
  }

  chargerVueGlobaleSuperAdmin(): Observable<{
    succes: boolean;
    vue?: SuperAdminVueGlobale;
    message?: string;
  }> {
    if (this.authService.estModeDemo()) {
      return of({
        succes: true,
        vue: this.construireVueDemoSuperAdmin(),
      });
    }

    return this.apiService
      .get<SuperAdminVueGlobale>('/statistiques/saas/super-admin/vue-globale')
      .pipe(
        map((res) => ({
          succes: true,
          vue: res?.data ?? undefined,
        })),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Accès refusé ou console Super-Admin indisponible.',
          })
        )
      );
  }

  modifierAbonnementParAdmin(
    groupeId: string,
    payload: ModifierAbonnementAdminPayload
  ): Observable<{ succes: boolean; abonnement?: AbonnementGroupe; message: string }> {
    if (this.authService.estModeDemo()) {
      const plan = PLANS_SAAS_CATALOGUE.find((p) => p.code === payload.planCode) || PLANS_SAAS_CATALOGUE[0];
      const prix = payload.cycle === 'ANNUEL' ? plan.prixAnnuelXaf : plan.prixMensuelXaf;
      const maj: AbonnementGroupe = {
        ...this.demoAbonnement(),
        groupeId,
        groupeNom: payload.groupeNom || this.demoAbonnement().groupeNom,
        planCode: payload.planCode,
        planLibelle: plan.libelle,
        cycle: payload.cycle,
        statut: payload.statut,
        prixXaf: prix,
        limiteMembres: plan.limiteMembres,
        notesAdmin: payload.notesAdmin || null,
      };
      this.demoAbonnement.set(maj);
      this.droitsGroupeActif.set(this.calculerDroitsDepuisAbonnement(maj));
      return of({
        succes: true,
        abonnement: maj,
        message: `Forfait ${plan.libelle} (${payload.statut}) appliqué (mode démo).`,
      });
    }

    return this.apiService
      .put<AbonnementGroupe>(`/statistiques/saas/super-admin/groupe/${groupeId}/abonnement`, payload)
      .pipe(
        map((res) => ({
          succes: true,
          abonnement: res?.data ?? undefined,
          message: res?.message || 'Abonnement mis à jour avec succès.',
        })),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de modifier cet abonnement.',
          })
        )
      );
  }

  validerFactureParAdmin(
    factureId: string,
    approuvee: boolean,
    notesAdmin?: string
  ): Observable<{ succes: boolean; facture?: FactureSaas; message: string }> {
    if (this.authService.estModeDemo()) {
      let maj: FactureSaas | undefined;
      this.demoFactures.update((list) =>
        list.map((f) => {
          if (f.id === factureId) {
            maj = {
              ...f,
              statut: approuvee ? 'PAYEE' : 'ANNULEE',
              datePaiement: approuvee ? new Date().toISOString() : null,
            };
            return maj;
          }
          return f;
        })
      );
      if (approuvee && maj) {
        const plan = PLANS_SAAS_CATALOGUE.find((p) => p.code === maj!.planCode) || PLANS_SAAS_CATALOGUE[1];
        this.demoAbonnement.update((a) => ({
          ...a,
          planCode: plan.code,
          planLibelle: plan.libelle,
          statut: 'ACTIF',
          limiteMembres: plan.limiteMembres,
        }));
      }
      return of({
        succes: true,
        facture: maj,
        message: approuvee ? 'Facture validée et forfait activé (mode démo).' : 'Facture annulée (mode démo).',
      });
    }

    return this.apiService
      .put<FactureSaas>(`/statistiques/saas/super-admin/factures/${factureId}/valider`, {
        approuvee,
        notesAdmin: notesAdmin || null,
      })
      .pipe(
        map((res) => ({
          succes: true,
          facture: res?.data ?? undefined,
          message: res?.message || (approuvee ? 'Facture validée.' : 'Facture annulée.'),
        })),
        catchError((err: Error) =>
          of({
            succes: false,
            message: err.message || 'Impossible de traiter cette facture.',
          })
        )
      );
  }

  private fallbackGratuit(groupeId: string, groupeNom: string): EtatAbonnementGroupe {
    return {
      abonnement: {
        id: null,
        groupeId,
        groupeNom,
        planCode: 'GRATUIT',
        planLibelle: 'Découverte',
        cycle: 'MENSUEL',
        statut: 'ACTIF',
        prixXaf: 0,
        limiteMembres: 15,
        autoRenouvellement: false,
      },
      factures: [],
      plansDisponibles: PLANS_SAAS_CATALOGUE,
    };
  }

  private construireVueDemoSuperAdmin(): SuperAdminVueGlobale {
    const abo = this.demoAbonnement();
    const factures = this.demoFactures();
    const enAttente = factures.filter((f) => f.statut === 'EN_ATTENTE');
    const payees = factures.filter((f) => f.statut === 'PAYEE');

    return {
      totalTontines: 3,
      tontinesPayantes: abo.statut === 'ACTIF' && abo.planCode !== 'GRATUIT' ? 2 : 1,
      tontinesEssai: abo.statut === 'ESSAI' ? 1 : 0,
      tontinesGratuites: 1,
      totalMembresPlateforme: 48,
      mrrEstimeXaf: abo.statut === 'ACTIF' ? 20000 : 15000,
      revenusEncaissesXaf: payees.reduce((acc, f) => acc + f.montantXaf, 144000),
      revenusEnAttenteXaf: enAttente.reduce((acc, f) => acc + f.montantXaf, 0),
      facturesEnAttenteCount: enAttente.length,
      volumeTotalCotisationsXaf: 6850000,
      totalEntreesAudit: 124,
      auditIntegre: true,
      santeServices: [
        { nom: 'ms-engagement', disponible: true, detail: 'Actif (SaaS, Audit SHA-256 & Notifications)' },
        { nom: 'ms-gouvernance', disponible: true, detail: '3 tontine(s) synchronisée(s)' },
        { nom: 'ms-identite', disponible: true, detail: '48 membre(s) synchronisé(s)' },
      ],
      tontines: [
        {
          groupeId: abo.groupeId,
          nom: abo.groupeNom,
          codeInvitation: 'NJG-ELITE26',
          statutGroupe: 'ACTIF',
          nombreMembresActuels: 18,
          nombreMembresMax: 60,
          volumeCollecteXaf: 3250000,
          abonnement: abo,
        },
        {
          groupeId: 'grp-demo-2',
          nom: 'Diaspora Solidarité Paris-Douala',
          codeInvitation: 'NJG-DIASP26',
          statutGroupe: 'ACTIF',
          nombreMembresActuels: 22,
          nombreMembresMax: 500,
          volumeCollecteXaf: 2900000,
          abonnement: {
            id: 'abo-demo-2',
            groupeId: 'grp-demo-2',
            groupeNom: 'Diaspora Solidarité Paris-Douala',
            planCode: 'FEDERATION',
            planLibelle: 'Fédération & Diaspora',
            cycle: 'ANNUEL',
            statut: 'ACTIF',
            prixXaf: 144000,
            limiteMembres: 500,
            autoRenouvellement: true,
          },
        },
        {
          groupeId: 'grp-demo-3',
          nom: 'Cercle Famille Bafoussam',
          codeInvitation: 'NJG-FAM26',
          statutGroupe: 'ACTIF',
          nombreMembresActuels: 8,
          nombreMembresMax: 15,
          volumeCollecteXaf: 700000,
          abonnement: {
            id: 'abo-demo-3',
            groupeId: 'grp-demo-3',
            groupeNom: 'Cercle Famille Bafoussam',
            planCode: 'GRATUIT',
            planLibelle: 'Découverte',
            cycle: 'MENSUEL',
            statut: 'ACTIF',
            prixXaf: 0,
            limiteMembres: 15,
            autoRenouvellement: false,
          },
        },
      ],
      factures,
    };
  }
}
