import {
  Component,
  DestroyRef,
  ElementRef,
  OnInit,
  PLATFORM_ID,
  ViewChild,
  signal,
  computed,
  inject,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription, take, timer } from 'rxjs';
import { ProblemDetail } from '@shared/models/api-response.model';
import { AuthService } from '../../../core/services/auth.service';
import { GoogleSsoService } from '../../../core/services/google-sso.service';
import { SocialProvidersSsoService } from '../../../core/services/social-providers-sso.service';
import { I18nService } from '../../../core/services/i18n.service';
import { ThemeService } from '../../../core/services/theme.service';
import { BrandLogoComponent } from '@shared/ui/brand-logo/brand-logo.component';
import { environment } from '../../../../environments/environment';

type OngletPrincipal = 'CONNEXION' | 'INSCRIPTION';
type MethodeConnexion = 'EMAIL_MOT_DE_PASSE' | 'OTP';
type EtapeAuth = 'PRINCIPAL' | 'OTP' | 'MOT_DE_PASSE_OUBLIE' | 'LIER_TELEPHONE';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const PHONE_REGEX = /^(\+[1-9][0-9]{6,14}|[236][0-9]{8})$/;
const OTP_RESEND_COOLDOWN_SEC = 60;

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, RouterLink, BrandLogoComponent],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LoginComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly googleSsoService = inject(GoogleSsoService);
  private readonly socialProvidersSso = inject(SocialProvidersSsoService);
  readonly i18n = inject(I18nService);
  readonly themeService = inject(ThemeService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly platformId = inject(PLATFORM_ID);

  @ViewChild('googleBtnContainer')
  private googleBtnContainer?: ElementRef<HTMLDivElement>;

  readonly isDemoMode = !environment.production;

  // Navigation dans les vues d'authentification
  readonly onglet = signal<OngletPrincipal>('CONNEXION');
  readonly methodeConnexion = signal<MethodeConnexion>('EMAIL_MOT_DE_PASSE');
  readonly etape = signal<EtapeAuth>('PRINCIPAL');

  // Messages globaux & état de chargement
  readonly messageErreur = signal<string>('');
  readonly messageInfo = signal<string>('');
  readonly chargement = signal<boolean>(false);
  readonly delaiRenvoiOtpSec = signal<number>(0);
  private renvoiTimerSub?: Subscription;

  // Formulaire Connexion Email & Mot de passe (Signal Forms purs)
  readonly emailConnexion = signal<string>('');
  readonly motDePasseConnexion = signal<string>('');
  readonly afficherMotDePasseConnexion = signal<boolean>(false);

  // Formulaire Connexion OTP (Email ou Téléphone)
  readonly telephoneOuEmail = signal<string>('');
  readonly codeOtp = signal<string>('');

  // Formulaire Inscription par Email
  readonly prenomInscription = signal<string>('');
  readonly nomInscription = signal<string>('');
  readonly emailInscription = signal<string>('');
  readonly telephoneInscription = signal<string>('');
  readonly motDePasseInscription = signal<string>('');
  readonly confirmationMotDePasse = signal<string>('');
  readonly afficherMotDePasseInscription = signal<boolean>(false);
  readonly cguAcceptees = signal<boolean>(false);

  // Formulaire Mot de passe oublié (reset par code OTP email)
  readonly emailReset = signal<string>('');
  readonly codeOtpReset = signal<string>('');
  readonly nouveauMotDePasseReset = signal<string>('');
  readonly confirmationReset = signal<string>('');
  readonly otpResetEnvoye = signal<boolean>(false);

  // Authentification SSO multi-fournisseurs (Google, Apple OIDC, Facebook) & liaison téléphone
  readonly isSocialLoading = signal<boolean>(false);
  readonly googleOidcPret = signal<boolean>(false);
  readonly googleDevFallbackActif = signal<boolean>(false);
  readonly appleEnabled = signal<boolean>(false);
  readonly appleClientId = signal<string>('');
  readonly facebookEnabled = signal<boolean>(false);
  readonly facebookAppId = signal<string>('');
  readonly telephoneLiaison = signal<string>('');
  readonly codeOtpLiaison = signal<string>('');
  readonly otpLiaisonEnvoye = signal<boolean>(false);

  // Validations réactives (computed)
  readonly isConnexionMotDePasseValide = computed(() => {
    const id = this.emailConnexion().trim();
    const pwd = this.motDePasseConnexion();
    const idValide = EMAIL_REGEX.test(id) || PHONE_REGEX.test(id);
    return idValide && pwd.length >= 6;
  });

  readonly isIdentifiantOtpValide = computed(() => {
    const val = this.telephoneOuEmail().trim();
    return EMAIL_REGEX.test(val) || PHONE_REGEX.test(val);
  });

  readonly isIdentifiantOtpEmail = computed(() => this.telephoneOuEmail().trim().includes('@'));

  readonly isOtpValide = computed(() => this.codeOtp().trim().length === 6);

  readonly isInscriptionValide = computed(() => {
    const prenom = this.prenomInscription().trim();
    const nom = this.nomInscription().trim();
    const email = this.emailInscription().trim();
    const tel = this.telephoneInscription().trim();
    const pwd = this.motDePasseInscription();
    const confirm = this.confirmationMotDePasse();

    const telValide = tel.length === 0 || PHONE_REGEX.test(tel);
    return (
      prenom.length >= 2 &&
      nom.length >= 2 &&
      EMAIL_REGEX.test(email) &&
      telValide &&
      pwd.length >= 6 &&
      pwd === confirm &&
      this.cguAcceptees()
    );
  });

  readonly motsDePasseInscriptionDifferents = computed(() => {
    const confirm = this.confirmationMotDePasse();
    return confirm.length > 0 && this.motDePasseInscription() !== confirm;
  });

  readonly isEmailResetValide = computed(() => EMAIL_REGEX.test(this.emailReset().trim()));

  readonly isConfirmationResetValide = computed(() => {
    const code = this.codeOtpReset().trim();
    const pwd = this.nouveauMotDePasseReset();
    const confirm = this.confirmationReset();
    return this.isEmailResetValide() && code.length === 6 && pwd.length >= 6 && pwd === confirm;
  });

  readonly isTelephoneLiaisonValide = computed(() => PHONE_REGEX.test(this.telephoneLiaison().trim()));

  readonly isOtpLiaisonValide = computed(() => this.codeOtpLiaison().trim().length === 6);

  ngOnInit(): void {
    const tabParam = this.route.snapshot.queryParamMap.get('tab');
    if (tabParam && tabParam.toLowerCase() === 'inscription') {
      this.onglet.set('INSCRIPTION');
    }

    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    this.googleSsoService.credential$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((idToken) => this.finaliserConnexionGoogleOidc(idToken));

    this.authService
      .chargerConfigSso()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((config) => {
        this.googleDevFallbackActif.set(config.devFallbackEnabled);
        this.appleEnabled.set(config.appleEnabled);
        this.appleClientId.set(config.appleClientId);
        this.facebookEnabled.set(config.facebookEnabled);
        this.facebookAppId.set(config.facebookAppId);
        if (config.googleEnabled && config.googleClientId) {
          this.googleSsoService
            .initialize(config.googleClientId)
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe((ready) => {
              this.googleOidcPret.set(ready);
              if (ready && this.googleBtnContainer?.nativeElement) {
                this.googleSsoService.renderSignInButton(this.googleBtnContainer.nativeElement);
              }
            });
        }
      });
  }

  // Bascules d'onglets et modes
  choisirOnglet(cible: OngletPrincipal): void {
    this.onglet.set(cible);
    this.etape.set('PRINCIPAL');
    this.messageErreur.set('');
    this.messageInfo.set('');
  }

  choisirMethodeConnexion(methode: MethodeConnexion): void {
    this.methodeConnexion.set(methode);
    this.messageErreur.set('');
    this.messageInfo.set('');
  }

  ouvrirMotDePasseOublie(): void {
    const prefill = this.emailConnexion().trim();
    if (EMAIL_REGEX.test(prefill)) {
      this.emailReset.set(prefill);
    }
    this.otpResetEnvoye.set(false);
    this.codeOtpReset.set('');
    this.nouveauMotDePasseReset.set('');
    this.confirmationReset.set('');
    this.messageErreur.set('');
    this.messageInfo.set('');
    this.reinitialiserDelaiRenvoiOtp();
    this.etape.set('MOT_DE_PASSE_OUBLIE');
  }

  retourPrincipal(): void {
    this.reinitialiserDelaiRenvoiOtp();
    this.etape.set('PRINCIPAL');
    this.messageErreur.set('');
    this.messageInfo.set('');
  }

  private demarrerDelaiRenvoiOtp(): void {
    this.reinitialiserDelaiRenvoiOtp();
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    this.delaiRenvoiOtpSec.set(OTP_RESEND_COOLDOWN_SEC);
    this.renvoiTimerSub = timer(1000, 1000)
      .pipe(take(OTP_RESEND_COOLDOWN_SEC), takeUntilDestroyed(this.destroyRef))
      .subscribe((tick) => {
        const restant = Math.max(0, OTP_RESEND_COOLDOWN_SEC - (tick + 1));
        this.delaiRenvoiOtpSec.set(restant);
      });
  }

  private reinitialiserDelaiRenvoiOtp(): void {
    this.renvoiTimerSub?.unsubscribe();
    this.renvoiTimerSub = undefined;
    this.delaiRenvoiOtpSec.set(0);
  }

  // Gestionnaires d'entrées typés (zéro any)
  private lireValeur(event: Event): string {
    return (event.target as HTMLInputElement | null)?.value ?? '';
  }

  onEmailConnexionInput(event: Event): void {
    this.emailConnexion.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onMotDePasseConnexionInput(event: Event): void {
    this.motDePasseConnexion.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  toggleAfficherMotDePasseConnexion(): void {
    this.afficherMotDePasseConnexion.update((v) => !v);
  }

  onIdentifiantOtpInput(event: Event): void {
    this.telephoneOuEmail.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onOtpInput(event: Event): void {
    this.codeOtp.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onPrenomInscriptionInput(event: Event): void {
    this.prenomInscription.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onNomInscriptionInput(event: Event): void {
    this.nomInscription.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onEmailInscriptionInput(event: Event): void {
    this.emailInscription.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onTelephoneInscriptionInput(event: Event): void {
    this.telephoneInscription.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onMotDePasseInscriptionInput(event: Event): void {
    this.motDePasseInscription.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onConfirmationMotDePasseInput(event: Event): void {
    this.confirmationMotDePasse.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  toggleAfficherMotDePasseInscription(): void {
    this.afficherMotDePasseInscription.update((v) => !v);
  }

  onCguChange(event: Event): void {
    const checked = (event.target as HTMLInputElement | null)?.checked ?? false;
    this.cguAcceptees.set(checked);
    this.messageErreur.set('');
  }

  onEmailResetInput(event: Event): void {
    this.emailReset.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onCodeOtpResetInput(event: Event): void {
    this.codeOtpReset.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onNouveauMotDePasseResetInput(event: Event): void {
    this.nouveauMotDePasseReset.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onConfirmationResetInput(event: Event): void {
    this.confirmationReset.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  onTelephoneLiaisonInput(event: Event): void {
    this.telephoneLiaison.set(this.lireValeur(event));
    if (this.otpLiaisonEnvoye()) {
      this.otpLiaisonEnvoye.set(false);
      this.codeOtpLiaison.set('');
      this.reinitialiserDelaiRenvoiOtp();
    }
    this.messageErreur.set('');
    this.messageInfo.set('');
  }

  onOtpLiaisonInput(event: Event): void {
    this.codeOtpLiaison.set(this.lireValeur(event));
    this.messageErreur.set('');
  }

  accederDemo(): void {
    if (this.isDemoMode) {
      this.authService.connexionDemo();
    }
  }

  // 1. Connexion classique Email (ou Téléphone) + Mot de passe
  soumettreConnexionMotDePasse(event: Event): void {
    event.preventDefault();
    if (!this.isConnexionMotDePasseValide()) {
      this.messageErreur.set('Veuillez saisir une adresse email (ou téléphone) valide et votre mot de passe.');
      return;
    }

    this.messageErreur.set('');
    this.messageInfo.set('');
    this.chargement.set(true);

    this.authService
      .connexionMotDePasse(this.emailConnexion().trim(), this.motDePasseConnexion())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (succes) => {
          this.chargement.set(false);
          if (succes) {
            this.naviguerApresConnexion();
          } else {
            this.messageErreur.set('Identifiant ou mot de passe incorrect.');
          }
        },
        error: (err: unknown) => {
          this.chargement.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(err, 'Identifiant ou mot de passe incorrect.')
          );
        },
      });
  }

  // 2. Inscription par Email + Mot de passe (téléphone optionnel)
  soumettreInscription(event: Event): void {
    event.preventDefault();
    if (!this.cguAcceptees()) {
      this.messageErreur.set(this.i18n.t('login.cguRequired'));
      return;
    }
    if (!this.isInscriptionValide()) {
      this.messageErreur.set(
        'Vérifiez tous les champs obligatoires (email valide, mot de passe de 6 caractères minimum identique à la confirmation).'
      );
      return;
    }

    this.messageErreur.set('');
    this.messageInfo.set('');
    this.chargement.set(true);

    this.authService
      .inscrire({
        email: this.emailInscription().trim().toLowerCase(),
        motDePasse: this.motDePasseInscription(),
        nom: this.nomInscription().trim(),
        prenom: this.prenomInscription().trim(),
        telephone: this.telephoneInscription().trim() || undefined,
        pays: 'Cameroun',
        cguAcceptees: true,
        versionCgu: '2026.1',
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (succes) => {
          this.chargement.set(false);
          if (succes) {
            this.naviguerApresConnexion();
          } else {
            this.messageErreur.set('Impossible de finaliser la création du compte.');
          }
        },
        error: (err: unknown) => {
          this.chargement.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(err, "Erreur lors de l'inscription. Vérifiez si cet email existe déjà.")
          );
        },
      });
  }

  // 3. Connexion sans mot de passe par code OTP (Email ou Téléphone)
  demanderOtp(estRenvoi = false): void {
    if (!this.isIdentifiantOtpValide()) {
      this.messageErreur.set(
        'Veuillez saisir une adresse email valide ou un numéro de téléphone (+237..., +33...).'
      );
      return;
    }
    if (estRenvoi && (this.delaiRenvoiOtpSec() > 0 || this.chargement())) {
      return;
    }

    this.messageErreur.set('');
    this.messageInfo.set('');
    this.chargement.set(true);

    this.authService
      .demanderOtp(this.telephoneOuEmail().trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.chargement.set(false);
          this.codeOtp.set('');
          this.etape.set('OTP');
          this.demarrerDelaiRenvoiOtp();
          if (estRenvoi) {
            this.messageInfo.set(
              this.isIdentifiantOtpEmail()
                ? `Un nouveau code OTP vient d’être renvoyé par email à ${this.telephoneOuEmail().trim()}.`
                : `Un nouveau code OTP vient d’être renvoyé sur WhatsApp / SMS au ${this.telephoneOuEmail().trim()}.`
            );
          }
        },
        error: (err: unknown) => {
          this.chargement.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(
              err,
              "Impossible d'envoyer le code OTP. Vérifiez la connexion à la passerelle API."
            )
          );
        },
      });
  }

  renvoyerOtp(): void {
    this.demanderOtp(true);
  }

  validerOtp(): void {
    if (!this.isOtpValide()) {
      this.messageErreur.set('Le code OTP doit comporter 6 chiffres.');
      return;
    }

    this.messageErreur.set('');
    this.chargement.set(true);

    this.authService
      .verifierOtp(this.telephoneOuEmail().trim(), this.codeOtp().trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (succes) => {
          this.chargement.set(false);
          if (succes) {
            this.naviguerApresConnexion();
          } else {
            this.messageErreur.set('Code OTP incorrect ou expiré.');
          }
        },
        error: (err: unknown) => {
          this.chargement.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(err, 'Code OTP incorrect ou expiré. Veuillez réessayer.')
          );
        },
      });
  }

  // 4. Mot de passe oublié (envoi code email + confirmation)
  demanderCodeReset(estRenvoi = false): void {
    if (!this.isEmailResetValide()) {
      this.messageErreur.set('Veuillez saisir une adresse email valide.');
      return;
    }
    if (estRenvoi && (this.delaiRenvoiOtpSec() > 0 || this.chargement())) {
      return;
    }

    this.messageErreur.set('');
    this.messageInfo.set('');
    this.chargement.set(true);

    this.authService
      .demanderReinitialisationMotDePasse(this.emailReset().trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.chargement.set(false);
          this.otpResetEnvoye.set(true);
          this.demarrerDelaiRenvoiOtp();
          this.messageInfo.set(
            estRenvoi
              ? 'Un nouveau code de réinitialisation vient d’être renvoyé dans votre boîte mail.'
              : res.message ||
                  'Si un compte existe pour cet email, un code à 6 chiffres vient d’être envoyé dans votre boîte mail.'
          );
        },
        error: (err: unknown) => {
          this.chargement.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(err, "Impossible d'envoyer le code de réinitialisation.")
          );
        },
      });
  }

  confirmerResetMotDePasse(event: Event): void {
    event.preventDefault();
    if (!this.isConfirmationResetValide()) {
      this.messageErreur.set(
        'Vérifiez le code à 6 chiffres et saisissez un nouveau mot de passe identique (6 caractères minimum).'
      );
      return;
    }

    this.messageErreur.set('');
    this.chargement.set(true);

    const emailCible = this.emailReset().trim().toLowerCase();

    this.authService
      .reinitialiserMotDePasse(emailCible, this.codeOtpReset().trim(), this.nouveauMotDePasseReset())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.chargement.set(false);
          this.emailConnexion.set(emailCible);
          this.motDePasseConnexion.set('');
          this.onglet.set('CONNEXION');
          this.methodeConnexion.set('EMAIL_MOT_DE_PASSE');
          this.etape.set('PRINCIPAL');
          this.messageInfo.set(
            'Mot de passe réinitialisé avec succès ! Connectez-vous maintenant avec votre nouveau mot de passe.'
          );
        },
        error: (err: unknown) => {
          this.chargement.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(err, 'Code OTP incorrect ou expiré. Veuillez réessayer.')
          );
        },
      });
  }

  // 5. Connexion Google OIDC + liaison téléphone optionnelle
  connexionGoogleFallbackOuPrompt(): void {
    this.messageErreur.set('');

    if (this.googleOidcPret()) {
      this.googleSsoService.promptSignIn();
      return;
    }

    if (!this.googleDevFallbackActif()) {
      this.messageErreur.set(
        'Google Sign-In nécessite la variable GOOGLE_WEB_CLIENT_ID côté serveur (voir SSO_GOOGLE_GUIDE.md).'
      );
      return;
    }

    this.isSocialLoading.set(true);
    this.authService
      .connexionSociale('GOOGLE')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (resultat) => {
          this.isSocialLoading.set(false);
          if (!resultat.succes) {
            this.messageErreur.set('Échec de la connexion avec Google.');
            return;
          }
          if (resultat.telephoneRequis) {
            this.etape.set('LIER_TELEPHONE');
          } else {
            this.naviguerApresConnexion();
          }
        },
        error: (err: unknown) => {
          this.isSocialLoading.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(err, 'Impossible de se connecter via Google.')
          );
        },
      });
  }

  connexionAvecApple(): void {
    if (this.isSocialLoading() || this.chargement()) {
      return;
    }
    this.messageErreur.set('');
    this.messageInfo.set('');
    this.isSocialLoading.set(true);

    if (this.appleEnabled() && this.appleClientId()) {
      this.socialProvidersSso
        .signInWithApple(this.appleClientId())
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: (res) => this.finaliserConnexionProvider('APPLE', res.token, res.nom, res.prenom),
          error: (err: unknown) => {
            this.isSocialLoading.set(false);
            this.messageErreur.set(
              this.extraireMessageErreur(err, 'Connexion Sign in with Apple annulée ou indisponible.')
            );
          },
        });
      return;
    }

    if (this.googleDevFallbackActif()) {
      this.finaliserConnexionProvider('APPLE');
      return;
    }

    this.isSocialLoading.set(false);
    this.messageErreur.set(
      this.i18n.isEn()
        ? 'Sign in with Apple is not configured yet on this server.'
        : 'Sign in with Apple n’est pas encore configuré sur ce serveur.'
    );
  }

  connexionAvecFacebook(): void {
    if (this.isSocialLoading() || this.chargement()) {
      return;
    }
    this.messageErreur.set('');
    this.messageInfo.set('');
    this.isSocialLoading.set(true);

    if (this.facebookEnabled() && this.facebookAppId()) {
      this.socialProvidersSso
        .signInWithFacebook(this.facebookAppId())
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: (res) => this.finaliserConnexionProvider('FACEBOOK', res.token),
          error: (err: unknown) => {
            this.isSocialLoading.set(false);
            this.messageErreur.set(
              this.extraireMessageErreur(err, 'Connexion Facebook annulée ou indisponible.')
            );
          },
        });
      return;
    }

    if (this.googleDevFallbackActif()) {
      this.finaliserConnexionProvider('FACEBOOK');
      return;
    }

    this.isSocialLoading.set(false);
    this.messageErreur.set(
      this.i18n.isEn()
        ? 'Facebook Login is not configured yet on this server.'
        : 'Facebook Login n’est pas encore configuré sur ce serveur.'
    );
  }

  private finaliserConnexionProvider(
    provider: 'APPLE' | 'FACEBOOK',
    token?: string,
    nom?: string,
    prenom?: string
  ): void {
    this.authService
      .connexionSociale(provider, token ? { token, nom, prenom } : undefined)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (resultat) => {
          this.isSocialLoading.set(false);
          if (!resultat.succes) {
            this.messageErreur.set(`Échec de la connexion avec ${provider}.`);
            return;
          }
          if (resultat.telephoneRequis) {
            this.etape.set('LIER_TELEPHONE');
          } else {
            this.naviguerApresConnexion();
          }
        },
        error: (err: unknown) => {
          this.isSocialLoading.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(err, `Impossible de se connecter via ${provider}.`)
          );
        },
      });
  }

  private finaliserConnexionGoogleOidc(idToken: string): void {
    this.messageErreur.set('');
    this.isSocialLoading.set(true);

    this.authService
      .connexionGoogleAvecToken(idToken)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (resultat) => {
          this.isSocialLoading.set(false);
          if (!resultat.succes) {
            this.messageErreur.set('Vérification Google OIDC refusée par le serveur.');
            return;
          }
          if (resultat.telephoneRequis) {
            this.etape.set('LIER_TELEPHONE');
          } else {
            this.naviguerApresConnexion();
          }
        },
        error: (err: unknown) => {
          this.isSocialLoading.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(
              err,
              'Impossible de valider votre compte Google auprès du serveur Njangi.'
            )
          );
        },
      });
  }

  demanderOtpLiaisonTelephone(estRenvoi = false): void {
    if (!this.isTelephoneLiaisonValide()) {
      this.messageErreur.set(
        'Veuillez renseigner un numéro de téléphone valide (ex: +237699123456 ou +33612345678).'
      );
      return;
    }
    if (estRenvoi && (this.delaiRenvoiOtpSec() > 0 || this.chargement())) {
      return;
    }

    this.messageErreur.set('');
    this.messageInfo.set('');
    this.chargement.set(true);

    this.authService
      .demanderOtp(this.telephoneLiaison().trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.chargement.set(false);
          this.otpLiaisonEnvoye.set(true);
          this.codeOtpLiaison.set('');
          this.demarrerDelaiRenvoiOtp();
          this.messageInfo.set(
            estRenvoi
              ? `Un nouveau code OTP vient d’être renvoyé au ${this.telephoneLiaison().trim()}.`
              : `Code OTP envoyé au ${this.telephoneLiaison().trim()}. Saisissez-le pour confirmer la liaison.`
          );
        },
        error: (err: unknown) => {
          this.chargement.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(err, "Impossible d'envoyer le code OTP de confirmation.")
          );
        },
      });
  }

  confirmerLiaisonTelephone(): void {
    if (!this.isTelephoneLiaisonValide()) {
      this.messageErreur.set(
        'Veuillez renseigner un numéro de téléphone valide (ex: +237699123456 ou +33612345678).'
      );
      return;
    }

    if (!this.otpLiaisonEnvoye()) {
      this.demanderOtpLiaisonTelephone();
      return;
    }

    if (!this.isOtpLiaisonValide()) {
      this.messageErreur.set('Veuillez saisir le code OTP à 6 chiffres reçu par SMS.');
      return;
    }

    this.messageErreur.set('');
    this.chargement.set(true);

    this.authService
      .lierTelephone(this.telephoneLiaison().trim(), this.codeOtpLiaison().trim())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (succes) => {
          this.chargement.set(false);
          if (succes) {
            this.naviguerApresConnexion();
          } else {
            this.messageErreur.set('Impossible de lier ce numéro de téléphone.');
          }
        },
        error: (err: unknown) => {
          this.chargement.set(false);
          this.messageErreur.set(
            this.extraireMessageErreur(err, 'Erreur lors de la liaison du numéro de téléphone.')
          );
        },
      });
  }

  ignorerLiaisonTelephone(): void {
    this.naviguerApresConnexion();
  }

  private naviguerApresConnexion(): void {
    const redirect = this.route.snapshot.queryParamMap.get('redirect');
    if (redirect && redirect.startsWith('/')) {
      this.router.navigateByUrl(redirect);
      return;
    }
    this.router.navigate(['/dashboard']);
  }

  private extraireMessageErreur(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse) {
      const body = error.error as (Partial<ProblemDetail> & { message?: string }) | string | null;
      if (typeof body === 'string' && body.trim().length > 0) {
        return body;
      }
      if (body && typeof body === 'object') {
        if (body.detail) {
          return body.detail;
        }
        if (body.message) {
          return body.message;
        }
        if (body.title) {
          return body.title;
        }
      }
    }
    if (error instanceof Error && error.message) {
      return error.message;
    }
    return fallback;
  }
}
