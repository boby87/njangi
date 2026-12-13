import { Routes } from '@angular/router';
import { authGuard, guestGuard } from '@core/guards/auth.guard';
import { SeoConfig } from '@core/services/seo.service';

const FAQ_AIDE_JSONLD: Record<string, unknown> = {
  '@context': 'https://schema.org',
  '@type': 'FAQPage',
  mainEntity: [
    {
      '@type': 'Question',
      name: 'Comment créer et gérer une tontine camerounaise sur Njangi ?',
      acceptedAnswer: {
        '@type': 'Answer',
        text: 'Créez votre tontine gratuitement en 2 minutes sur njangi.kopsdev.com, définissez le siège (fixe ou rotatif), le montant de cotisation en FCFA (XAF) et invitez vos membres par lien ou QR Code.',
      },
    },
    {
      '@type': 'Question',
      name: 'Combien coûte la plateforme Njangi pour une association ?',
      acceptedAnswer: {
        '@type': 'Answer',
        text: 'Le forfait Découverte est gratuit jusqu’à 15 membres actifs. Le forfait Association Pro (jusqu’à 60 membres avec prêts, cassation, demi-parts, enchères, vitrine et import Excel) coûte 5 000 FCFA/mois avec 14 jours d’essai gratuit.',
      },
    },
    {
      '@type': 'Question',
      name: 'Les membres de la Diaspora peuvent-ils participer aux séances ?',
      acceptedAnswer: {
        '@type': 'Answer',
        text: 'Oui. Njangi gère les numéros internationaux E.164, les procurations en séance comptées dans le quorum, les paiements Diaspora et les bilans partagés en 1 clic sur WhatsApp.',
      },
    },
    {
      '@type': 'Question',
      name: 'Peut-on importer une tontine déjà gérée sur Excel ?',
      acceptedAnswer: {
        '@type': 'Answer',
        text: 'Oui. L’assistant d’import Excel (.xlsx) et CSV multi-onglets permet de reprendre vos membres, l’historique des cotisations et les prêts en cours en quelques clics.',
      },
    },
  ],
};

const PRIVATE_SEO = (pageTitle: string): Partial<SeoConfig> => ({
  title: `${pageTitle} — Njangi`,
  description: 'Espace privé sécurisé de gestion de votre tontine sur la plateforme Njangi.',
  robots: 'noindex, nofollow',
});

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    data: {
      seo: {
        title: 'Njangi — Application de Gestion de Tontine Camerounaise & Diaspora (FCFA)',
        description:
          'Digitalisez votre tontine camerounaise (Njangi) au Cameroun et dans la Diaspora : séances live, QR Code d’émargement, Indice de Fiabilité 0-100, prêts & cassation, caisse secours, procurations, reçus PDF certifiés SHA-256 et import Excel.',
        robots: 'index, follow',
      } satisfies Partial<SeoConfig>,
    },
    loadComponent: () => import('./features/home/home.component').then(m => m.HomeComponent)
  },
  {
    path: 'login',
    canActivate: [guestGuard],
    data: {
      seo: {
        title: 'Connexion & Inscription — Plateforme Njangi',
        description: 'Connectez-vous ou créez votre compte membre Njangi (Email, WhatsApp OTP ou Google) pour accéder à vos tontines.',
        robots: 'noindex, nofollow',
      } satisfies Partial<SeoConfig>,
    },
    loadComponent: () => import('./features/auth/login/login.component').then(m => m.LoginComponent)
  },
  {
    path: 'legal',
    data: {
      seo: {
        title: 'Mentions Légales, CGU & Confidentialité RGPD — Njangi',
        description: 'Conditions générales d’utilisation, protection des données personnelles (RGPD) et traçabilité financière SHA-256 de la plateforme Njangi.',
        robots: 'index, follow',
      } satisfies Partial<SeoConfig>,
    },
    loadComponent: () => import('./features/legal/legal.component').then(m => m.LegalComponent)
  },
  {
    path: 'aide',
    data: {
      seo: {
        title: 'Guide Pratique & FAQ — Comment gérer sa tontine sur Njangi',
        description: 'Guide complet pour Présidents, Trésoriers, Secrétaires et Membres : créer une tontine, émargement QR, cotisations, prêts & cassation, procurations Diaspora et import Excel.',
        robots: 'index, follow',
        jsonLd: FAQ_AIDE_JSONLD,
      } satisfies Partial<SeoConfig>,
    },
    loadComponent: () => import('./features/aide/aide.component').then(m => m.AideComponent)
  },
  {
    path: 'rejoindre/:code',
    data: { seo: PRIVATE_SEO('Rejoindre une tontine') },
    loadComponent: () =>
      import('./features/groupes/rejoindre-groupe/rejoindre-groupe.component').then(
        m => m.RejoindreGroupeComponent
      )
  },
  {
    path: 'tontine/:slug',
    data: {
      seo: {
        title: 'Page Vitrine de Tontine — Activités, Sorties & Galerie Njangi',
        description: 'Découvrez la vie communautaire, les événements, sorties, photos et vidéos officielles de cette tontine sur la plateforme Njangi.',
        robots: 'index, follow',
      } satisfies Partial<SeoConfig>,
    },
    loadComponent: () =>
      import('./features/tontine-vitrine/tontine-vitrine.component').then(
        m => m.TontineVitrineComponent
      )
  },
  {
    path: 'reunions/emarger/:reunionId',
    data: { seo: PRIVATE_SEO('Émargement Express QR Code') },
    loadComponent: () =>
      import('./features/reunions/emargement-qr/emargement-qr.component').then(
        m => m.EmargementQrComponent
      )
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./layout/main-layout/main-layout.component').then(m => m.MainLayoutComponent),
    children: [
      {
        path: 'dashboard',
        data: { seo: PRIVATE_SEO('Tableau de bord') },
        loadComponent: () => import('./features/dashboard/dashboard.component').then(m => m.DashboardComponent)
      },
      {
        path: 'mon-etat',
        data: { seo: PRIVATE_SEO('Mon État & Relevé Personnel') },
        loadComponent: () => import('./features/mon-etat/mon-etat.component').then(m => m.MonEtatComponent)
      },
      {
        path: 'groupes',
        data: { seo: PRIVATE_SEO('Mes Tontines') },
        loadComponent: () => import('./features/groupes/groupe-list/groupe-list.component').then(m => m.GroupeListComponent)
      },
      {
        path: 'groupes/creer',
        data: { seo: PRIVATE_SEO('Créer une tontine') },
        loadComponent: () => import('./features/groupes/groupe-create/groupe-create.component').then(m => m.GroupeCreateComponent)
      },
      {
        path: 'groupes/:id',
        data: { seo: PRIVATE_SEO('Gestion de la tontine') },
        loadComponent: () => import('./features/groupes/groupe-detail/groupe-detail.component').then(m => m.GroupeDetailComponent)
      },
      {
        path: 'membres',
        data: { seo: PRIVATE_SEO('Membres & Rôles') },
        loadComponent: () => import('./features/membres/membre-list/membre-list.component').then(m => m.MembreListComponent)
      },
      {
        path: 'reunions',
        data: { seo: PRIVATE_SEO('Séances & Réunions en direct') },
        loadComponent: () => import('./features/reunions/reunion-live/reunion-live.component').then(m => m.ReunionLiveComponent)
      },
      {
        path: 'reunions/compte-rendu',
        data: { seo: PRIVATE_SEO('Comptes-rendus & PV') },
        loadComponent: () => import('./features/reunions/compte-rendu/compte-rendu.component').then(m => m.CompteRenduComponent)
      },
      {
        path: 'cotisations',
        data: { seo: PRIVATE_SEO('Cotisations Multi-Caisses') },
        loadComponent: () => import('./features/cotisations/cotisation-list/cotisation-list.component').then(m => m.CotisationListComponent)
      },
      {
        path: 'cotisations/pot',
        data: { seo: PRIVATE_SEO('Tour de Pot & Cagnotte') },
        loadComponent: () => import('./features/cotisations/pot-tour/pot-tour.component').then(m => m.PotTourComponent)
      },
      {
        path: 'njangi-avance',
        data: { seo: PRIVATE_SEO('Prêts, Cassation, Parts, Enchères & Secours') },
        loadComponent: () => import('./features/njangi-v2/njangi-v2.component').then(m => m.NjangiV2Component)
      },
      {
        path: 'paiements',
        data: { seo: PRIVATE_SEO('Paiements & Reçus certifiés') },
        loadComponent: () => import('./features/paiements/paiement-form/paiement-form.component').then(m => m.PaiementFormComponent)
      },
      {
        path: 'penalites',
        data: { seo: PRIVATE_SEO('Discipline & Pénalités') },
        loadComponent: () => import('./features/penalites/penalite-list/penalite-list.component').then(m => m.PenaliteListComponent)
      },
      {
        path: 'statistiques',
        data: { seo: PRIVATE_SEO('Statistiques & Bilans PDF') },
        loadComponent: () => import('./features/statistiques/statistiques.component').then(m => m.StatistiquesComponent)
      },
      {
        path: 'chat',
        data: { seo: PRIVATE_SEO('Salon de discussion') },
        loadComponent: () => import('./features/chat/chat.component').then(m => m.ChatComponent)
      },
      {
        path: 'profil',
        data: { seo: PRIVATE_SEO('Mon Profil & KYC') },
        loadComponent: () => import('./features/profil/profil.component').then(m => m.ProfilComponent)
      },
      {
        path: 'abonnements',
        data: { seo: PRIVATE_SEO('Forfaits & Abonnement SaaS') },
        loadComponent: () => import('./features/saas/abonnement/abonnement.component').then(m => m.AbonnementComponent)
      },
      {
        path: 'super-admin',
        data: { seo: PRIVATE_SEO('Console Super-Admin') },
        loadComponent: () => import('./features/saas/super-admin/super-admin.component').then(m => m.SuperAdminComponent)
      }
    ]
  },
  {
    path: '**',
    redirectTo: ''
  }
];
