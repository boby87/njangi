import { Injectable, PLATFORM_ID, computed, effect, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';

export type NjangiLang = 'fr' | 'en';

const LANG_STORAGE_KEY = 'njangi_lang';

const TRANSLATIONS: Record<NjangiLang, Record<string, string>> = {
  fr: {
    'brand.subtitle': 'Gouvernance & Tontines',
    'nav.tontine': 'Tontine :',
    'nav.createFirst': '+ Créer ma première tontine',
    'nav.myRole': 'Mon rôle :',
    'nav.seatRotating': 'Siège Rotatif',
    'nav.seatFixed': 'Siège Fixe',
    'nav.notifications': 'Notifications',
    'nav.unread': 'non lue(s)',
    'nav.readAll': 'Tout lire',
    'nav.noNotifications': 'Aucune notification pour le moment.',
    'nav.logout': 'Déconnexion',
    'nav.themeToLight': 'Passer en mode clair (plein soleil)',
    'nav.themeToDark': 'Passer en mode sombre',
    'sidebar.activeSession': 'Session active',
    'sidebar.notStarted': 'Non démarrée',
    'sidebar.totalTreasury': 'Caisse totale :',
    'sidebar.noActiveGroup': 'Aucune tontine active',
    'sidebar.noActiveGroupHint': "Créez votre groupe ou entrez un code d'invitation.",
    'sidebar.createGroup': '+ Créer une tontine',
    'sidebar.dashboard': 'Tableau de Bord',
    'sidebar.myStatus': 'Mon État & Relevé',
    'sidebar.groups': 'Groupes & Mandats',
    'sidebar.members': 'Membres',
    'sidebar.meetings': 'Séances & PV',
    'sidebar.contributions': 'Cotisations & Pot',
    'sidebar.njangiV2': 'Prêts, Parts & Enchères',
    'sidebar.payments': 'Caisse & Reçus',
    'sidebar.penalties': 'Pénalités',
    'sidebar.chat': 'Chat & Annonces',
    'sidebar.statistics': 'Statistiques & Audit',
    'sidebar.guide': 'Guide Pilote & Aide',
    'sidebar.legal': 'Mentions & RGPD',
    'profil.backDashboard': '← Tableau de bord',
    'profil.logout': 'Déconnexion',
    'profil.rgpdTitle': 'Confidentialité & Droits RGPD',
    'profil.rgpdSubtitle': 'Accès, portabilité JSON et droit à l’oubli (Art. 15, 17 & 20 du RGPD)',
    'profil.exportJson': 'Exporter mes données (JSON)',
    'profil.exporting': 'Export en cours...',
    'profil.deleteAccount': 'Supprimer / Anonymiser mon compte',
    'profil.deleteConfirmTitle': 'Confirmer la suppression définitive',
    'profil.deleteConfirmHint':
      'Vos données personnelles (nom, email, téléphone, photo) seront définitivement anonymisées et toutes vos sessions révoquées. Les écritures financières passées restent conservées de façon anonyme pour la transparence comptable.',
    'profil.deleteConfirmBtn': 'Oui, anonymiser définitivement',
    'profil.cancel': 'Annuler',
    'profil.viewLegal': 'Lire les CGU & Politique de confidentialité',
    'legal.title': 'Mentions Légales, CGU & Confidentialité (RGPD)',
    'legal.subtitle': 'Transparence, protection des données personnelles et gouvernance communautaire Njangi',
    'legal.back': '← Retour',
    'login.cguConsentPrefix': "J'accepte les",
    'login.cguLink': 'CGU et la Politique de confidentialité (RGPD)',
    'login.cguRequired': 'Veuillez accepter les CGU et la Politique de confidentialité pour créer votre compte.',
    'groups.title': 'Mes Groupes de Tontine',
    'groups.subtitle': 'Vous appartenez à plusieurs tontines simultanément. Votre rôle et vos privilèges s’adaptent à chaque groupe.',
    'groups.createBtn': 'Créer une Tontine (Njangi)',
    'groups.selected': 'Groupe sélectionné',
    'groups.switchHere': 'Basculer ici',
    'groups.detailsLink': 'Détails & Mandats →',
    'groups.manualApproval': 'Approbation manuelle du Président',
    'groups.manualApprovalHint': 'Les invités par lien/code restent en attente jusqu’à validation manuelle du Président ou du Secrétaire.',
    'groups.uploadCrest': 'Changer le blason',
    'groups.pendingRequests': 'Demandes d’adhésion en attente',
    'groups.approve': '✓ Approuver',
    'groups.reject': '✕ Refuser',
    'groups.createTitle': 'Créer un Nouveau Groupe Njangi',
    'groups.createSubmit': 'Créer la tontine et inviter les membres',
    'members.title': 'Membres de la Tontine',
    'meetings.title': 'Séances & Procès-Verbaux',
    'contributions.title': 'Cotisations & Tour de Pot',
    'payments.title': 'Caisse, Reçus & Mobile Money',
    'penalties.title': 'Pénalités & Discipline',
    'stats.title': 'Statistiques Financières & Journal d’Audit',
    'common.cancel': 'Annuler',
    'common.save': 'Enregistrer',
    'common.members': 'Membres',
    'common.totalTreasury': 'Caisse totale',
  },
  en: {
    'brand.subtitle': 'Governance & Tontines',
    'nav.tontine': 'Group:',
    'nav.createFirst': '+ Create my first group',
    'nav.myRole': 'My role:',
    'nav.seatRotating': 'Rotating Venue',
    'nav.seatFixed': 'Fixed Venue',
    'nav.notifications': 'Notifications',
    'nav.unread': 'unread',
    'nav.readAll': 'Mark all read',
    'nav.noNotifications': 'No notifications yet.',
    'nav.logout': 'Sign out',
    'nav.themeToLight': 'Switch to high-contrast light mode',
    'nav.themeToDark': 'Switch to dark mode',
    'sidebar.activeSession': 'Active session',
    'sidebar.notStarted': 'Not started',
    'sidebar.totalTreasury': 'Total treasury:',
    'sidebar.noActiveGroup': 'No active group',
    'sidebar.noActiveGroupHint': 'Create your group or join with an invitation code.',
    'sidebar.createGroup': '+ Create a group',
    'sidebar.dashboard': 'Dashboard',
    'sidebar.myStatus': 'My Status & Statement',
    'sidebar.groups': 'Groups & Terms',
    'sidebar.members': 'Members',
    'sidebar.meetings': 'Meetings & Minutes',
    'sidebar.contributions': 'Contributions & Pot',
    'sidebar.njangiV2': 'Loans, Shares & Auctions',
    'sidebar.payments': 'Treasury & Receipts',
    'sidebar.penalties': 'Penalties',
    'sidebar.chat': 'Chat & Announcements',
    'sidebar.statistics': 'Statistics & Audit',
    'sidebar.guide': 'Pilot Quick Start Guide',
    'sidebar.legal': 'Legal & GDPR',
    'profil.backDashboard': '← Dashboard',
    'profil.logout': 'Sign out',
    'profil.rgpdTitle': 'Privacy & GDPR Rights',
    'profil.rgpdSubtitle': 'Data access, JSON portability and right to erasure (GDPR Art. 15, 17 & 20)',
    'profil.exportJson': 'Export my personal data (JSON)',
    'profil.exporting': 'Exporting...',
    'profil.deleteAccount': 'Delete / Anonymize my account',
    'profil.deleteConfirmTitle': 'Confirm permanent account anonymization',
    'profil.deleteConfirmHint':
      'Your personal data (name, email, phone, photo) will be permanently anonymized and all active sessions revoked. Historical financial records remain anonymized for ledger integrity.',
    'profil.deleteConfirmBtn': 'Yes, permanently anonymize',
    'profil.cancel': 'Cancel',
    'profil.viewLegal': 'Read Terms & Privacy Policy',
    'legal.title': 'Legal Notice, Terms & Privacy Policy (GDPR)',
    'legal.subtitle': 'Transparency, personal data protection and Njangi community governance',
    'legal.back': '← Back',
    'login.cguConsentPrefix': 'I accept the',
    'login.cguLink': 'Terms of Service & Privacy Policy (GDPR)',
    'login.cguRequired': 'Please accept the Terms of Service & Privacy Policy to create your account.',
    'groups.title': 'My Tontine Groups',
    'groups.subtitle': 'You can belong to multiple groups at once. Your role and permissions adapt automatically per group.',
    'groups.createBtn': 'Create a Group (Njangi)',
    'groups.selected': 'Active group',
    'groups.switchHere': 'Switch here',
    'groups.detailsLink': 'Details & Board →',
    'groups.manualApproval': 'Manual President approval',
    'groups.manualApprovalHint': 'Members joining via invite link/code stay pending until manually approved by the President or Secretary.',
    'groups.uploadCrest': 'Upload group crest',
    'groups.pendingRequests': 'Pending membership requests',
    'groups.approve': '✓ Approve',
    'groups.reject': '✕ Reject',
    'groups.createTitle': 'Create a New Njangi Group',
    'groups.createSubmit': 'Create group and invite members',
    'members.title': 'Group Members',
    'meetings.title': 'Meetings & Official Minutes',
    'contributions.title': 'Contributions & Pot Rotation',
    'payments.title': 'Treasury, Receipts & Mobile Money',
    'penalties.title': 'Penalties & Discipline',
    'stats.title': 'Financial Statistics & Audit Log',
    'common.cancel': 'Cancel',
    'common.save': 'Save',
    'common.members': 'Members',
    'common.totalTreasury': 'Total treasury',
  },
};

/**
 * Internationalisation réactive FR / EN pilotée par Signals (F-25).
 * Compatible SSR et détection ChangeDetectionStrategy.OnPush.
 */
@Injectable({
  providedIn: 'root',
})
export class I18nService {
  private readonly platformId = inject(PLATFORM_ID);

  readonly lang = signal<NjangiLang>(this.restaurerLangue());
  readonly isEn = computed<boolean>(() => this.lang() === 'en');

  constructor() {
    effect(() => {
      const current = this.lang();
      if (isPlatformBrowser(this.platformId)) {
        document.documentElement.lang = current;
        try {
          localStorage.setItem(LANG_STORAGE_KEY, current);
        } catch {
          // Ignorer si le stockage local est bloqué
        }
      }
    });
  }

  t(key: string): string {
    const dict = TRANSLATIONS[this.lang()];
    return dict[key] ?? TRANSLATIONS.fr[key] ?? key;
  }

  toggleLang(): void {
    this.lang.update((current) => (current === 'fr' ? 'en' : 'fr'));
  }

  setLang(lang: NjangiLang): void {
    this.lang.set(lang);
  }

  private restaurerLangue(): NjangiLang {
    if (!isPlatformBrowser(this.platformId)) {
      return 'fr';
    }
    try {
      const saved = localStorage.getItem(LANG_STORAGE_KEY);
      if (saved === 'fr' || saved === 'en') {
        return saved;
      }
    } catch {
      // Fallback FR
    }
    return 'fr';
  }
}
