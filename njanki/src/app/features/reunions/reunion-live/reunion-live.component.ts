import {
  Component,
  ChangeDetectionStrategy,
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
import { AuthService } from '@core/services/auth.service';
import { DocumentPdfService } from '@core/services/document-pdf.service';
import { I18nService } from '@core/services/i18n.service';
import {
  ParamsPartageReunion,
  ReunionPartageService,
} from '@core/services/reunion-partage.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { Reunion, StatutPresence } from '@shared/models/reunion.model';
import { QrCodeCardComponent } from '@shared/ui/qr-code-card/qr-code-card.component';
import { StatusBadgeComponent } from '@shared/ui/status-badge/status-badge.component';
import { PenaltyModalComponent, SanctionFormValue } from '@shared/ui/penalty-modal/penalty-modal.component';

export interface LignePresenceEmargement {
  membreId: string;
  membreNom: string;
  statut: StatutPresence | 'NON_POINTE';
  heureArrivee?: string;
  motifAbsence?: string;
  procuration?: boolean;
  mandataireId?: string;
  mandataireNom?: string;
}

export interface QuorumCalcul {
  presents: number;
  retards: number;
  excuses: number;
  absents: number;
  procurations: number;
  nonPointes: number;
  totalMembres: number;
  effectifPresent: number;
  pourcentage: number;
  quorumAtteint: boolean;
}

const DEFAULT_ORDRE_JOUR_FR = [
  '1. Appel nominal et vérification du quorum',
  '2. Lecture et adoption du procès-verbal précédent',
  '3. Encaissement des cotisations (Pot, Secours, Réserve)',
  '4. Tirage et remise du pot du jour',
  '5. Divers et fixation de la prochaine séance',
].join('\n');

const DEFAULT_ORDRE_JOUR_EN = [
  '1. Roll call and quorum verification',
  '2. Review and approval of previous minutes',
  '3. Collection of contributions (Pot, Solidarity, Reserve)',
  '4. Rotating pot draw and disbursement',
  '5. Any other business and next meeting date',
].join('\n');

@Component({
  selector: 'app-reunion-live',
  standalone: true,
  imports: [CommonModule, RouterLink, QrCodeCardComponent, StatusBadgeComponent, PenaltyModalComponent],
  templateUrl: './reunion-live.component.html',
  styleUrl: './reunion-live.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReunionLiveComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly authService = inject(AuthService);
  private readonly documentPdfService = inject(DocumentPdfService);
  private readonly partageService = inject(ReunionPartageService);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);

  // F-37 : QR Code d'émargement express en salle (signé HMAC-SHA256)
  readonly afficherQrEmargement = signal<boolean>(false);
  readonly qrEmargementEnCours = signal<boolean>(false);
  readonly qrEmargementUrl = signal<string>('');
  readonly qrEmargementExpireLe = signal<string>('');

  readonly hasGroupes = this.tontineService.hasGroupes;
  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly reunionsDuGroupe = this.tontineService.reunionsDuGroupe;
  readonly membres = this.tontineService.membresGroupeActif;
  readonly roleActif = this.tontineService.roleActif;

  // Permissions RBAC alignées sur ReunionController (ms-gouvernance)
  readonly peutConduireSeance = computed<boolean>(() => {
    const role = this.roleActif();
    return role === 'PRESIDENT' || role === 'SECRETAIRE' || role === 'CREATEUR';
  });

  readonly peutSanctionner = computed<boolean>(() => {
    const role = this.roleActif();
    return role === 'PRESIDENT' || role === 'CREATEUR';
  });

  // Sélection de la séance affichée
  readonly selectedReunionId = signal<string | null>(null);

  readonly reunion = computed<Reunion | undefined>(() => {
    const liste = this.reunionsDuGroupe();
    if (liste.length === 0) {
      return undefined;
    }
    const selId = this.selectedReunionId();
    if (selId) {
      const trouvee = liste.find((r) => r.id === selId);
      if (trouvee) {
        return trouvee;
      }
    }
    return this.tontineService.prochaineReunion() || liste[0];
  });

  readonly estCloturee = computed<boolean>(() => {
    const statut = this.reunion()?.statut;
    return statut === 'TERMINEE' || statut === 'CLOTUREE' || statut === 'ANNULEE';
  });

  // Fusion de tous les membres du groupe avec le registre d'émargement de la séance
  readonly lignesPresence = computed<LignePresenceEmargement[]>(() => {
    const r = this.reunion();
    if (!r) {
      return [];
    }
    const parMembre = new Map<string, LignePresenceEmargement>();
    for (const m of this.membres()) {
      parMembre.set(m.id, {
        membreId: m.id,
        membreNom: `${m.prenom} ${m.nom}`.trim() || m.telephone,
        statut: 'NON_POINTE',
      });
    }
    for (const p of r.presences) {
      const statutNormalise: StatutPresence =
        p.statut === 'ABSENT_JUSTIFIE'
          ? 'EXCUSE'
          : p.statut === 'ABSENT_NON_JUSTIFIE'
            ? 'ABSENT'
            : p.statut;
      parMembre.set(p.membreId, {
        membreId: p.membreId,
        membreNom: p.membreNom || parMembre.get(p.membreId)?.membreNom || 'Membre',
        statut: statutNormalise,
        heureArrivee: p.heureArrivee,
        motifAbsence: p.motifAbsence,
        procuration: Boolean(p.procuration),
        mandataireId: p.mandataireId,
        mandataireNom: p.mandataireNom,
      });
    }
    return Array.from(parMembre.values());
  });

  // Calcul temps réel du quorum (>= 50 % présents, en retard ou représentés par procuration)
  readonly quorumStats = computed<QuorumCalcul>(() => {
    const lignes = this.lignesPresence();
    let presents = 0;
    let retards = 0;
    let excuses = 0;
    let absents = 0;
    let procurations = 0;
    let nonPointes = 0;

    for (const l of lignes) {
      if (l.statut === 'PRESENT') presents++;
      else if (l.statut === 'RETARD') retards++;
      else if (l.statut === 'EXCUSE' || l.statut === 'ABSENT_JUSTIFIE') {
        excuses++;
        if (l.procuration && l.mandataireId) {
          procurations++;
        }
      } else if (l.statut === 'ABSENT' || l.statut === 'ABSENT_NON_JUSTIFIE') absents++;
      else nonPointes++;
    }

    const totalMembres = lignes.length;
    const effectifPresent = presents + retards + procurations;
    const pourcentage =
      totalMembres > 0 ? Math.min(100, Math.round((effectifPresent / totalMembres) * 100)) : 0;

    return {
      presents,
      retards,
      excuses,
      absents,
      procurations,
      nonPointes,
      totalMembres,
      effectifPresent,
      pourcentage,
      quorumAtteint: totalMembres > 0 && pourcentage >= 50,
    };
  });

  // F-34 : Procurations & Représentation (Signal Form)
  readonly utilisateurId = computed<string>(() => this.authService.utilisateur().id);
  readonly procurationMembreCibleId = signal<string | null>(null);
  readonly procurationMandataireId = signal<string>('');
  readonly procurationMotif = signal<string>('');
  readonly procurationEnCours = signal<boolean>(false);

  readonly maProcurationActive = computed<LignePresenceEmargement | undefined>(() => {
    const uid = this.utilisateurId();
    if (!uid) {
      return undefined;
    }
    return this.lignesPresence().find((l) => l.membreId === uid && l.procuration && l.mandataireId);
  });

  readonly mandatairesDisponibles = computed(() => {
    const cibleId = this.procurationMembreCibleId();
    return this.membres().filter((m) => m.id !== cibleId);
  });

  // Formulaire Signal Form : Planifier une nouvelle séance
  readonly afficherFormPlanifier = signal<boolean>(false);
  readonly planTitre = signal<string>('');
  readonly planDate = signal<string>('');
  readonly planHeure = signal<string>('17:30');
  readonly planLieu = signal<string>('');
  readonly planHoteId = signal<string>('');
  readonly planOrdreJourTexte = signal<string>('');
  readonly planEnCours = signal<boolean>(false);

  readonly planFormValide = computed<boolean>(
    () => this.planTitre().trim().length >= 3 && this.planDate().trim().length >= 10
  );

  // Éditeur d'ordre du jour (Signal Form)
  readonly pointsOrdreEdition = signal<string[]>([]);
  readonly nouveauPointOrdre = signal<string>('');
  readonly ordreJourModifie = signal<boolean>(false);
  readonly pointsCoches = signal<ReadonlySet<number>>(new Set<number>());
  readonly ordreJourEnCours = signal<boolean>(false);

  readonly nbPointsTraites = computed<number>(() => this.pointsCoches().size);

  // Rapport / Procès-Verbal du Secrétaire (Signal Form)
  readonly compteRenduTexte = signal<string>('');
  readonly rapportEnCours = signal<boolean>(false);
  readonly confirmerCloture = signal<boolean>(false);

  // Actions diverses & feedback inline (zéro alert())
  readonly demarrageEnCours = signal<boolean>(false);
  readonly pdfEnCours = signal<boolean>(false);
  readonly showPenaltyModal = signal<boolean>(false);
  readonly apercuWhatsAppMode = signal<'CONVOCATION' | 'BILAN' | null>(null);
  readonly messageSucces = signal<string>('');
  readonly messageErreur = signal<string>('');

  readonly apercuMessageWhatsApp = computed<string>(() => {
    const mode = this.apercuWhatsAppMode();
    const params = this.construireParamsPartage();
    if (!mode || !params) {
      return '';
    }
    return mode === 'CONVOCATION'
      ? this.partageService.genererMessageConvocationWhatsApp(params)
      : this.partageService.genererMessageBilanWhatsApp(params);
  });

  private dernierIdSynchronise = '';
  private presencesChargeesIds = new Set<string>();

  constructor() {
    effect(() => {
      const r = this.reunion();
      if (!r) {
        return;
      }
      if (r.id !== this.dernierIdSynchronise) {
        this.dernierIdSynchronise = r.id;
        untracked(() => {
          this.compteRenduTexte.set(r.compteRenduRedige || '');
          this.pointsOrdreEdition.set([...r.ordreDuJour]);
          this.ordreJourModifie.set(false);
          this.pointsCoches.set(new Set<number>());
          this.confirmerCloture.set(false);
          if (!this.presencesChargeesIds.has(r.id)) {
            this.presencesChargeesIds.add(r.id);
            this.tontineService
              .chargerPresencesReunion(r.id)
              .pipe(takeUntilDestroyed(this.destroyRef))
              .subscribe();
          }
        });
      }
    });
  }

  selectionnerReunion(reunionId: string): void {
    this.selectedReunionId.set(reunionId);
    this.reinitialiserFeedback();
  }

  ouvrirFormPlanifier(): void {
    const g = this.groupe();
    const num = this.reunionsDuGroupe().length + 1;
    const aujourdHui = new Date().toISOString().substring(0, 10);
    this.planTitre.set(
      this.i18n.isEn()
        ? `Meeting #${num} — ${g.nom}`
        : `Séance #${num} — ${g.nom}`
    );
    this.planDate.set(aujourdHui);
    this.planHeure.set('17:30');
    this.planLieu.set(g.adresseSiegeFixe || (this.i18n.isEn() ? 'Group venue' : 'Siège de la tontine'));
    this.planHoteId.set('');
    this.planOrdreJourTexte.set(this.i18n.isEn() ? DEFAULT_ORDRE_JOUR_EN : DEFAULT_ORDRE_JOUR_FR);
    this.afficherFormPlanifier.set(true);
    this.reinitialiserFeedback();
  }

  fermerFormPlanifier(): void {
    this.afficherFormPlanifier.set(false);
  }

  onPlanTitreInput(event: Event): void {
    this.planTitre.set((event.target as HTMLInputElement).value);
  }

  onPlanDateInput(event: Event): void {
    this.planDate.set((event.target as HTMLInputElement).value);
  }

  onPlanHeureInput(event: Event): void {
    this.planHeure.set((event.target as HTMLInputElement).value);
  }

  onPlanLieuInput(event: Event): void {
    this.planLieu.set((event.target as HTMLInputElement).value);
  }

  onPlanHoteChange(event: Event): void {
    const hoteId = (event.target as HTMLSelectElement).value;
    this.planHoteId.set(hoteId);
    if (hoteId) {
      const hote = this.membres().find((m) => m.id === hoteId);
      if (hote) {
        const nomHote = `${hote.prenom} ${hote.nom}`.trim();
        this.planLieu.set(
          this.i18n.isEn() ? `Hosted by ${nomHote}` : `Domicile de ${nomHote}`
        );
      }
    }
  }

  onPlanOrdreJourInput(event: Event): void {
    this.planOrdreJourTexte.set((event.target as HTMLTextAreaElement).value);
  }

  soumettrePlanification(): void {
    const gid = this.groupe().id;
    if (!gid || !this.planFormValide() || this.planEnCours()) {
      return;
    }

    this.planEnCours.set(true);
    this.reinitialiserFeedback();

    const points = this.planOrdreJourTexte()
      .split('\n')
      .map((l) => l.trim())
      .filter((l) => l.length > 0);

    this.tontineService
      .planifierReunion(gid, {
        titre: this.planTitre(),
        dateReunion: this.planDate(),
        heureDebut: this.planHeure(),
        lieuAdresse: this.planLieu(),
        typeSiege: this.groupe().typeSiege,
        hoteMembreId: this.planHoteId() || undefined,
        ordreDuJour: points,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.planEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
          this.afficherFormPlanifier.set(false);
          if (res.reunion) {
            this.selectedReunionId.set(res.reunion.id);
          }
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  ouvrirSeanceEnDirect(): void {
    const r = this.reunion();
    if (!r || !this.peutConduireSeance() || this.demarrageEnCours()) {
      return;
    }

    this.demarrageEnCours.set(true);
    this.reinitialiserFeedback();

    this.tontineService
      .demarrerReunion(r.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.demarrageEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  ouvrirQrEmargement(): void {
    const r = this.reunion();
    if (!r || !this.peutConduireSeance() || this.estCloturee() || this.qrEmargementEnCours()) {
      return;
    }
    this.qrEmargementEnCours.set(true);
    this.reinitialiserFeedback();

    this.tontineService
      .genererTokenQrEmargement(r.id, 240)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.qrEmargementEnCours.set(false);
        if (res.succes && res.urlRelative) {
          const origin = isPlatformBrowser(this.platformId)
            ? window.location.origin
            : 'https://njangi.kopsdev.com';
          this.qrEmargementUrl.set(`${origin}${res.urlRelative}`);
          this.qrEmargementExpireLe.set(res.expireLe || '');
          this.afficherQrEmargement.set(true);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  fermerQrEmargement(): void {
    this.afficherQrEmargement.set(false);
  }

  marquerPresence(membreId: string, statut: StatutPresence): void {
    const r = this.reunion();
    if (!r || !this.peutConduireSeance() || this.estCloturee()) {
      return;
    }
    this.tontineService.mettreAJourPresence(r.id, membreId, statut);
  }

  // ---- F-34 : Gestion des Procurations & Représentation (Diaspora / Absents excusés) ----

  ouvrirFormProcuration(membreId: string): void {
    this.procurationMembreCibleId.set(membreId);
    const existante = this.lignesPresence().find((l) => l.membreId === membreId);
    const candidats = this.membres().filter((m) => m.id !== membreId);
    this.procurationMandataireId.set(existante?.mandataireId || candidats[0]?.id || '');
    this.procurationMotif.set(
      existante?.motifAbsence || (this.i18n.isEn() ? 'Represented by proxy (Diaspora / Travel)' : 'Représenté par procuration (Diaspora / Déplacement)')
    );
    this.reinitialiserFeedback();
  }

  fermerFormProcuration(): void {
    this.procurationMembreCibleId.set(null);
  }

  onProcurationMandataireChange(event: Event): void {
    this.procurationMandataireId.set((event.target as HTMLSelectElement).value);
  }

  onProcurationMotifInput(event: Event): void {
    this.procurationMotif.set((event.target as HTMLInputElement).value);
  }

  validerProcuration(): void {
    const r = this.reunion();
    const membreId = this.procurationMembreCibleId();
    const mandataireId = this.procurationMandataireId();
    if (!r || !membreId || !mandataireId || this.procurationEnCours()) {
      return;
    }

    this.procurationEnCours.set(true);
    this.reinitialiserFeedback();

    this.tontineService
      .enregistrerProcuration(r.id, membreId, mandataireId, this.procurationMotif())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.procurationEnCours.set(false);
        if (res.succes) {
          this.procurationMembreCibleId.set(null);
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  revoquerProcuration(membreId: string): void {
    const r = this.reunion();
    if (!r || this.procurationEnCours()) {
      return;
    }
    this.procurationEnCours.set(true);
    this.reinitialiserFeedback();

    this.tontineService
      .annulerProcuration(r.id, membreId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.procurationEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  // Ordre du jour interactif
  basculerPointCoche(index: number): void {
    const copie = new Set(this.pointsCoches());
    if (copie.has(index)) {
      copie.delete(index);
    } else {
      copie.add(index);
    }
    this.pointsCoches.set(copie);
  }

  estPointCoche(index: number): boolean {
    return this.pointsCoches().has(index);
  }

  onNouveauPointInput(event: Event): void {
    this.nouveauPointOrdre.set((event.target as HTMLInputElement).value);
  }

  ajouterPointOrdre(): void {
    const texte = this.nouveauPointOrdre().trim();
    if (!texte) {
      return;
    }
    this.pointsOrdreEdition.update((list) => [...list, texte]);
    this.nouveauPointOrdre.set('');
    this.ordreJourModifie.set(true);
  }

  supprimerPointOrdre(index: number): void {
    this.pointsOrdreEdition.update((list) => list.filter((_, i) => i !== index));
    this.ordreJourModifie.set(true);
  }

  sauvegarderOrdreDuJour(): void {
    const r = this.reunion();
    if (!r || !this.peutConduireSeance() || this.ordreJourEnCours()) {
      return;
    }

    this.ordreJourEnCours.set(true);
    this.reinitialiserFeedback();

    this.tontineService
      .mettreAJourOrdreDuJour(r.id, this.pointsOrdreEdition())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.ordreJourEnCours.set(false);
        if (res.succes) {
          this.ordreJourModifie.set(false);
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  // Rapport / Procès-Verbal du Secrétaire
  onCompteRenduInput(event: Event): void {
    this.compteRenduTexte.set((event.target as HTMLTextAreaElement).value);
  }

  preremplirModelePv(): void {
    const r = this.reunion();
    const g = this.groupe();
    if (!r) {
      return;
    }
    const q = this.quorumStats();
    const procurationsListe = this.lignesPresence()
      .filter((l) => l.procuration && l.mandataireId)
      .map((l) => `- ${l.membreNom} représenté(e) par ${l.mandataireNom || 'Mandataire'}`)
      .join('\n');
    const points = this.pointsOrdreEdition();
    const pointsTexte =
      points.length > 0
        ? points.map((pt, idx) => `- ${pt.replace(/^\d+\.\s*/, '')} (${idx + 1}) : [Décision / Résolution]`).join('\n')
        : '- [Ajouter les délibérations et décisions de la séance]';

    const modele = this.i18n.isEn()
      ? [
          `OFFICIAL MINUTES — ${g.nom.toUpperCase()}`,
          `Meeting: ${r.titre}`,
          `Date & Time: ${r.dateReunion || 'N/A'} at ${r.heureDebut || '17:30'}`,
          `Venue: ${r.lieuAdresse}`,
          `Attendance & Quorum: ${q.presents} present, ${q.retards} late, ${q.excuses} excused, ${q.absents} absent (${q.pourcentage}% — ${q.quorumAtteint ? 'Quorum reached' : 'Quorum not reached'}).`,
          '',
          '1. DELIBERATIONS & RESOLUTIONS',
          pointsTexte,
          '',
          '2. FINANCIAL SUMMARY & POT',
          '- Contributions recorded: [Details]',
          '- Pot beneficiary of the day: [Member name]',
          '',
          '3. CLOSING',
          '- Next meeting date & host: [To be confirmed]',
          '- Drafted by the Secretary.',
        ].join('\n')
      : [
          `PROCÈS-VERBAL OFFICIEL — ${g.nom.toUpperCase()}`,
          `Séance : ${r.titre}`,
          `Date et heure : ${r.dateReunion || 'N/A'} à ${r.heureDebut || '17:30'}`,
          `Lieu / Siège : ${r.lieuAdresse}`,
          `Présences & Quorum : ${q.presents} présent(s), ${q.retards} retard(s), ${q.procurations} procuration(s), ${q.excuses} excusé(s), ${q.absents} absent(s) (${q.pourcentage} % — ${q.quorumAtteint ? 'Quorum atteint' : 'Quorum non atteint'}).`,
          ...(procurationsListe ? ['', 'PROCURATIONS ENREGISTRÉES :', procurationsListe] : []),
          '',
          '1. DÉLIBÉRATIONS & RÉSOLUTIONS',
          pointsTexte,
          '',
          '2. POINT FINANCIER & TOUR DE POT',
          '- Cotisations encaissées (Pot, Secours, Réserve) : [Détails]',
          '- Bénéficiaire du pot du jour : [Nom du membre]',
          '',
          '3. CLÔTURE DE LA SÉANCE',
          '- Date et hôte de la prochaine séance : [À préciser]',
          '- Rapport rédigé par le Secrétaire de séance.',
        ].join('\n');

    this.compteRenduTexte.set(modele);
  }

  enregistrerRapport(cloturer: boolean): void {
    const r = this.reunion();
    if (!r || !this.peutConduireSeance() || this.rapportEnCours()) {
      return;
    }

    this.rapportEnCours.set(true);
    this.reinitialiserFeedback();

    this.tontineService
      .enregistrerRapportReunion(r.id, this.compteRenduTexte(), cloturer)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.rapportEnCours.set(false);
        this.confirmerCloture.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  demanderConfirmationCloture(): void {
    this.confirmerCloture.set(true);
    this.reinitialiserFeedback();
  }

  annulerConfirmationCloture(): void {
    this.confirmerCloture.set(false);
  }

  telechargerPvPdf(): void {
    const r = this.reunion();
    if (!r || this.pdfEnCours()) {
      return;
    }
    if (this.authService.estModeDemo()) {
      window.print();
      return;
    }

    this.pdfEnCours.set(true);
    this.reinitialiserFeedback();

    this.documentPdfService
      .telechargerPvReunion(r.id, r.numeroOrdre)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.pdfEnCours.set(false);
        if (res.succes) {
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  ouvrirSanction(): void {
    this.showPenaltyModal.set(true);
  }

  // ---- F-33 : Partage WhatsApp 1-clic (Convocation / Bilan) & Calendrier .ics ----

  partagerWhatsApp(mode: 'CONVOCATION' | 'BILAN'): void {
    const params = this.construireParamsPartage();
    if (!params) {
      return;
    }
    const msg =
      mode === 'CONVOCATION'
        ? this.partageService.genererMessageConvocationWhatsApp(params)
        : this.partageService.genererMessageBilanWhatsApp(params);
    this.partageService.ouvrirDansWhatsApp(msg);
    this.messageSucces.set(
      mode === 'CONVOCATION'
        ? 'Convocation prête dans WhatsApp.'
        : 'Bilan de séance prêt dans WhatsApp.'
    );
  }

  basculerApercuWhatsApp(mode: 'CONVOCATION' | 'BILAN'): void {
    this.apercuWhatsAppMode.set(this.apercuWhatsAppMode() === mode ? null : mode);
  }

  copierMessageWhatsApp(mode: 'CONVOCATION' | 'BILAN'): void {
    const params = this.construireParamsPartage();
    if (!params) {
      return;
    }
    const msg =
      mode === 'CONVOCATION'
        ? this.partageService.genererMessageConvocationWhatsApp(params)
        : this.partageService.genererMessageBilanWhatsApp(params);
    const ok = this.partageService.copierTexte(msg);
    if (ok) {
      this.messageSucces.set(
        mode === 'CONVOCATION'
          ? 'Message de convocation copié ! Collez-le dans votre groupe WhatsApp.'
          : 'Message de bilan copié ! Collez-le dans votre groupe WhatsApp.'
      );
    } else {
      this.apercuWhatsAppMode.set(mode);
    }
  }

  telechargerCalendrierIcs(): void {
    const params = this.construireParamsPartage();
    if (!params) {
      return;
    }
    const filename = this.partageService.telechargerFichierIcs(params);
    this.messageSucces.set(
      this.i18n.isEn()
        ? `Calendar file ${filename} downloaded (Google Calendar / iPhone / Outlook).`
        : `Fichier calendrier ${filename} téléchargé (Google Calendar / iPhone / Outlook).`
    );
  }

  private construireParamsPartage(): ParamsPartageReunion | null {
    const r = this.reunion();
    if (!r) {
      return null;
    }
    const g = this.groupe();
    const pot = this.tontineService.potEnCours();
    const stats = this.tontineService.statsGroupeActif();
    const suivante = this.reunionsDuGroupe().find(
      (item) => item.id !== r.id && item.statut === 'PLANIFIEE'
    );

    return {
      groupe: g,
      reunion: r,
      ordreDuJour: this.pointsOrdreEdition(),
      quorum: this.quorumStats(),
      compteRendu: this.compteRenduTexte() || r.compteRenduRedige,
      totalCollecteXaf: r.totalCollecteSeanceXaf > 0 ? r.totalCollecteSeanceXaf : stats.totalCollecte,
      beneficiairePotNom: pot?.beneficiaireNom,
      prochaineSeanceDate: suivante?.dateReunion,
      prochaineSeanceLieu: suivante?.lieuAdresse,
      isEn: this.i18n.isEn(),
    };
  }

  fermerSanction(): void {
    this.showPenaltyModal.set(false);
  }

  appliquerSanction(val: SanctionFormValue): void {
    this.tontineService.appliquerSanction(val);
    this.showPenaltyModal.set(false);
    this.messageSucces.set(
      this.i18n.isEn()
        ? 'Penalty recorded and linked to the meeting.'
        : 'Sanction enregistrée avec succès.'
    );
  }

  private reinitialiserFeedback(): void {
    this.messageSucces.set('');
    this.messageErreur.set('');
  }
}
