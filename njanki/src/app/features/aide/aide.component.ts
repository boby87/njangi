import {
  ChangeDetectionStrategy,
  Component,
  PLATFORM_ID,
  computed,
  inject,
  signal,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { ThemeService } from '@core/services/theme.service';
import { BrandLogoComponent } from '@shared/ui/brand-logo/brand-logo.component';

export type GuideRoleFiltre = 'TOUS' | 'CREATEUR' | 'PRESIDENT' | 'TRESORIER' | 'SECRETAIRE' | 'MEMBRE';

export interface GuideRoleCard {
  readonly role: Exclude<GuideRoleFiltre, 'TOUS'>;
  readonly badgeFr: string;
  readonly badgeEn: string;
  readonly titreFr: string;
  readonly titreEn: string;
  readonly actionsFr: ReadonlyArray<string>;
  readonly actionsEn: ReadonlyArray<string>;
  readonly accentClass: string;
}

export interface GuideFaqItem {
  readonly id: string;
  readonly questionFr: string;
  readonly questionEn: string;
  readonly reponseFr: string;
  readonly reponseEn: string;
}

const ROLE_CARDS: ReadonlyArray<GuideRoleCard> = [
  {
    role: 'CREATEUR',
    badgeFr: 'Créateur (Fondateur)',
    badgeEn: 'Founder / Creator',
    titreFr: 'Initialiser la tontine en 5 minutes',
    titreEn: 'Initialize the group in 5 minutes',
    actionsFr: [
      'Créer le groupe (siège fixe ou rotatif, périodicité, cotisation de base, approbation manuelle optionnelle).',
      'Téléverser le blason / photo officielle de la tontine dans Groupes → Détails.',
      'Partager le lien WhatsApp (/rejoindre/CODE) pour réunir au moins 3 membres.',
      'Lancer l’élection du 1er bureau : vos droits techniques basculent alors automatiquement au Président.',
    ],
    actionsEn: [
      'Create the group (fixed or rotating venue, frequency, base contribution, optional manual approval).',
      'Upload the group emblem/crest under Groups → Details.',
      'Share the WhatsApp invite link (/rejoindre/CODE) to gather at least 3 founding members.',
      'Elect the first executive board: founder technical rights automatically transfer to the President.',
    ],
    accentClass: 'border-emerald-500/40 bg-emerald-950/20',
  },
  {
    role: 'PRESIDENT',
    badgeFr: 'Président',
    badgeEn: 'President',
    titreFr: 'Diriger les séances et garantir la discipline',
    titreEn: 'Lead meetings and uphold group governance',
    actionsFr: [
      'Démarrer la Session #1 (cycle financier) et lancer le tirage au sort cryptographique du pot.',
      'Approuver ou refuser les demandes d’adhésion si l’approbation manuelle est activée.',
      'Ouvrir la séance en direct, épingler les annonces officielles dans le Chat et prononcer les sanctions selon le barème.',
      'Consulter la chaîne d’audit SHA-256 et les bilans PDF/CSV certifiés.',
    ],
    actionsEn: [
      'Start Session #1 (financial cycle) and run the cryptographic random draw for pot order.',
      'Approve or reject pending membership requests when manual approval is enabled.',
      'Run live meetings, pin official announcements in Group Chat, and apply scheduled fines.',
      'Inspect the tamper-evident SHA-256 audit chain and certified PDF/CSV reports.',
    ],
    accentClass: 'border-purple-500/40 bg-purple-950/20',
  },
  {
    role: 'TRESORIER',
    badgeFr: 'Trésorier',
    badgeEn: 'Treasurer',
    titreFr: 'Sécuriser chaque franc XAF encaissé et décaissé',
    titreEn: 'Secure every XAF collected and disbursed',
    actionsFr: [
      'Enregistrer les paiements Cash avec photo ou scan PDF obligatoire du reçu physique signé.',
      'Valider les cotisations Mobile Money (MTN MoMo / Orange Money) et Carte Diaspora (EUR/USD/GBP/CAD → XAF).',
      'Décaisser le pot au bénéficiaire du tour avec double validation OTP (2FA) et déduction transparente des frais.',
      'Télécharger les quittances PDF certifiées SHA-256 pour chaque paiement.',
    ],
    actionsEn: [
      'Record Cash payments with mandatory photo or PDF scan of the signed physical receipt.',
      'Reconcile Mobile Money (MTN MoMo / Orange Money) and Diaspora Card (EUR/USD/GBP/CAD → XAF) payments.',
      'Disburse the rotating pot with 2FA OTP verification and transparent management fee deduction.',
      'Download SHA-256 certified PDF receipts for every transaction.',
    ],
    accentClass: 'border-amber-500/40 bg-amber-950/20',
  },
  {
    role: 'SECRETAIRE',
    badgeFr: 'Secrétaire',
    badgeEn: 'Secretary',
    titreFr: 'Tenir les présences, le quorum et les procès-verbaux',
    titreEn: 'Track attendance, quorum and official minutes',
    actionsFr: [
      'Effectuer l’appel nominal en direct (Présent, Retard, Excusé, Absent non justifié).',
      'Rédiger le compte-rendu de séance et générer le Procès-Verbal PDF officiel téléchargeable par tous.',
      'Assister le Président pour l’approbation des nouveaux membres et les convocations.',
    ],
    actionsEn: [
      'Take live roll call attendance (Present, Late, Excused, Unexcused absence).',
      'Write session minutes and generate official downloadable PDF minutes for all members.',
      'Assist the President with member approvals and meeting notices.',
    ],
    accentClass: 'border-sky-500/40 bg-sky-950/20',
  },
  {
    role: 'MEMBRE',
    badgeFr: 'Membre / Auditeur',
    badgeEn: 'Member / Auditor',
    titreFr: 'Cotiser en toute transparence et suivre son tour de pot',
    titreEn: 'Contribute transparently and track your pot turn',
    actionsFr: [
      'Consulter ses cotisations multi-caisses (Pot rotatif, Secours/décès, Réserve, Collectes événementielles).',
      'Payer via Mobile Money, Cash (reçu photo) ou Carte Diaspora depuis l’étranger.',
      'Accuser réception lors du versement de son pot et télécharger ses reçus PDF certifiés.',
      'Recevoir automatiquement les rappels J-3 avant séance et J+2 en cas de retard (Email + Push).',
    ],
    actionsEn: [
      'Track multi-fund contributions (Rotating pot, Solidarity, Reserve, Event collections).',
      'Pay via Mobile Money, signed Cash receipt, or Diaspora Card from abroad.',
      'Confirm beneficiary receipt when receiving the pot and download certified PDF receipts.',
      'Receive automated J-3 meeting reminders and J+2 overdue notices via Email and Push.',
    ],
    accentClass: 'border-slate-700 bg-slate-900/80',
  },
];

const FAQ_ITEMS: ReadonlyArray<GuideFaqItem> = [
  {
    id: 'session-vs-mandat',
    questionFr: 'Quelle est la différence entre une Session et un Mandat de Bureau ?',
    questionEn: 'What is the difference between a Session and a Board Term?',
    reponseFr:
      'La Session est le cycle financier complet (ex. 12 tours) au cours duquel chaque membre cotise et reçoit le pot. Le Mandat est la période de gouvernance du bureau élu (Président, Trésorier, Secrétaire) : il peut couvrir plusieurs sessions ou être renouvelé sans interrompre les comptes.',
    reponseEn:
      'A Session is the complete financial cycle (e.g. 12 rounds) where every member contributes and receives the pot. A Board Term is the elected officers’ governance period (President, Treasurer, Secretary) which can span multiple sessions.',
  },
  {
    id: 'cash-proof',
    questionFr: 'Pourquoi la photo du reçu est-elle obligatoire pour un paiement en espèces ?',
    questionEn: 'Why is a receipt photo mandatory for cash payments?',
    reponseFr:
      'C’est la règle de confiance fondamentale de Njangi : aucun paiement Cash ne peut être validé sans pièce jointe (photo smartphone ou PDF signé, max 5 Mo), stockée de façon sécurisée et horodatée dans le journal d’audit SHA-256 pour éliminer tout litige.',
    reponseEn:
      'It is Njangi’s core trust guarantee: no Cash entry can be validated without an attached signed receipt photo or PDF (up to 5 MB), stored securely and timestamped in the SHA-256 audit log to eliminate disputes.',
  },
  {
    id: 'whatsapp-approval',
    questionFr: 'Comment empêcher des inconnus d’entrer via un lien WhatsApp transféré ?',
    questionEn: 'How can we stop strangers from joining via a forwarded WhatsApp link?',
    reponseFr:
      'Activez l’option « Approbation manuelle du Président » lors de la création de la tontine. Toute personne cliquant sur /rejoindre/CODE passe en statut EN_ATTENTE jusqu’à validation explicite du Président ou du Secrétaire dans Groupes → Détails.',
    reponseEn:
      'Enable “Manual President approval” when creating the group. Anyone clicking /rejoindre/CODE is placed in PENDING status until explicitly approved by the President or Secretary in Groups → Details.',
  },
  {
    id: 'diaspora',
    questionFr: 'Un membre basé en Europe, aux USA ou au Canada peut-il cotiser ?',
    questionEn: 'Can a diaspora member in Europe, the US or Canada contribute?',
    reponseFr:
      'Oui : dans Paiements, le canal « Carte Diaspora » convertit automatiquement le montant XAF en EUR (parité fixe BEAC 655,957), USD, GBP ou CAD et génère un paiement carte sécurisé Stripe crédité directement en XAF dans la caisse du groupe.',
    reponseEn:
      'Yes: in Payments, the “Diaspora Card” channel converts XAF into EUR (fixed BEAC parity 655.957), USD, GBP or CAD and initiates a secure Stripe card checkout credited in XAF to the group ledger.',
  },
];

@Component({
  selector: 'app-aide',
  standalone: true,
  imports: [CommonModule, RouterLink, BrandLogoComponent],
  templateUrl: './aide.component.html',
  styleUrl: './aide.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AideComponent {
  readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  readonly themeService = inject(ThemeService);
  private readonly platformId = inject(PLATFORM_ID);

  readonly estConnecte = this.authService.estConnecte;
  readonly roleFiltre = signal<GuideRoleFiltre>('TOUS');
  readonly faqOuverteId = signal<string | null>('session-vs-mandat');

  readonly filtresRoles: ReadonlyArray<{ id: GuideRoleFiltre; labelFr: string; labelEn: string }> = [
    { id: 'TOUS', labelFr: 'Tous les rôles', labelEn: 'All roles' },
    { id: 'CREATEUR', labelFr: 'Créateur', labelEn: 'Founder' },
    { id: 'PRESIDENT', labelFr: 'Président', labelEn: 'President' },
    { id: 'TRESORIER', labelFr: 'Trésorier', labelEn: 'Treasurer' },
    { id: 'SECRETAIRE', labelFr: 'Secrétaire', labelEn: 'Secretary' },
    { id: 'MEMBRE', labelFr: 'Membre / Auditeur', labelEn: 'Member / Auditor' },
  ];

  readonly faqs = FAQ_ITEMS;

  readonly cartesVisibles = computed<ReadonlyArray<GuideRoleCard>>(() => {
    const f = this.roleFiltre();
    if (f === 'TOUS') {
      return ROLE_CARDS;
    }
    return ROLE_CARDS.filter((c) => c.role === f);
  });

  choisirRole(role: GuideRoleFiltre): void {
    this.roleFiltre.set(role);
  }

  basculerFaq(id: string): void {
    this.faqOuverteId.update((current) => (current === id ? null : id));
  }

  imprimerGuide(): void {
    if (isPlatformBrowser(this.platformId)) {
      window.print();
    }
  }
}
