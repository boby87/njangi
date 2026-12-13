import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  PLATFORM_ID,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, forkJoin, of } from 'rxjs';
import { AuthService } from '@core/services/auth.service';
import { DocumentPdfService } from '@core/services/document-pdf.service';
import { FiabiliteMembreService, ScoreFiabiliteMembre } from '@core/services/fiabilite-membre.service';
import { I18nService } from '@core/services/i18n.service';
import {
  BilanCassation,
  NjangiV2Service,
  PartMembreItem,
  PretCaisseItem,
  QuotePartCassation,
} from '@core/services/njangi-v2.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { Cotisation, TypeCotisation } from '@shared/models/cotisation.model';
import { ModePaiement } from '@shared/models/paiement.model';
import { StatutPresence } from '@shared/models/reunion.model';
import { AmountBadgeComponent } from '@shared/ui/amount-badge/amount-badge.component';
import { CarteMembreComponent } from '@shared/ui/carte-membre/carte-membre.component';
import { FiabiliteBadgeComponent } from '@shared/ui/fiabilite-badge/fiabilite-badge.component';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';
import { StatusBadgeComponent } from '@shared/ui/status-badge/status-badge.component';

type OngletMonEtat = 'COTISATIONS' | 'PAIEMENTS' | 'PENALITES' | 'PRESENCES' | 'PRETS_PARTS';
type FiltreCotisation = 'TOUTES' | 'A_PAYER' | 'PAYEES';

@Component({
  selector: 'app-mon-etat',
  standalone: true,
  imports: [
    CommonModule,
    RouterLink,
    AmountBadgeComponent,
    CarteMembreComponent,
    FiabiliteBadgeComponent,
    RoleBadgeComponent,
    StatusBadgeComponent,
  ],
  templateUrl: './mon-etat.component.html',
  styleUrl: './mon-etat.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MonEtatComponent {
  readonly tontineService = inject(TontineStateService);
  readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  private readonly njangiV2Service = inject(NjangiV2Service);
  private readonly fiabiliteService = inject(FiabiliteMembreService);
  private readonly documentPdfService = inject(DocumentPdfService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly platformId = inject(PLATFORM_ID);

  readonly utilisateur = this.authService.utilisateur;
  readonly estModeDemo = this.authService.estModeDemo;
  readonly hasGroupes = this.tontineService.hasGroupes;
  readonly groupe = this.tontineService.groupeActif;
  readonly roleActif = this.tontineService.roleActif;
  readonly sessionActive = this.tontineService.sessionActive;
  readonly bilan = this.tontineService.monBilanPersonnel;
  readonly mesCotisations = this.tontineService.mesCotisations;
  readonly mesPaiements = this.tontineService.mesPaiements;
  readonly mesPenalites = this.tontineService.mesPenalites;
  readonly mesPresences = this.tontineService.mesPresences;
  readonly mesToursPot = this.tontineService.mesToursPot;
  readonly monTourPot = this.tontineService.monTourPot;

  readonly ongletActif = signal<OngletMonEtat>('COTISATIONS');
  readonly filtreCotisation = signal<FiltreCotisation>('TOUTES');
  readonly afficherCarteMembre = signal<boolean>(false);

  readonly urlVerificationCarte = computed<string>(() => {
    const slug = this.groupe().slug || this.groupe().codeInvitation || this.groupe().id;
    const origin = isPlatformBrowser(this.platformId) ? window.location.origin : 'https://njangi.kopsdev.com';
    return `${origin}/tontine/${encodeURIComponent(slug)}?membre=${encodeURIComponent(this.utilisateur().id.slice(0, 8))}`;
  });

  basculerCarteMembre(): void {
    this.afficherCarteMembre.update((v) => !v);
  }
  readonly telechargementRecuId = signal<string | null>(null);
  readonly messageAction = signal<string>('');
  readonly dateEdition = new Date().toLocaleDateString('fr-FR', {
    day: '2-digit',
    month: 'long',
    year: 'numeric',
  });

  readonly cotisationsFiltrees = computed<Cotisation[]>(() => {
    const filtre = this.filtreCotisation();
    const list = this.mesCotisations();
    if (filtre === 'A_PAYER') {
      return list.filter((c) => c.statut !== 'PAYE');
    }
    if (filtre === 'PAYEES') {
      return list.filter((c) => c.statut === 'PAYE');
    }
    return list;
  });

  readonly tauxCotisationPersonnel = computed<number>(() => {
    const b = this.bilan();
    if (b.totalAttenduCotisationsXaf <= 0) {
      return 100;
    }
    return Math.min(100, Math.round((b.totalCotiseXaf / b.totalAttenduCotisationsXaf) * 100));
  });

  // Données Njangi V2 personnelles : parts (F-27), prêts sur caisse & Cassation (F-26)
  readonly partsGroupe = signal<PartMembreItem[]>([]);
  readonly pretsGroupe = signal<PretCaisseItem[]>([]);
  readonly cassationGroupe = signal<BilanCassation | null>(null);

  readonly maPart = computed<PartMembreItem | null>(() => {
    const uid = this.utilisateur().id;
    return this.partsGroupe().find((p) => p.membreId === uid) ?? null;
  });

  readonly monNombreParts = computed<number>(() => this.maPart()?.nombreParts ?? 1);

  readonly maQuotePartCassation = computed<QuotePartCassation | null>(() => {
    const uid = this.utilisateur().id;
    return this.cassationGroupe()?.repartitionMembres.find((q) => q.membreId === uid) ?? null;
  });

  readonly mesPrets = computed<PretCaisseItem[]>(() => {
    const uid = this.utilisateur().id;
    return this.pretsGroupe().filter((p) => p.emprunteurId === uid);
  });

  readonly monRestePretsXaf = computed<number>(() =>
    this.mesPrets()
      .filter((p) => p.statut === 'ACTIF' || p.statut === 'EN_RETARD')
      .reduce((sum, p) => sum + p.resteAPayerXaf, 0)
  );

  // F-38 : Indice Njangi (Score de Fiabilité & Discipline 0–100)
  readonly monScoreFiabilite = computed<ScoreFiabiliteMembre>(() => {
    const uid = this.utilisateur().id;
    const gid = this.groupe().id;
    return this.fiabiliteService.calculerScoreMembre(uid, {
      cotisations: this.tontineService.cotisations().filter((c) => c.groupeId === gid),
      penalites: this.tontineService.penalites().filter((p) => p.groupeId === gid),
      reunions: this.tontineService.reunionsDuGroupe(),
      prets: this.pretsGroupe(),
    });
  });

  constructor() {
    effect(() => {
      const grpId = this.groupe().id;
      untracked(() => {
        if (!grpId) {
          this.partsGroupe.set([]);
          this.pretsGroupe.set([]);
          this.cassationGroupe.set(null);
          return;
        }
        forkJoin({
          parts: this.njangiV2Service.listerParts(grpId).pipe(catchError(() => of([]))),
          prets: this.njangiV2Service.listerPrets(grpId).pipe(catchError(() => of([]))),
          cassation: this.njangiV2Service.calculerBilanCassation(grpId).pipe(catchError(() => of(null))),
        })
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe((res) => {
            this.partsGroupe.set(res.parts);
            this.pretsGroupe.set(res.prets);
            this.cassationGroupe.set(res.cassation);
          });
      });
    });
  }

  choisirOnglet(onglet: OngletMonEtat): void {
    this.ongletActif.set(onglet);
  }

  choisirFiltreCotisation(filtre: FiltreCotisation): void {
    this.filtreCotisation.set(filtre);
  }

  libelleTypeCotisation(type: TypeCotisation): string {
    const en = this.i18n.isEn();
    switch (type) {
      case 'ROTATIVE_POT':
        return en ? 'Rotating Pot' : 'Pot Rotatif';
      case 'SECOURS_DECES':
        return en ? 'Emergency / Relief Fund' : 'Caisse Secours & Deuil';
      case 'CAISSE_RESERVE':
        return en ? 'Reserve Fund' : 'Caisse de Réserve';
      case 'EVENEMENTIELLE':
        return en ? 'Event Collection' : 'Collecte Événementielle';
    }
  }

  libelleModePaiement(mode: ModePaiement): string {
    switch (mode) {
      case 'MTN_MOMO':
        return 'MTN MoMo';
      case 'ORANGE_MONEY':
        return 'Orange Money';
      case 'CARTE_BANCAIRE':
      case 'CARTE':
        return this.i18n.isEn() ? 'Diaspora Card (Stripe)' : 'Carte Diaspora (Stripe)';
      default:
        return this.i18n.isEn() ? 'Cash (Signed Receipt)' : 'Espèces (Reçu signé)';
    }
  }

  libellePresence(statut: StatutPresence): string {
    const en = this.i18n.isEn();
    switch (statut) {
      case 'PRESENT':
        return en ? 'Present' : 'Présent';
      case 'RETARD':
        return en ? 'Late' : 'En retard';
      case 'EXCUSE':
      case 'ABSENT_JUSTIFIE':
        return en ? 'Excused' : 'Excusé';
      default:
        return en ? 'Absent' : 'Absent';
    }
  }

  telechargerRecuPdf(paiementId: string, reference?: string): void {
    if (this.estModeDemo()) {
      this.messageAction.set(
        this.i18n.isEn()
          ? 'PDF receipts are available in live mode.'
          : 'Les reçus PDF certifiés sont disponibles en mode connecté.'
      );
      return;
    }
    this.telechargementRecuId.set(paiementId);
    this.documentPdfService
      .telechargerRecuPaiement(paiementId, reference)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.telechargementRecuId.set(null));
  }

  imprimerReleve(): void {
    if (isPlatformBrowser(this.platformId)) {
      window.print();
    }
  }

  exporterCsv(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    const b = this.bilan();
    const u = this.utilisateur();
    const g = this.groupe();
    const sep = ';';
    const esc = (val: string | number | undefined | null): string => {
      const s = String(val ?? '').replace(/"/g, '""');
      return `"${s}"`;
    };

    const lignes: string[] = [
      ['RELEVE PERSONNEL NJANGI', g.nom, this.dateEdition].map(esc).join(sep),
      ['Membre', `${u.prenom} ${u.nom}`, 'Role', this.roleActif()].map(esc).join(sep),
      '',
      ['SYNTHESE FINANCIERE', 'Montant (XAF)'].map(esc).join(sep),
      ['Total cotise', b.totalCotiseXaf].map(esc).join(sep),
      ['  - Pot rotatif', b.totalPotCotiseXaf].map(esc).join(sep),
      ['  - Caisse Secours / Deces', b.totalSecoursCotiseXaf].map(esc).join(sep),
      ['  - Caisse Reserve', b.totalReserveCotiseXaf].map(esc).join(sep),
      ['  - Collectes Evenementielles', b.totalEvenementielCotiseXaf].map(esc).join(sep),
      ['Reste cotisations a payer', b.resteCotisationsXaf].map(esc).join(sep),
      ['Penalites dues', b.totalPenalitesDuesXaf].map(esc).join(sep),
      ['Penalites reglees', b.totalPenalitesPayeesXaf].map(esc).join(sep),
      ['RESTE TOTAL A REGULARISER', b.resteTotalAPayerXaf].map(esc).join(sep),
      ['Pot recu', b.potRecuXaf].map(esc).join(sep),
      ['Pot attendu', b.potAttenduXaf].map(esc).join(sep),
      ['Taux assiduite (%)', b.tauxAssiduitePct].map(esc).join(sep),
      '',
      ['MES COTISATIONS', 'Type', 'Attendu (XAF)', 'Paye (XAF)', 'Statut', 'Echeance', 'Date paiement']
        .map(esc)
        .join(sep),
      ...this.mesCotisations().map((c) =>
        [
          c.id,
          this.libelleTypeCotisation(c.typeCotisation),
          c.montantAttenduXaf,
          c.montantPayeXaf,
          c.statut,
          c.dateEcheance,
          c.datePaiement ?? '',
        ]
          .map(esc)
          .join(sep)
      ),
      '',
      ['MES PAIEMENTS', 'Date', 'Mode', 'Type', 'Montant (XAF)', 'Statut', 'Reference']
        .map(esc)
        .join(sep),
      ...this.mesPaiements().map((p) =>
        [
          p.id,
          p.datePaiement,
          this.libelleModePaiement(p.modePaiement),
          this.libelleTypeCotisation(p.typeCotisation),
          p.montantXaf,
          p.statut,
          p.referenceTransaction ?? '',
        ]
          .map(esc)
          .join(sep)
      ),
      '',
      ['MES PENALITES', 'Date', 'Infraction', 'Motif', 'Montant (XAF)', 'Statut']
        .map(esc)
        .join(sep),
      ...this.mesPenalites().map((p) =>
        [p.id, p.dateApplication, p.typeInfraction, p.motif, p.montantXaf, p.statut]
          .map(esc)
          .join(sep)
      ),
      '',
      ['MES PRESENCES', 'Date', 'Reunion', 'Lieu', 'Statut', 'Heure arrivee']
        .map(esc)
        .join(sep),
      ...this.mesPresences().map((pr) =>
        [
          pr.reunionId,
          pr.dateReunion,
          pr.titre,
          pr.lieuAdresse,
          this.libellePresence(pr.statutPresence),
          pr.heureArrivee ?? '',
        ]
          .map(esc)
          .join(sep)
      ),
    ];

    const blob = new Blob(['\uFEFF' + lignes.join('\n')], {
      type: 'text/csv;charset=utf-8;',
    });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    const dateSlug = new Date().toISOString().slice(0, 10);
    link.href = url;
    link.download = `mon-releve-njangi-${dateSlug}.csv`;
    link.click();
    URL.revokeObjectURL(url);

    this.messageAction.set(
      this.i18n.isEn()
        ? 'Personal statement exported to CSV (Excel).'
        : 'Votre relevé personnel a été téléchargé au format CSV (Excel).'
    );
  }
}
