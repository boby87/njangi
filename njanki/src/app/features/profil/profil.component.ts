import {
  Component,
  DestroyRef,
  OnInit,
  PLATFORM_ID,
  computed,
  inject,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription, take, timer } from 'rxjs';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { DossierKyc, KycService, TypeDocumentKyc } from '@core/services/kyc.service';
import { NotificationService } from '@core/services/notification.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-profil',
  standalone: true,
  imports: [CommonModule, RouterLink, RoleBadgeComponent],
  templateUrl: './profil.component.html',
  styleUrl: './profil.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProfilComponent implements OnInit {
  readonly authService = inject(AuthService);
  readonly tontineService = inject(TontineStateService);
  readonly kycService = inject(KycService);
  readonly notificationService = inject(NotificationService);
  readonly i18n = inject(I18nService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly platformId = inject(PLATFORM_ID);

  readonly isDemoMode = !environment.production;
  readonly utilisateur = this.authService.utilisateur;
  readonly adhesions = this.authService.adhesions;
  readonly groupes = this.tontineService.groupes;
  readonly estModeDemo = this.authService.estModeDemo;

  // Signal Form pur pour l'édition du profil (prénom, nom, ville, pays, photo)
  readonly editionProfilOuverte = signal<boolean>(false);
  readonly prenomEdit = signal<string>('');
  readonly nomEdit = signal<string>('');
  readonly villeEdit = signal<string>('');
  readonly paysEdit = signal<string>('');
  readonly photoUrlEdit = signal<string>('');
  readonly profilEnvoiEnCours = signal<boolean>(false);
  readonly messageProfilSucces = signal<string>('');
  readonly messageProfilErreur = signal<string>('');

  // Signal Form pur pour lier / confirmer le numéro Mobile Money par OTP
  readonly telephoneInput = signal<string>('');
  readonly otpInput = signal<string>('');
  readonly otpEnvoye = signal<boolean>(false);
  readonly delaiRenvoiOtpSec = signal<number>(0);
  private renvoiTimerSub?: Subscription;
  readonly chargement = signal<boolean>(false);
  readonly messageSucces = signal<string>('');
  readonly messageErreur = signal<string>('');

  // Signal Form & état KYC (F-01b)
  readonly monDossierKyc = signal<DossierKyc | null>(null);
  readonly dossiersEnAttente = signal<DossierKyc[]>([]);
  readonly kycTypeDocument = signal<TypeDocumentKyc>('CNI');
  readonly kycNumeroDocument = signal<string>('');
  readonly kycFichier = signal<File | null>(null);
  readonly kycEnvoiEnCours = signal<boolean>(false);
  readonly messageKycSucces = signal<string>('');
  readonly messageKycErreur = signal<string>('');

  // État Web Push / FCM (F-15)
  readonly pushPermission = this.notificationService.pushPermission;
  readonly appareilsPush = this.notificationService.appareilsPush;
  readonly fcmServeurActif = this.notificationService.fcmServeurActif;
  readonly pushEnCours = signal<boolean>(false);
  readonly messagePushSucces = signal<string>('');
  readonly messagePushErreur = signal<string>('');

  readonly estVerificateurKyc = computed<boolean>(() =>
    this.adhesions().some((a) =>
      ['PRESIDENT', 'TRESORIER', 'SECRETAIRE', 'CREATEUR', 'AUDITEUR'].includes(a.role)
    )
  );

  // États RGPD (F-24) : Export JSON & Anonymisation confirmée
  readonly exportEnCours = signal<boolean>(false);
  readonly suppressionEnCours = signal<boolean>(false);
  readonly confirmerSuppression = signal<boolean>(false);
  readonly messageRgpdSucces = signal<string>('');
  readonly messageRgpdErreur = signal<string>('');

  readonly isTelephoneValide = computed<boolean>(() => {
    const val = this.telephoneInput().trim();
    return (val.startsWith('+') && val.length >= 9) || val.length === 9;
  });

  readonly isOtpValide = computed<boolean>(() => this.otpInput().trim().length === 6);

  readonly isProfilEditValide = computed<boolean>(() => {
    const prenomOk = this.prenomEdit().trim().length >= 2;
    const nomOk = this.nomEdit().trim().length >= 2;
    const url = this.photoUrlEdit().trim();
    const urlOk = url.length === 0 || url.startsWith('https://') || url.startsWith('http://');
    return prenomOk && nomOk && urlOk;
  });

  readonly mesGroupesAvecRole = computed(() => {
    const adhs = this.adhesions();
    return this.groupes().map((g) => {
      const adh = adhs.find((a) => a.groupeId === g.id);
      return {
        groupe: g,
        role: adh?.role || ('MEMBRE' as const),
      };
    });
  });

  ouvrirEditionProfil(): void {
    const u = this.utilisateur();
    this.prenomEdit.set(u.prenom || '');
    this.nomEdit.set(u.nom || '');
    this.villeEdit.set(u.ville || '');
    this.paysEdit.set(u.pays || 'Cameroun');
    this.photoUrlEdit.set(
      u.avatarUrl && !u.avatarUrl.startsWith('data:') && !u.avatarUrl.includes('ui-avatars.com')
        ? u.avatarUrl
        : ''
    );
    this.messageProfilSucces.set('');
    this.messageProfilErreur.set('');
    this.editionProfilOuverte.set(true);
  }

  fermerEditionProfil(): void {
    this.editionProfilOuverte.set(false);
    this.messageProfilErreur.set('');
  }

  onPrenomEditInput(event: Event): void {
    this.prenomEdit.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onNomEditInput(event: Event): void {
    this.nomEdit.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onVilleEditInput(event: Event): void {
    this.villeEdit.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onPaysEditInput(event: Event): void {
    this.paysEdit.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onPhotoUrlEditInput(event: Event): void {
    this.photoUrlEdit.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  enregistrerProfil(event: Event): void {
    event.preventDefault();
    if (!this.isProfilEditValide() || this.profilEnvoiEnCours()) {
      return;
    }

    this.profilEnvoiEnCours.set(true);
    this.messageProfilSucces.set('');
    this.messageProfilErreur.set('');

    this.authService
      .mettreAJourProfil({
        prenom: this.prenomEdit(),
        nom: this.nomEdit(),
        ville: this.villeEdit(),
        pays: this.paysEdit(),
        photoUrl: this.photoUrlEdit(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.profilEnvoiEnCours.set(false);
          this.editionProfilOuverte.set(false);
          this.messageProfilSucces.set(
            this.i18n.isEn()
              ? 'Your profile has been updated successfully.'
              : 'Votre profil a été mis à jour avec succès.'
          );
        },
        error: () => {
          this.profilEnvoiEnCours.set(false);
          this.messageProfilErreur.set(
            this.i18n.isEn()
              ? 'Unable to save profile changes. Check your fields.'
              : 'Impossible d’enregistrer les modifications du profil. Vérifiez vos champs.'
          );
        },
      });
  }

  demanderOtpTelephone(estRenvoi = false): void {
    if (!this.isTelephoneValide() || this.chargement()) {
      return;
    }
    if (estRenvoi && this.delaiRenvoiOtpSec() > 0) {
      return;
    }

    this.chargement.set(true);
    this.messageErreur.set('');
    this.messageSucces.set('');

    this.authService
      .demanderOtp(this.telephoneInput().trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.chargement.set(false);
          this.otpEnvoye.set(true);
          this.demarrerDelaiRenvoiOtp();
          if (this.isDemoMode) {
            this.otpInput.set('123456');
          }
          this.messageSucces.set(
            estRenvoi
              ? `Un nouveau code OTP vient d’être renvoyé au ${this.telephoneInput().trim()}.`
              : `Code OTP envoyé au ${this.telephoneInput().trim()}. Confirmez-le ci-dessous.`
          );
        },
        error: () => {
          this.chargement.set(false);
          this.messageErreur.set("Impossible d'envoyer le code OTP sur ce numéro.");
        },
      });
  }

  private demarrerDelaiRenvoiOtp(): void {
    this.reinitialiserDelaiRenvoiOtp();
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    const delai = 60;
    this.delaiRenvoiOtpSec.set(delai);
    this.renvoiTimerSub = timer(1000, 1000)
      .pipe(take(delai), takeUntilDestroyed(this.destroyRef))
      .subscribe((tick) => {
        this.delaiRenvoiOtpSec.set(Math.max(0, delai - (tick + 1)));
      });
  }

  private reinitialiserDelaiRenvoiOtp(): void {
    this.renvoiTimerSub?.unsubscribe();
    this.renvoiTimerSub = undefined;
    this.delaiRenvoiOtpSec.set(0);
  }

  confirmerLiaisonTelephone(): void {
    if (!this.otpEnvoye()) {
      this.demanderOtpTelephone();
      return;
    }
    if (!this.isOtpValide() || this.chargement()) {
      return;
    }

    this.chargement.set(true);
    this.messageErreur.set('');
    this.messageSucces.set('');

    this.authService
      .lierTelephone(this.telephoneInput().trim(), this.otpInput().trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (ok) => {
          this.chargement.set(false);
          if (ok) {
            this.otpEnvoye.set(false);
            this.telephoneInput.set('');
            this.otpInput.set('');
            this.messageSucces.set('Numéro de téléphone Mobile Money associé avec succès !');
          } else {
            this.messageErreur.set('Impossible de lier ce numéro de téléphone.');
          }
        },
        error: () => {
          this.chargement.set(false);
          this.messageErreur.set('Code OTP incorrect ou numéro déjà utilisé.');
        },
      });
  }

  onTelephoneInput(event: Event): void {
    this.telephoneInput.set((event.target as HTMLInputElement | null)?.value ?? '');
    if (this.otpEnvoye()) {
      this.otpEnvoye.set(false);
      this.otpInput.set('');
      this.reinitialiserDelaiRenvoiOtp();
    }
  }

  onOtpInput(event: Event): void {
    this.otpInput.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  exporterDonneesRgpd(): void {
    if (this.exportEnCours()) {
      return;
    }

    this.messageRgpdErreur.set('');
    this.messageRgpdSucces.set('');

    if (this.estModeDemo()) {
      this.telechargerFichierJson({
        genereLe: new Date().toISOString(),
        mode: 'DEMO',
        profil: this.utilisateur(),
        adhesions: this.adhesions(),
      });
      this.messageRgpdSucces.set('Export RGPD JSON généré (session démo).');
      return;
    }

    this.exportEnCours.set(true);
    this.authService
      .exporterDonneesRgpd()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (data) => {
          this.exportEnCours.set(false);
          this.telechargerFichierJson(data);
          this.messageRgpdSucces.set('Vos données personnelles ont été téléchargées au format JSON.');
        },
        error: () => {
          this.exportEnCours.set(false);
          this.messageRgpdErreur.set("Impossible d'exporter vos données personnelles pour le moment.");
        },
      });
  }

  demanderSuppressionCompte(): void {
    this.messageRgpdErreur.set('');
    this.messageRgpdSucces.set('');
    this.confirmerSuppression.set(true);
  }

  annulerSuppressionCompte(): void {
    this.confirmerSuppression.set(false);
  }

  confirmerSuppressionCompte(): void {
    if (this.suppressionEnCours()) {
      return;
    }

    if (this.estModeDemo()) {
      this.confirmerSuppression.set(false);
      this.authService.deconnecter('Session démo terminée.');
      return;
    }

    this.suppressionEnCours.set(true);
    this.messageRgpdErreur.set('');

    this.authService
      .supprimerCompteRgpd()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.suppressionEnCours.set(false);
          this.confirmerSuppression.set(false);
          this.authService.deconnecter('Votre compte a été définitivement anonymisé conformément au RGPD.');
        },
        error: () => {
          this.suppressionEnCours.set(false);
          this.messageRgpdErreur.set('Erreur lors de la suppression du compte. Veuillez réessayer.');
        },
      });
  }

  private telechargerFichierJson(payload: unknown): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `njangi-mes-donnees-rgpd-${new Date().toISOString().slice(0, 10)}.json`;
    link.click();
    URL.revokeObjectURL(url);
  }

  ngOnInit(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    this.chargerKyc();
    this.notificationService.chargerAppareilsPush();
  }

  private chargerKyc(): void {
    this.kycService
      .obtenirMonDossier()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((dossier) => this.monDossierKyc.set(dossier));

    if (this.estVerificateurKyc()) {
      this.kycService
        .listerEnAttente()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe((list) => this.dossiersEnAttente.set(list));
    }
  }

  onKycTypeChange(event: Event): void {
    const val = (event.target as HTMLSelectElement | null)?.value as TypeDocumentKyc | undefined;
    if (val === 'CNI' || val === 'PASSEPORT' || val === 'PERMIS_SEJOUR') {
      this.kycTypeDocument.set(val);
    }
  }

  onKycNumeroInput(event: Event): void {
    this.kycNumeroDocument.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onKycFichierChange(event: Event): void {
    const file = (event.target as HTMLInputElement | null)?.files?.[0] ?? null;
    this.messageKycErreur.set('');
    if (file && file.size > 5 * 1024 * 1024) {
      this.kycFichier.set(null);
      this.messageKycErreur.set('Fichier trop volumineux (maximum 5 Mo — JPEG, PNG ou PDF).');
      return;
    }
    this.kycFichier.set(file);
  }

  soumettreKyc(event: Event): void {
    event.preventDefault();
    const fichier = this.kycFichier();
    if (!fichier || this.kycEnvoiEnCours()) {
      return;
    }

    this.kycEnvoiEnCours.set(true);
    this.messageKycSucces.set('');
    this.messageKycErreur.set('');

    this.kycService
      .soumettreDocument(fichier, this.kycTypeDocument(), this.kycNumeroDocument())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (dossier) => {
          this.kycEnvoiEnCours.set(false);
          this.monDossierKyc.set(dossier);
          this.kycFichier.set(null);
          this.kycNumeroDocument.set('');
          this.messageKycSucces.set('Pièce d’identité soumise avec succès (empreinte SHA-256 calculée).');
          this.chargerKyc();
        },
        error: () => {
          this.kycEnvoiEnCours.set(false);
          this.messageKycErreur.set('Échec de l’envoi KYC. Vérifiez le format (JPEG, PNG ou PDF, max 5 Mo).');
        },
      });
  }

  telechargerMonDocumentKyc(dossier: DossierKyc): void {
    this.kycService
      .telechargerDocument(dossier.id, dossier.nomFichier)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe();
  }

  deciderKyc(dossier: DossierKyc, approuve: boolean): void {
    this.messageKycSucces.set('');
    this.messageKycErreur.set('');
    this.kycService
      .decider(dossier.id, approuve, approuve ? undefined : 'Document illisible ou incomplet')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.dossiersEnAttente.update((list) => list.filter((d) => d.id !== dossier.id));
          this.messageKycSucces.set(approuve ? 'Dossier KYC approuvé.' : 'Dossier KYC rejeté.');
        },
        error: () => {
          this.messageKycErreur.set('Impossible d’enregistrer la décision KYC.');
        },
      });
  }

  activerPush(): void {
    this.pushEnCours.set(true);
    this.messagePushSucces.set('');
    this.messagePushErreur.set('');

    this.notificationService
      .activerWebPush()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.pushEnCours.set(false);
        if (res.succes) {
          this.messagePushSucces.set(res.message);
        } else {
          this.messagePushErreur.set(res.message);
        }
      });
  }

  testerPush(): void {
    this.pushEnCours.set(true);
    this.messagePushSucces.set('');
    this.messagePushErreur.set('');

    this.notificationService
      .testerPush()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.pushEnCours.set(false);
        if (res.succes) {
          this.messagePushSucces.set(res.message);
        } else {
          this.messagePushErreur.set(res.message);
        }
      });
  }

  desactiverAppareilPush(id: string): void {
    this.notificationService.desactiverAppareil(id);
  }

  deconnecter(): void {
    this.authService.deconnecter();
  }
}
