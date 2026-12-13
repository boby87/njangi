import {
  Component,
  DestroyRef,
  PLATFORM_ID,
  computed,
  effect,
  inject,
  signal,
  untracked,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import {
  DemandeAdhesionItem,
  TontineStateService,
} from '@core/services/tontine-state.service';
import { DocumentPdfService } from '@core/services/document-pdf.service';
import { FiabiliteMembreService, ScoreFiabiliteMembre } from '@core/services/fiabilite-membre.service';
import { I18nService } from '@core/services/i18n.service';
import { DroitsForfaitGroupe, SaasService } from '@core/services/saas.service';
import { SondageItem, SondageService } from '@core/services/sondage.service';
import { FrequenceReunion, TypeSiege } from '@shared/models/groupe.model';
import { FiabiliteBadgeComponent } from '@shared/ui/fiabilite-badge/fiabilite-badge.component';
import { QrCodeCardComponent } from '@shared/ui/qr-code-card/qr-code-card.component';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';
import { SaasUpgradeBannerComponent } from '@shared/ui/saas-upgrade-banner/saas-upgrade-banner.component';
import { ImportExcelTabComponent } from './import-excel-tab/import-excel-tab.component';

@Component({
  selector: 'app-groupe-detail',
  standalone: true,
  imports: [CommonModule, RouterLink, FiabiliteBadgeComponent, QrCodeCardComponent, RoleBadgeComponent, SaasUpgradeBannerComponent, ImportExcelTabComponent],
  templateUrl: './groupe-detail.component.html',
  styleUrl: './groupe-detail.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GroupeDetailComponent {
  readonly tontineService = inject(TontineStateService);
  readonly saasService = inject(SaasService);
  readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  private readonly sondageService = inject(SondageService);
  private readonly fiabiliteService = inject(FiabiliteMembreService);
  private readonly documentPdfService = inject(DocumentPdfService);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly mandat = this.tontineService.mandatActif;
  readonly membres = this.tontineService.membresGroupeActif;
  readonly roleActif = this.tontineService.roleActif;

  readonly peutGererGroupe = computed<boolean>(() => {
    const r = this.roleActif();
    return r === 'PRESIDENT' || r === 'CREATEUR';
  });

  readonly peutApprouverMembres = computed<boolean>(() => {
    const r = this.roleActif();
    return r === 'PRESIDENT' || r === 'CREATEUR' || r === 'SECRETAIRE';
  });

  readonly peutGererSession = computed<boolean>(() => {
    const r = this.roleActif();
    return r === 'PRESIDENT' || r === 'TRESORIER' || r === 'CREATEUR';
  });

  // Droits & quotas SaaS du groupe actif (F-35b)
  readonly droitsForfait = signal<DroitsForfaitGroupe | null>(null);
  readonly limiteMembresForfait = computed<number>(() => {
    const d = this.droitsForfait() ?? this.saasService.droitsGroupeActif();
    return d?.limiteMembres || 15;
  });
  readonly effectifActuelGroupe = computed<number>(
    () => this.membres().length || this.groupe().nombreMembresActuels || 0
  );
  readonly quotaMembresAtteint = computed<boolean>(
    () => this.effectifActuelGroupe() >= this.limiteMembresForfait()
  );
  readonly quotaMembresProche = computed<boolean>(() => {
    const lim = this.limiteMembresForfait();
    return lim > 0 && this.effectifActuelGroupe() / lim >= 0.85;
  });
  readonly accesImportExcel = computed<boolean>(() => {
    const d = this.droitsForfait() ?? this.saasService.droitsGroupeActif();
    return d ? d.accesImportExcel : true;
  });
  readonly accesSondages = computed<boolean>(() => {
    const d = this.droitsForfait() ?? this.saasService.droitsGroupeActif();
    return d ? d.accesSondages : true;
  });
  readonly planLibelleActuel = computed<string>(() => {
    const d = this.droitsForfait() ?? this.saasService.droitsGroupeActif();
    return d?.planLibelle || 'Découverte';
  });
  readonly forfaitEstExpire = computed<boolean>(() => {
    const d = this.droitsForfait() ?? this.saasService.droitsGroupeActif();
    return Boolean(d?.estExpire);
  });

  // F-38 : Indice Njangi (Score de fiabilité 0–100) par membre & tri rapide Bureau
  readonly triMembres = signal<'NOM' | 'SCORE_DESC' | 'SCORE_ASC'>('NOM');

  readonly scoresMembresMap = computed<Record<string, ScoreFiabiliteMembre>>(() => {
    const gid = this.groupe().id;
    const ids = this.membres().map((m) => m.id);
    if (!gid || ids.length === 0) {
      return {};
    }
    return this.fiabiliteService.calculerScoresMap(ids, {
      cotisations: this.tontineService.cotisations().filter((c) => c.groupeId === gid),
      penalites: this.tontineService.penalites().filter((p) => p.groupeId === gid),
      reunions: this.tontineService.reunionsDuGroupe(),
    });
  });

  readonly scoreMoyenGroupe = computed<number>(() =>
    this.fiabiliteService.calculerMoyenneGroupe(Object.values(this.scoresMembresMap()))
  );

  readonly membresTries = computed(() => {
    const list = [...this.membres()];
    const mode = this.triMembres();
    const scores = this.scoresMembresMap();
    if (mode === 'SCORE_DESC') {
      return list.sort((a, b) => (scores[b.id]?.score ?? 0) - (scores[a.id]?.score ?? 0));
    }
    if (mode === 'SCORE_ASC') {
      return list.sort((a, b) => (scores[a.id]?.score ?? 0) - (scores[b.id]?.score ?? 0));
    }
    return list.sort((a, b) =>
      `${a.prenom} ${a.nom}`.localeCompare(`${b.prenom} ${b.nom}`, 'fr', { sensitivity: 'base' })
    );
  });

  readonly ongletActif = signal<'MANDAT' | 'SESSION' | 'MEMBRES' | 'DOCUMENTS' | 'SONDAGES' | 'IMPORT'>('MANDAT');
  readonly codeCopie = signal<boolean>(false);
  readonly lienCopie = signal<boolean>(false);
  readonly lienVitrineCopie = signal<boolean>(false);

  readonly slugVitrine = computed<string>(
    () => this.groupe().slug || this.groupe().codeInvitation || ''
  );

  // F-37 : Panneau QR Codes officiels (Invitation & Page Vitrine)
  readonly afficherQrCodes = signal<boolean>(false);

  readonly urlInvitationQr = computed<string>(() => {
    const code = this.groupe().codeInvitation;
    if (!code) {
      return '';
    }
    const origin = isPlatformBrowser(this.platformId) ? window.location.origin : 'https://njangi.kopsdev.com';
    return `${origin}/rejoindre/${encodeURIComponent(code)}`;
  });

  readonly urlVitrineQr = computed<string>(() => {
    const slug = this.slugVitrine();
    if (!slug) {
      return '';
    }
    const origin = isPlatformBrowser(this.platformId) ? window.location.origin : 'https://njangi.kopsdev.com';
    return `${origin}/tontine/${encodeURIComponent(slug)}`;
  });

  basculerQrCodes(): void {
    this.afficherQrCodes.update((v) => !v);
  }

  // Édition des paramètres de la réunion (PUT /api/v1/groupes/{id})
  readonly showEditGroupeForm = signal<boolean>(false);
  readonly editNom = signal<string>('');
  readonly editDescription = signal<string>('');
  readonly editTypeSiege = signal<TypeSiege>('ROTATIF');
  readonly editAdresseSiege = signal<string>('');
  readonly editFrequence = signal<FrequenceReunion>('MENSUELLE');
  readonly editMontantBase = signal<number>(50000);
  readonly editMembresMax = signal<number>(15);
  readonly editApprobationManuelle = signal<boolean>(false);
  readonly editGroupeSaving = signal<boolean>(false);

  readonly isEditGroupeValid = computed<boolean>(() => {
    const nomOk = this.editNom().trim().length >= 3;
    const descOk = this.editDescription().trim().length >= 5;
    const montantOk = this.editMontantBase() >= 1000;
    const maxOk = this.editMembresMax() >= 3 && this.editMembresMax() <= 100;
    const siegeOk =
      this.editTypeSiege() === 'ROTATIF' || this.editAdresseSiege().trim().length >= 3;
    return nomOk && descOk && montantOk && maxOk && siegeOk;
  });

  // Renouvellement du mandat de bureau
  readonly showRenouvelerBureauForm = signal<boolean>(false);
  readonly bureauPresidentId = signal<string>('');
  readonly bureauTresorierId = signal<string>('');
  readonly bureauSecretaireId = signal<string>('');

  readonly membresPourBureau = computed(() => {
    const duGroupe = this.membres();
    return duGroupe.length > 0 ? duGroupe : this.tontineService.membres();
  });

  readonly isRenouvelerBureauValid = computed<boolean>(() => {
    const p = this.bureauPresidentId();
    const t = this.bureauTresorierId();
    const s = this.bureauSecretaireId();
    return Boolean(p && t && s && p !== t && p !== s && t !== s);
  });

  // Clôture de la session active
  readonly confirmClotureSession = signal<boolean>(false);
  readonly clotureSessionEnCours = signal<boolean>(false);

  // Votes & Sondages communautaires (F-29)
  readonly sondages = signal<SondageItem[]>([]);
  readonly sondageActionId = signal<string | null>(null);
  readonly showNewSondageForm = signal<boolean>(false);
  readonly sondageTitre = signal<string>('');
  readonly sondageDescription = signal<string>('');
  readonly sondageOption1 = signal<string>('Pour');
  readonly sondageOption2 = signal<string>('Contre');
  readonly sondageOption3 = signal<string>('');
  readonly sondageOption4 = signal<string>('');
  readonly sondageEcheance = signal<string>('');
  readonly sondageCreating = signal<boolean>(false);

  readonly sondagesOuvertsCount = computed<number>(
    () => this.sondages().filter((s) => s.statut === 'OUVERT').length
  );

  readonly isNewSondageValid = computed<boolean>(() => {
    const options = this.collecterOptionsSondage();
    return this.sondageTitre().trim().length >= 5 && options.length >= 2;
  });

  // Documents officiels (Statuts & Règlement intérieur — PDF + Texte)
  readonly docUploadType = signal<'statuts' | 'reglement' | null>(null);
  readonly docDownloadType = signal<'statuts' | 'reglement' | null>(null);
  readonly editionTextesDocuments = signal<boolean>(false);
  readonly statutsTexteEdit = signal<string>('');
  readonly reglementTexteEdit = signal<string>('');
  readonly textesSaving = signal<boolean>(false);

  // Blason personnalisé & demandes d'adhésion en attente
  readonly demandesEnAttente = signal<DemandeAdhesionItem[]>([]);
  readonly blasonEnvoi = signal<boolean>(false);
  readonly traitementMembreId = signal<string | null>(null);
  readonly messageGroupe = signal<string>('');
  readonly erreurGroupe = signal<string>('');

  // Formulaire Signal Form pur pour démarrer la Session #1
  readonly showSessionForm = signal<boolean>(false);
  readonly sessionLibelle = signal<string>(`Session ${new Date().getFullYear()}-${new Date().getFullYear() + 1}`);
  readonly sessionDateDebut = signal<string>(new Date().toISOString().substring(0, 10));
  readonly sessionDateFin = signal<string>(
    new Date(new Date().setFullYear(new Date().getFullYear() + 1)).toISOString().substring(0, 10)
  );
  readonly sessionMontant = signal<number>(0);
  readonly sessionTours = signal<number>(12);
  readonly sessionSubmitting = signal<boolean>(false);
  readonly sessionFeedback = signal<string>('');
  readonly sessionError = signal<string>('');

  readonly isSessionFormValid = computed<boolean>(() => {
    const montant = this.sessionMontant() || this.groupe().montantCotisationBaseXaf || 0;
    return (
      this.sessionLibelle().trim().length >= 3 &&
      this.sessionDateDebut().length >= 10 &&
      montant >= 1000 &&
      this.sessionTours() >= 2
    );
  });

  constructor() {
    effect(() => {
      const grpId = this.groupe().id;
      const peutApprouver = this.peutApprouverMembres();
      untracked(() => {
        if (grpId) {
          this.chargerSondages(grpId);
          this.saasService
            .chargerDroitsGroupe(grpId)
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe((d) => this.droitsForfait.set(d));
        } else {
          this.sondages.set([]);
          this.droitsForfait.set(null);
        }
        if (!isPlatformBrowser(this.platformId) || !grpId || grpId.startsWith('grp-') || !peutApprouver) {
          this.demandesEnAttente.set([]);
          return;
        }
        this.chargerDemandesEnAttente(grpId);
      });
    });
  }

  private chargerSondages(groupeId: string): void {
    this.sondageService
      .listerSondages(groupeId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (items) => this.sondages.set(items),
        error: () => this.sondages.set([]),
      });
  }

  private chargerDemandesEnAttente(groupeId: string): void {
    this.tontineService
      .listerDemandesAdhesion(groupeId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((items) => this.demandesEnAttente.set(items));
  }

  onSessionLibelleInput(event: Event): void {
    this.sessionLibelle.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onSessionMontantInput(event: Event): void {
    const raw = (event.target as HTMLInputElement | null)?.value ?? '0';
    this.sessionMontant.set(Number(raw) || 0);
  }

  onSessionDateDebutInput(event: Event): void {
    this.sessionDateDebut.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onSessionToursInput(event: Event): void {
    const raw = (event.target as HTMLInputElement | null)?.value ?? '0';
    this.sessionTours.set(Number(raw) || 0);
  }

  onBlasonSelected(event: Event): void {
    const input = event.target as HTMLInputElement | null;
    const fichier = input?.files?.[0];
    if (!fichier || this.blasonEnvoi()) {
      return;
    }

    if (fichier.size > 2 * 1024 * 1024) {
      this.erreurGroupe.set(
        this.i18n.isEn()
          ? 'Crest image is too large (max 2 MB, JPEG/PNG/WebP).'
          : 'Image trop volumineuse (max 2 Mo, formats JPEG/PNG/WebP).'
      );
      input.value = '';
      return;
    }

    this.blasonEnvoi.set(true);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');

    this.tontineService
      .televerserBlasonGroupe(this.groupe().id, fichier)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.blasonEnvoi.set(false);
        input.value = '';
        if (res.succes) {
          this.messageGroupe.set(res.message);
        } else {
          this.erreurGroupe.set(res.message);
        }
      });
  }

  traiterDemande(membreId: string, approuve: boolean): void {
    if (this.traitementMembreId()) {
      return;
    }
    this.traitementMembreId.set(membreId);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');

    this.tontineService
      .traiterDemandeAdhesion(this.groupe().id, membreId, approuve)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.traitementMembreId.set(null);
        if (res.succes) {
          this.demandesEnAttente.update((list) => list.filter((d) => d.membreId !== membreId));
          this.messageGroupe.set(res.message);
        } else {
          this.erreurGroupe.set(res.message);
        }
      });
  }

  setOnglet(onglet: 'MANDAT' | 'SESSION' | 'MEMBRES' | 'DOCUMENTS' | 'SONDAGES' | 'IMPORT'): void {
    this.ongletActif.set(onglet);
  }

  // ---- Édition des paramètres de la réunion ----

  ouvrirEditionGroupe(): void {
    const g = this.groupe();
    this.editNom.set(g.nom);
    this.editDescription.set(g.description);
    this.editTypeSiege.set(g.typeSiege);
    this.editAdresseSiege.set(g.adresseSiegeFixe ?? '');
    this.editFrequence.set(g.frequenceReunion);
    this.editMontantBase.set(g.montantCotisationBaseXaf ?? 50000);
    this.editMembresMax.set(g.nombreMembresMax || 15);
    this.editApprobationManuelle.set(Boolean(g.approbationManuelle));
    this.showEditGroupeForm.set(true);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');
  }

  annulerEditionGroupe(): void {
    this.showEditGroupeForm.set(false);
  }

  onEditNomInput(event: Event): void {
    this.editNom.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onEditDescriptionInput(event: Event): void {
    this.editDescription.set((event.target as HTMLTextAreaElement | null)?.value ?? '');
  }

  onEditTypeSiegeChange(type: TypeSiege): void {
    this.editTypeSiege.set(type);
  }

  onEditAdresseInput(event: Event): void {
    this.editAdresseSiege.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onEditFrequenceChange(event: Event): void {
    this.editFrequence.set(((event.target as HTMLSelectElement | null)?.value || 'MENSUELLE') as FrequenceReunion);
  }

  onEditMontantBaseInput(event: Event): void {
    this.editMontantBase.set(Number((event.target as HTMLInputElement | null)?.value ?? '0') || 0);
  }

  onEditMembresMaxInput(event: Event): void {
    this.editMembresMax.set(parseInt((event.target as HTMLInputElement | null)?.value ?? '0', 10) || 0);
  }

  onEditApprobationChange(event: Event): void {
    this.editApprobationManuelle.set((event.target as HTMLInputElement | null)?.checked ?? false);
  }

  enregistrerEditionGroupe(): void {
    if (!this.isEditGroupeValid() || this.editGroupeSaving() || !this.peutGererGroupe()) {
      return;
    }
    this.editGroupeSaving.set(true);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');

    this.tontineService
      .modifierGroupe(this.groupe().id, {
        nom: this.editNom(),
        description: this.editDescription(),
        typeSiege: this.editTypeSiege(),
        adresseSiegeFixe: this.editTypeSiege() === 'FIXE' ? this.editAdresseSiege() : undefined,
        frequenceReunion: this.editFrequence(),
        montantCotisationBaseXaf: this.editMontantBase(),
        nombreMembresMax: this.editMembresMax(),
        approbationManuelle: this.editApprobationManuelle(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.editGroupeSaving.set(false);
        if (res.succes) {
          this.showEditGroupeForm.set(false);
          this.messageGroupe.set(res.message);
        } else {
          this.erreurGroupe.set(res.message);
        }
      });
  }

  // ---- Renouvellement du mandat de bureau ----

  ouvrirRenouvellementBureau(): void {
    const liste = this.membresPourBureau();
    const actuel = this.mandat();
    this.bureauPresidentId.set(actuel?.presidentMembreId || liste[0]?.id || '');
    this.bureauTresorierId.set(actuel?.tresorierMembreId || liste[1]?.id || '');
    this.bureauSecretaireId.set(actuel?.secretaireMembreId || liste[2]?.id || '');
    this.showRenouvelerBureauForm.set(true);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');
  }

  annulerRenouvellementBureau(): void {
    this.showRenouvelerBureauForm.set(false);
  }

  onBureauPresidentChange(event: Event): void {
    this.bureauPresidentId.set((event.target as HTMLSelectElement | null)?.value ?? '');
  }

  onBureauTresorierChange(event: Event): void {
    this.bureauTresorierId.set((event.target as HTMLSelectElement | null)?.value ?? '');
  }

  onBureauSecretaireChange(event: Event): void {
    this.bureauSecretaireId.set((event.target as HTMLSelectElement | null)?.value ?? '');
  }

  confirmerRenouvellementBureau(): void {
    if (!this.isRenouvelerBureauValid() || !this.peutGererGroupe()) {
      return;
    }
    this.tontineService.elireBureau(
      this.groupe().id,
      this.bureauPresidentId(),
      this.bureauTresorierId(),
      this.bureauSecretaireId()
    );
    this.showRenouvelerBureauForm.set(false);
    this.messageGroupe.set(
      this.i18n.isEn()
        ? 'Executive board renewed and roles updated.'
        : 'Nouveau mandat de bureau élu avec succès. Les rôles ont été mis à jour.'
    );
  }

  // ---- Clôture de session active ----

  demanderClotureSession(): void {
    this.confirmClotureSession.set(true);
    this.sessionError.set('');
    this.sessionFeedback.set('');
  }

  annulerClotureSession(): void {
    this.confirmClotureSession.set(false);
  }

  confirmerClotureSession(): void {
    const s = this.session();
    if (!s || this.clotureSessionEnCours() || !this.peutGererSession()) {
      return;
    }
    this.clotureSessionEnCours.set(true);
    this.sessionError.set('');
    this.sessionFeedback.set('');

    this.tontineService
      .cloturerSessionActive(this.groupe().id, s.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.clotureSessionEnCours.set(false);
        this.confirmClotureSession.set(false);
        if (res.succes) {
          this.sessionFeedback.set(res.message);
        } else {
          this.sessionError.set(res.message);
        }
      });
  }

  // ---- Votes & Sondages communautaires (F-29) ----

  onSondageTitreInput(event: Event): void {
    this.sondageTitre.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onSondageDescriptionInput(event: Event): void {
    this.sondageDescription.set((event.target as HTMLTextAreaElement | null)?.value ?? '');
  }

  onSondageOptionInput(numero: 1 | 2 | 3 | 4, event: Event): void {
    const val = (event.target as HTMLInputElement | null)?.value ?? '';
    if (numero === 1) this.sondageOption1.set(val);
    else if (numero === 2) this.sondageOption2.set(val);
    else if (numero === 3) this.sondageOption3.set(val);
    else this.sondageOption4.set(val);
  }

  onSondageEcheanceInput(event: Event): void {
    this.sondageEcheance.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  creerNouveauSondage(): void {
    if (!this.isNewSondageValid() || this.sondageCreating() || !this.peutApprouverMembres()) {
      return;
    }
    const user = this.authService.utilisateur();
    const auteur = `${user.prenom} ${user.nom}`.trim() || 'Bureau exécutif';
    this.sondageCreating.set(true);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');

    this.sondageService
      .creerSondage(this.groupe().id, {
        titre: this.sondageTitre().trim(),
        description: this.sondageDescription().trim() || null,
        options: this.collecterOptionsSondage(),
        creeParNom: auteur,
        dateEcheance: this.sondageEcheance() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.sondageCreating.set(false);
          this.showNewSondageForm.set(false);
          this.sondageTitre.set('');
          this.sondageDescription.set('');
          this.sondageOption1.set('Pour');
          this.sondageOption2.set('Contre');
          this.sondageOption3.set('');
          this.sondageOption4.set('');
          this.sondageEcheance.set('');
          this.messageGroupe.set(
            this.i18n.isEn() ? 'Community poll opened.' : 'Vote communautaire ouvert à tous les membres.'
          );
          this.chargerSondages(this.groupe().id);
        },
        error: (err: Error) => {
          this.sondageCreating.set(false);
          this.erreurGroupe.set(err.message);
        },
      });
  }

  voterSondage(sondage: SondageItem, optionIndex: number): void {
    if (
      sondage.statut !== 'OUVERT' ||
      (sondage.monChoixIndex !== null && sondage.monChoixIndex !== undefined) ||
      this.sondageActionId() !== null
    ) {
      return;
    }
    const user = this.authService.utilisateur();
    const nomComplet = `${user.prenom} ${user.nom}`.trim() || 'Membre';
    this.sondageActionId.set(sondage.id);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');

    this.sondageService
      .voter(sondage.id, optionIndex, user.id, nomComplet)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (updated) => {
          this.sondageActionId.set(null);
          this.sondages.update((list) => list.map((s) => (s.id === sondage.id ? updated : s)));
          this.messageGroupe.set(
            this.i18n.isEn() ? 'Your vote has been recorded.' : 'Votre vote a bien été enregistré.'
          );
        },
        error: (err: Error) => {
          this.sondageActionId.set(null);
          this.erreurGroupe.set(err.message);
        },
      });
  }

  cloturerSondage(sondage: SondageItem): void {
    if (sondage.statut !== 'OUVERT' || !this.peutApprouverMembres() || this.sondageActionId() !== null) {
      return;
    }
    this.sondageActionId.set(sondage.id);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');

    this.sondageService
      .cloturerSondage(sondage.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (closed) => {
          this.sondageActionId.set(null);
          this.sondages.update((list) => list.map((s) => (s.id === sondage.id ? closed : s)));
          this.messageGroupe.set(
            this.i18n.isEn() ? 'Poll closed and results locked.' : 'Vote clôturé et résultats figés.'
          );
        },
        error: (err: Error) => {
          this.sondageActionId.set(null);
          this.erreurGroupe.set(err.message);
        },
      });
  }

  private collecterOptionsSondage(): string[] {
    const brutes = [
      this.sondageOption1(),
      this.sondageOption2(),
      this.sondageOption3(),
      this.sondageOption4(),
    ]
      .map((o) => o.trim())
      .filter((o) => o.length > 0);
    return Array.from(new Set(brutes));
  }

  ouvrirEditionTextesDocuments(): void {
    this.statutsTexteEdit.set(this.groupe().statutsTexte ?? '');
    this.reglementTexteEdit.set(this.groupe().reglementInterieur ?? '');
    this.editionTextesDocuments.set(true);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');
  }

  annulerEditionTextesDocuments(): void {
    this.editionTextesDocuments.set(false);
  }

  onStatutsTexteEditInput(event: Event): void {
    this.statutsTexteEdit.set((event.target as HTMLTextAreaElement | null)?.value ?? '');
  }

  onReglementTexteEditInput(event: Event): void {
    this.reglementTexteEdit.set((event.target as HTMLTextAreaElement | null)?.value ?? '');
  }

  enregistrerTextesDocuments(): void {
    if (this.textesSaving() || !this.peutApprouverMembres()) {
      return;
    }
    this.textesSaving.set(true);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');

    this.tontineService
      .modifierDocumentsTexteGroupe(
        this.groupe().id,
        this.statutsTexteEdit(),
        this.reglementTexteEdit()
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.textesSaving.set(false);
        if (res.succes) {
          this.editionTextesDocuments.set(false);
          this.messageGroupe.set(res.message);
        } else {
          this.erreurGroupe.set(res.message);
        }
      });
  }

  onDocumentPdfSelected(type: 'statuts' | 'reglement', event: Event): void {
    const input = event.target as HTMLInputElement | null;
    const fichier = input?.files?.[0];
    if (!fichier || this.docUploadType()) {
      return;
    }
    const isPdf =
      fichier.type === 'application/pdf' || fichier.name.toLowerCase().endsWith('.pdf');
    if (!isPdf) {
      this.erreurGroupe.set(
        this.i18n.isEn()
          ? 'Only PDF files (.pdf) are accepted.'
          : 'Seuls les fichiers PDF (.pdf) sont acceptés.'
      );
      if (input) input.value = '';
      return;
    }
    if (fichier.size > 5 * 1024 * 1024) {
      this.erreurGroupe.set(
        this.i18n.isEn()
          ? 'PDF file is too large (max 5 MB).'
          : 'Document PDF trop volumineux (max 5 Mo).'
      );
      if (input) input.value = '';
      return;
    }

    this.docUploadType.set(type);
    this.erreurGroupe.set('');
    this.messageGroupe.set('');

    this.tontineService
      .televerserDocumentGroupe(this.groupe().id, type, fichier)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.docUploadType.set(null);
        if (input) input.value = '';
        if (res.succes) {
          this.messageGroupe.set(res.message);
        } else {
          this.erreurGroupe.set(res.message);
        }
      });
  }

  telechargerDocumentPdf(type: 'statuts' | 'reglement'): void {
    if (this.docDownloadType()) {
      return;
    }
    const grp = this.groupe();
    const url = type === 'statuts' ? grp.statutsPdfUrl : grp.reglementPdfUrl;
    if (!url) {
      return;
    }
    // En mode démo (blob local), déclencher directement le téléchargement
    if (url.startsWith('blob:') && isPlatformBrowser(this.platformId)) {
      const link = document.createElement('a');
      link.href = url;
      link.download = type === 'statuts' ? 'statuts-tontine.pdf' : 'reglement-interieur-tontine.pdf';
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      return;
    }

    this.docDownloadType.set(type);
    this.erreurGroupe.set('');
    this.documentPdfService
      .telechargerDocumentGroupe(grp.id, type, grp.nom)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.docDownloadType.set(null);
        if (res.succes) {
          this.messageGroupe.set(res.message);
        } else {
          this.erreurGroupe.set(res.message);
        }
      });
  }

  ouvrirFormulaireSession(): void {
    this.sessionMontant.set(this.groupe().montantCotisationBaseXaf || 50000);
    this.sessionTours.set(this.groupe().nombreMembresMax || 12);
    this.sessionError.set('');
    this.sessionFeedback.set('');
    this.showSessionForm.set(true);
  }

  demarrerNouvelleSession(): void {
    if (!this.isSessionFormValid() || this.sessionSubmitting()) {
      return;
    }

    const montant = this.sessionMontant() || this.groupe().montantCotisationBaseXaf || 50000;
    this.sessionSubmitting.set(true);
    this.sessionError.set('');
    this.sessionFeedback.set('');

    this.tontineService
      .creerEtDemarrerSession(this.groupe().id, {
        libelle: this.sessionLibelle(),
        dateDebut: this.sessionDateDebut(),
        dateFin: this.sessionDateFin(),
        montantCagnotteParSeance: montant,
        nombreToursTotal: this.sessionTours(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.sessionSubmitting.set(false);
        if (res.succes) {
          this.sessionFeedback.set(res.message);
          this.showSessionForm.set(false);
        } else {
          this.sessionError.set(res.message);
        }
      });
  }

  copierCodeInvitation(): void {
    const code = this.groupe().codeInvitation;
    if (!code || !isPlatformBrowser(this.platformId)) {
      return;
    }
    if (navigator.clipboard) {
      navigator.clipboard.writeText(code);
      this.codeCopie.set(true);
      setTimeout(() => this.codeCopie.set(false), 2500);
    }
  }

  copierLienInvitation(): void {
    const code = this.groupe().codeInvitation;
    if (!code || !isPlatformBrowser(this.platformId)) {
      return;
    }
    const lien = `${window.location.origin}/rejoindre/${code}`;
    if (navigator.clipboard) {
      navigator.clipboard.writeText(lien);
      this.lienCopie.set(true);
      setTimeout(() => this.lienCopie.set(false), 2500);
    }
  }

  copierLienVitrine(): void {
    const slug = this.slugVitrine();
    if (!slug || !isPlatformBrowser(this.platformId)) {
      return;
    }
    const lien = `${window.location.origin}/tontine/${slug}`;
    if (navigator.clipboard) {
      navigator.clipboard.writeText(lien);
      this.lienVitrineCopie.set(true);
      setTimeout(() => this.lienVitrineCopie.set(false), 2500);
    }
  }
}
