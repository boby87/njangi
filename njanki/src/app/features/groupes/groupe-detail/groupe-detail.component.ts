import {
  Component,
  DestroyRef,
  PLATFORM_ID,
  computed,
  effect,
  inject,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  DemandeAdhesionItem,
  TontineStateService,
} from '@core/services/tontine-state.service';
import { DocumentPdfService } from '@core/services/document-pdf.service';
import { I18nService } from '@core/services/i18n.service';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';

@Component({
  selector: 'app-groupe-detail',
  standalone: true,
  imports: [CommonModule, RouterLink, RoleBadgeComponent],
  templateUrl: './groupe-detail.component.html',
  styleUrl: './groupe-detail.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GroupeDetailComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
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

  readonly ongletActif = signal<'MANDAT' | 'SESSION' | 'MEMBRES' | 'DOCUMENTS'>('MANDAT');
  readonly codeCopie = signal<boolean>(false);
  readonly lienCopie = signal<boolean>(false);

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
      if (!isPlatformBrowser(this.platformId) || !grpId || grpId.startsWith('grp-') || !peutApprouver) {
        this.demandesEnAttente.set([]);
        return;
      }
      this.chargerDemandesEnAttente(grpId);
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

  setOnglet(onglet: 'MANDAT' | 'SESSION' | 'MEMBRES' | 'DOCUMENTS'): void {
    this.ongletActif.set(onglet);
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
}
