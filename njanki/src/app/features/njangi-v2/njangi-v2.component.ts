import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, forkJoin, of } from 'rxjs';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import {
  BilanCassation,
  EncherePotItem,
  NjangiV2Service,
  PartMembreItem,
  PretCaisseItem,
} from '@core/services/njangi-v2.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { FiabiliteMembreService, ScoreFiabiliteMembre } from '@core/services/fiabilite-membre.service';
import { DroitsForfaitGroupe, SaasService } from '@core/services/saas.service';
import { AmountBadgeComponent } from '@shared/ui/amount-badge/amount-badge.component';
import { FiabiliteBadgeComponent } from '@shared/ui/fiabilite-badge/fiabilite-badge.component';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';
import { SaasUpgradeBannerComponent } from '@shared/ui/saas-upgrade-banner/saas-upgrade-banner.component';
import { SecoursTabComponent } from './secours-tab/secours-tab.component';

export type OngletNjangiV2 = 'PRETS' | 'PARTS' | 'ENCHERES' | 'SECOURS';

export interface MembreOption {
  id: string;
  nomComplet: string;
}

@Component({
  selector: 'app-njangi-v2',
  standalone: true,
  imports: [CommonModule, RouterLink, AmountBadgeComponent, FiabiliteBadgeComponent, RoleBadgeComponent, SaasUpgradeBannerComponent, SecoursTabComponent],
  templateUrl: './njangi-v2.component.html',
  styleUrl: './njangi-v2.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NjangiV2Component {
  private readonly njangiV2Service = inject(NjangiV2Service);
  private readonly fiabiliteService = inject(FiabiliteMembreService);
  readonly saasService = inject(SaasService);
  readonly tontineService = inject(TontineStateService);
  readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  private readonly destroyRef = inject(DestroyRef);

  readonly hasGroupes = this.tontineService.hasGroupes;
  readonly groupe = this.tontineService.groupeActif;
  readonly roleActif = this.tontineService.roleActif;
  readonly sessionActive = this.tontineService.sessionActive;
  readonly utilisateur = this.authService.utilisateur;

  readonly peutGererBureau = computed<boolean>(() => {
    const role = this.roleActif();
    return role === 'PRESIDENT' || role === 'TRESORIER' || role === 'CREATEUR';
  });

  // Droits SaaS effectifs du groupe actif (F-35b)
  readonly droitsForfait = signal<DroitsForfaitGroupe | null>(null);
  readonly accesNjangiV2 = computed<boolean>(() => {
    const d = this.droitsForfait() ?? this.saasService.droitsGroupeActif();
    return d ? d.accesNjangiV2 : true;
  });
  readonly planLibelleActuel = computed<string>(() => {
    const d = this.droitsForfait() ?? this.saasService.droitsGroupeActif();
    return d?.planLibelle || 'Découverte';
  });
  readonly forfaitEstExpire = computed<boolean>(() => {
    const d = this.droitsForfait() ?? this.saasService.droitsGroupeActif();
    return Boolean(d?.estExpire);
  });
  readonly peutCreerNjangiV2 = computed<boolean>(
    () => this.peutGererBureau() && this.accesNjangiV2()
  );

  readonly membresDisponibles = computed<MembreOption[]>(() => {
    const duGroupe = this.tontineService.membresGroupeActif();
    const source = duGroupe.length > 0 ? duGroupe : this.tontineService.membres();
    return source.map((m) => ({
      id: m.id,
      nomComplet: `${m.prenom} ${m.nom}`.trim(),
    }));
  });

  readonly cotisationBaseGroupe = computed<number>(() => {
    return this.groupe().montantCotisationBaseXaf ?? 25000;
  });

  // Navigation & état global
  readonly ongletActif = signal<OngletNjangiV2>('PRETS');
  readonly chargement = signal<boolean>(false);
  readonly actionEnCours = signal<boolean>(false);
  readonly messageSucces = signal<string>('');
  readonly messageErreur = signal<string>('');

  // Données chargées
  readonly parts = signal<PartMembreItem[]>([]);
  readonly prets = signal<PretCaisseItem[]>([]);
  readonly cassation = signal<BilanCassation | null>(null);
  readonly encheres = signal<EncherePotItem[]>([]);

  // KPIs dérivés
  readonly totalPartsActives = computed<number>(() =>
    this.parts().reduce((sum, p) => sum + p.nombreParts, 0)
  );
  readonly pretsActifsCount = computed<number>(() =>
    this.prets().filter((p) => p.statut === 'ACTIF' || p.statut === 'EN_RETARD').length
  );
  readonly encheresOuvertesCount = computed<number>(() =>
    this.encheres().filter((e) => e.statut === 'OUVERTE').length
  );

  // =========================================================================
  // SIGNAL FORM 1 — F-26 : ACCORDER UN PRÊT SUR LA CAISSE
  // =========================================================================
  readonly pretEmprunteurId = signal<string>('');
  readonly pretGarantNom = signal<string>('');
  readonly pretMontantStr = signal<string>('100000');
  readonly pretTauxStr = signal<string>('5');
  readonly pretDureeStr = signal<string>('3');
  readonly pretMotif = signal<string>('');

  readonly pretPrincipal = computed<number>(() => {
    const n = Number(this.pretMontantStr());
    return Number.isFinite(n) && n > 0 ? Math.round(n) : 0;
  });
  readonly pretTaux = computed<number>(() => {
    const n = Number(this.pretTauxStr());
    return Number.isFinite(n) && n >= 0 ? n : 0;
  });
  readonly pretDuree = computed<number>(() => {
    const n = Number(this.pretDureeStr());
    return Number.isFinite(n) && n >= 1 ? Math.round(n) : 0;
  });
  readonly pretInteretsEstimes = computed<number>(() =>
    Math.round((this.pretPrincipal() * this.pretTaux() * this.pretDuree()) / 100)
  );
  readonly pretTotalDuEstime = computed<number>(() =>
    this.pretPrincipal() + this.pretInteretsEstimes()
  );
  readonly pretFormValide = computed<boolean>(
    () =>
      this.pretEmprunteurId().trim().length > 0 &&
      this.pretPrincipal() >= 1000 &&
      this.pretTaux() >= 0 &&
      this.pretTaux() <= 50 &&
      this.pretDuree() >= 1 &&
      this.pretDuree() <= 24
  );

  // F-38 : Fiche de fiabilité en direct de l'emprunteur sélectionné (aide à la décision Bureau)
  readonly fiabiliteEmprunteurSelectionne = computed<ScoreFiabiliteMembre | null>(() => {
    const empId = this.pretEmprunteurId().trim();
    const gid = this.groupe().id;
    if (!empId || !gid) {
      return null;
    }
    return this.fiabiliteService.calculerScoreMembre(empId, {
      cotisations: this.tontineService.cotisations().filter((c) => c.groupeId === gid),
      penalites: this.tontineService.penalites().filter((p) => p.groupeId === gid),
      reunions: this.tontineService.reunionsDuGroupe(),
      prets: this.prets(),
    });
  });

  // Remboursement inline d'un prêt sélectionné
  readonly pretRemboursementId = signal<string | null>(null);
  readonly pretRemboursementMontantStr = signal<string>('');

  // =========================================================================
  // SIGNAL FORM 2 — F-27 : PARTS MULTIPLES & DEMI-PARTS
  // =========================================================================
  readonly partMembreId = signal<string>('');
  readonly partNombreStr = signal<string>('1');
  readonly partCoTitulaire = signal<string>('');
  readonly partObservations = signal<string>('');

  readonly partNombre = computed<number>(() => {
    const n = Number(this.partNombreStr());
    return Number.isFinite(n) ? n : 0;
  });
  readonly partEstDemiOuMultipleValide = computed<boolean>(() => {
    const n = this.partNombre();
    return n >= 0.5 && n <= 10 && Math.abs((n * 2) - Math.round(n * 2)) < 0.0001;
  });
  readonly partCotisationCalculee = computed<number>(() =>
    Math.round(this.cotisationBaseGroupe() * this.partNombre())
  );
  readonly partFormValide = computed<boolean>(
    () => this.partMembreId().trim().length > 0 && this.partEstDemiOuMultipleValide()
  );

  // =========================================================================
  // SIGNAL FORM 3 — F-28 : ENCHÈRES / VENTE DE LA BOUFFE
  // =========================================================================
  readonly enchereLibelle = signal<string>('');
  readonly encherePotStr = signal<string>('500000');
  readonly enchereMiseMinStr = signal<string>('15000');

  readonly encherePotMontant = computed<number>(() => {
    const n = Number(this.encherePotStr());
    return Number.isFinite(n) && n > 0 ? Math.round(n) : 0;
  });
  readonly enchereMiseMinMontant = computed<number>(() => {
    const n = Number(this.enchereMiseMinStr());
    return Number.isFinite(n) && n >= 0 ? Math.round(n) : 0;
  });
  readonly enchereFormValide = computed<boolean>(
    () =>
      this.enchereLibelle().trim().length >= 3 &&
      this.encherePotMontant() >= 1000 &&
      this.enchereMiseMinMontant() < this.encherePotMontant()
  );

  // Saisie d'une offre par enchère (Record<enchereId, montantStr>)
  readonly offresSaisies = signal<Record<string, string>>({});

  readonly presetsParts: readonly number[] = [0.5, 1, 1.5, 2, 3, 4];

  constructor() {
    effect(() => {
      const grp = this.groupe();
      const membres = this.membresDisponibles();
      untracked(() => {
        if (membres.length > 0) {
          if (!this.pretEmprunteurId()) {
            this.pretEmprunteurId.set(membres[0].id);
          }
          if (!this.partMembreId()) {
            this.partMembreId.set(membres[0].id);
          }
        }
        if (grp.id) {
          this.chargerDonnees(grp.id);
          this.saasService
            .chargerDroitsGroupe(grp.id)
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe((d) => this.droitsForfait.set(d));
        }
      });
    });
  }

  choisirOnglet(onglet: OngletNjangiV2): void {
    this.ongletActif.set(onglet);
    this.effacerMessages();
  }

  chargerDonnees(groupeId: string): void {
    this.chargement.set(true);
    forkJoin({
      parts: this.njangiV2Service.listerParts(groupeId).pipe(catchError(() => of([]))),
      prets: this.njangiV2Service.listerPrets(groupeId).pipe(catchError(() => of([]))),
      cassation: this.njangiV2Service.calculerBilanCassation(groupeId).pipe(catchError(() => of(null))),
      encheres: this.njangiV2Service.listerEncheres(groupeId).pipe(catchError(() => of([]))),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.parts.set(res.parts);
          this.prets.set(res.prets);
          this.cassation.set(res.cassation);
          this.encheres.set(res.encheres);
          this.chargement.set(false);
        },
        error: () => {
          this.chargement.set(false);
        },
      });
  }

  // ---- Handlers F-26 : Prêts & Cassation ----

  onPretEmprunteurChange(event: Event): void {
    this.pretEmprunteurId.set((event.target as HTMLSelectElement).value);
  }

  onPretGarantInput(event: Event): void {
    this.pretGarantNom.set((event.target as HTMLInputElement).value);
  }

  onPretMontantInput(event: Event): void {
    this.pretMontantStr.set((event.target as HTMLInputElement).value);
  }

  onPretTauxInput(event: Event): void {
    this.pretTauxStr.set((event.target as HTMLInputElement).value);
  }

  onPretDureeInput(event: Event): void {
    this.pretDureeStr.set((event.target as HTMLInputElement).value);
  }

  onPretMotifInput(event: Event): void {
    this.pretMotif.set((event.target as HTMLInputElement).value);
  }

  soumettrePret(event: Event): void {
    event.preventDefault();
    this.effacerMessages();
    if (!this.peutGererBureau() || !this.pretFormValide()) {
      return;
    }
    const grp = this.groupe();
    const emprunteur = this.membresDisponibles().find((m) => m.id === this.pretEmprunteurId());
    if (!grp.id || !emprunteur) {
      return;
    }

    this.actionEnCours.set(true);
    this.njangiV2Service
      .accorderPret({
        groupeId: grp.id,
        sessionId: this.sessionActive()?.id ?? null,
        emprunteurId: emprunteur.id,
        emprunteurNom: emprunteur.nomComplet,
        garantNom: this.pretGarantNom().trim() || null,
        montantPrincipalXaf: this.pretPrincipal(),
        tauxInteretMensuel: this.pretTaux(),
        dureeMois: this.pretDuree(),
        motif: this.pretMotif().trim() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.actionEnCours.set(false);
          this.pretMotif.set('');
          this.pretGarantNom.set('');
          this.messageSucces.set(
            this.i18n.isEn()
              ? 'Treasury loan granted successfully.'
              : 'Prêt sur la caisse accordé avec succès.'
          );
          this.chargerDonnees(grp.id);
        },
        error: (err: Error) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(err.message);
        },
      });
  }

  ouvrirRemboursement(pret: PretCaisseItem): void {
    this.pretRemboursementId.set(pret.id);
    this.pretRemboursementMontantStr.set(String(pret.resteAPayerXaf));
    this.effacerMessages();
  }

  annulerRemboursement(): void {
    this.pretRemboursementId.set(null);
    this.pretRemboursementMontantStr.set('');
  }

  onRemboursementMontantInput(event: Event): void {
    this.pretRemboursementMontantStr.set((event.target as HTMLInputElement).value);
  }

  confirmerRemboursement(pret: PretCaisseItem): void {
    this.effacerMessages();
    const montant = Math.round(Number(this.pretRemboursementMontantStr()));
    if (!Number.isFinite(montant) || montant < 100 || montant > pret.resteAPayerXaf) {
      this.messageErreur.set(
        this.i18n.isEn()
          ? `Repayment must be between 100 and ${pret.resteAPayerXaf.toLocaleString('fr-FR')} XAF.`
          : `Le remboursement doit être compris entre 100 et ${pret.resteAPayerXaf.toLocaleString('fr-FR')} XAF.`
      );
      return;
    }

    this.actionEnCours.set(true);
    this.njangiV2Service
      .rembourserPret(pret.id, montant)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.actionEnCours.set(false);
          this.annulerRemboursement();
          this.messageSucces.set(
            this.i18n.isEn()
              ? 'Repayment recorded in ledger.'
              : 'Remboursement enregistré dans la caisse.'
          );
          this.chargerDonnees(this.groupe().id);
        },
        error: (err: Error) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(err.message);
        },
      });
  }

  // ---- Handlers F-27 : Parts & Demi-parts ----

  onPartMembreChange(event: Event): void {
    this.partMembreId.set((event.target as HTMLSelectElement).value);
  }

  onPartNombreInput(event: Event): void {
    this.partNombreStr.set((event.target as HTMLInputElement).value);
  }

  choisirPresetPart(valeur: number): void {
    this.partNombreStr.set(String(valeur));
  }

  onPartCoTitulaireInput(event: Event): void {
    this.partCoTitulaire.set((event.target as HTMLInputElement).value);
  }

  onPartObservationsInput(event: Event): void {
    this.partObservations.set((event.target as HTMLInputElement).value);
  }

  selectionnerPartPourEdition(part: PartMembreItem): void {
    this.partMembreId.set(part.membreId);
    this.partNombreStr.set(String(part.nombreParts));
    this.partCoTitulaire.set(part.coTitulaireNom ?? '');
    this.partObservations.set(part.observations ?? '');
  }

  soumettrePart(event: Event): void {
    event.preventDefault();
    this.effacerMessages();
    if (!this.peutGererBureau() || !this.partFormValide()) {
      return;
    }
    const grp = this.groupe();
    const membre = this.membresDisponibles().find((m) => m.id === this.partMembreId());
    if (!grp.id || !membre) {
      return;
    }

    this.actionEnCours.set(true);
    this.njangiV2Service
      .definirPart(grp.id, {
        membreId: membre.id,
        membreNom: membre.nomComplet,
        sessionId: this.sessionActive()?.id ?? null,
        nombreParts: this.partNombre(),
        coTitulaireNom: this.partCoTitulaire().trim() || null,
        observations: this.partObservations().trim() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.actionEnCours.set(false);
          this.partCoTitulaire.set('');
          this.partObservations.set('');
          this.messageSucces.set(
            this.i18n.isEn()
              ? 'Member shares saved and Cassation weights updated.'
              : 'Nombre de parts enregistré et quote-part Cassation mise à jour.'
          );
          this.chargerDonnees(grp.id);
        },
        error: (err: Error) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(err.message);
        },
      });
  }

  // ---- Handlers F-28 : Enchères / Vente de la bouffe ----

  onEnchereLibelleInput(event: Event): void {
    this.enchereLibelle.set((event.target as HTMLInputElement).value);
  }

  onEncherePotInput(event: Event): void {
    this.encherePotStr.set((event.target as HTMLInputElement).value);
  }

  onEnchereMiseMinInput(event: Event): void {
    this.enchereMiseMinStr.set((event.target as HTMLInputElement).value);
  }

  soumettreOuvertureEnchere(event: Event): void {
    event.preventDefault();
    this.effacerMessages();
    if (!this.peutGererBureau() || !this.enchereFormValide()) {
      return;
    }
    const grp = this.groupe();
    if (!grp.id) {
      return;
    }

    this.actionEnCours.set(true);
    this.njangiV2Service
      .ouvrirEnchere({
        groupeId: grp.id,
        sessionId: this.sessionActive()?.id ?? null,
        libelle: this.enchereLibelle().trim(),
        montantPotXaf: this.encherePotMontant(),
        miseMinimaleXaf: this.enchereMiseMinMontant(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.actionEnCours.set(false);
          this.enchereLibelle.set('');
          this.messageSucces.set(
            this.i18n.isEn()
              ? 'Live pot auction opened.'
              : 'Vente aux enchères ouverte sur le pot du jour.'
          );
          this.chargerDonnees(grp.id);
        },
        error: (err: Error) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(err.message);
        },
      });
  }

  valeurOffrePour(enchere: EncherePotItem): string {
    const existante = this.offresSaisies()[enchere.id];
    if (existante !== undefined) {
      return existante;
    }
    const suggestion = Math.max(enchere.miseMinimaleXaf, enchere.meilleureOffreXaf + 5000);
    return String(suggestion);
  }

  onOffreInput(enchereId: string, event: Event): void {
    const val = (event.target as HTMLInputElement).value;
    this.offresSaisies.update((mapVal) => ({ ...mapVal, [enchereId]: val }));
  }

  estOffreValide(enchere: EncherePotItem): boolean {
    const montant = Math.round(Number(this.valeurOffrePour(enchere)));
    return (
      Number.isFinite(montant) &&
      montant >= enchere.miseMinimaleXaf &&
      montant > enchere.meilleureOffreXaf &&
      montant < enchere.montantPotXaf
    );
  }

  placerEnchere(enchere: EncherePotItem): void {
    this.effacerMessages();
    const montant = Math.round(Number(this.valeurOffrePour(enchere)));
    if (!this.estOffreValide(enchere)) {
      this.messageErreur.set(
        this.i18n.isEn()
          ? 'Your bid must exceed the current highest bid and stay below the pot amount.'
          : "Votre enchère doit dépasser l'offre actuelle et rester inférieure au montant du pot."
      );
      return;
    }

    const user = this.utilisateur();
    const nomComplet = `${user.prenom} ${user.nom}`.trim() || 'Membre';

    this.actionEnCours.set(true);
    this.njangiV2Service
      .placerOffre(enchere.id, {
        membreId: user.id,
        membreNom: nomComplet,
        montantOffreXaf: montant,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.actionEnCours.set(false);
          this.offresSaisies.update((mapVal) => {
            const copy = { ...mapVal };
            delete copy[enchere.id];
            return copy;
          });
          this.messageSucces.set(
            this.i18n.isEn()
              ? `Bid of ${montant.toLocaleString('fr-FR')} XAF placed!`
              : `Enchère de ${montant.toLocaleString('fr-FR')} XAF enregistrée !`
          );
          this.chargerDonnees(this.groupe().id);
        },
        error: (err: Error) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(err.message);
        },
      });
  }

  adjuger(enchere: EncherePotItem): void {
    this.effacerMessages();
    if (!this.peutGererBureau() || !enchere.meilleurEncherisseurId) {
      return;
    }
    this.actionEnCours.set(true);
    this.njangiV2Service
      .adjugerEnchere(enchere.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.actionEnCours.set(false);
          this.messageSucces.set(
            this.i18n.isEn()
              ? 'Pot awarded to the highest bidder! Auction interest added to Cassation.'
              : 'Pot adjugé au meilleur enchérisseur ! Les intérêts sont versés à la caisse de Cassation.'
          );
          this.chargerDonnees(this.groupe().id);
        },
        error: (err: Error) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(err.message);
        },
      });
  }

  cotisationPourParts(nombreParts: number): number {
    return Math.round(this.cotisationBaseGroupe() * nombreParts);
  }

  libelleStatutPret(statut: string): string {
    const en = this.i18n.isEn();
    switch (statut) {
      case 'ACTIF':
        return en ? 'Active' : 'En cours';
      case 'REMBOURSE':
        return en ? 'Repaid' : 'Soldé';
      case 'EN_RETARD':
        return en ? 'Overdue' : 'En retard';
      default:
        return en ? 'Cancelled' : 'Annulé';
    }
  }

  private effacerMessages(): void {
    this.messageSucces.set('');
    this.messageErreur.set('');
  }
}
