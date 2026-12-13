import { Routes } from '@angular/router';
import { authGuard, guestGuard } from '@core/guards/auth.guard';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: () => import('./features/home/home.component').then(m => m.HomeComponent)
  },
  {
    path: 'login',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login/login.component').then(m => m.LoginComponent)
  },
  {
    path: 'legal',
    loadComponent: () => import('./features/legal/legal.component').then(m => m.LegalComponent)
  },
  {
    path: 'aide',
    loadComponent: () => import('./features/aide/aide.component').then(m => m.AideComponent)
  },
  {
    path: 'rejoindre/:code',
    loadComponent: () =>
      import('./features/groupes/rejoindre-groupe/rejoindre-groupe.component').then(
        m => m.RejoindreGroupeComponent
      )
  },
  {
    path: 'tontine/:slug',
    loadComponent: () =>
      import('./features/tontine-vitrine/tontine-vitrine.component').then(
        m => m.TontineVitrineComponent
      )
  },
  {
    path: 'reunions/emarger/:reunionId',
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
        loadComponent: () => import('./features/dashboard/dashboard.component').then(m => m.DashboardComponent)
      },
      {
        path: 'mon-etat',
        loadComponent: () => import('./features/mon-etat/mon-etat.component').then(m => m.MonEtatComponent)
      },
      {
        path: 'groupes',
        loadComponent: () => import('./features/groupes/groupe-list/groupe-list.component').then(m => m.GroupeListComponent)
      },
      {
        path: 'groupes/creer',
        loadComponent: () => import('./features/groupes/groupe-create/groupe-create.component').then(m => m.GroupeCreateComponent)
      },
      {
        path: 'groupes/:id',
        loadComponent: () => import('./features/groupes/groupe-detail/groupe-detail.component').then(m => m.GroupeDetailComponent)
      },
      {
        path: 'membres',
        loadComponent: () => import('./features/membres/membre-list/membre-list.component').then(m => m.MembreListComponent)
      },
      {
        path: 'reunions',
        loadComponent: () => import('./features/reunions/reunion-live/reunion-live.component').then(m => m.ReunionLiveComponent)
      },
      {
        path: 'reunions/compte-rendu',
        loadComponent: () => import('./features/reunions/compte-rendu/compte-rendu.component').then(m => m.CompteRenduComponent)
      },
      {
        path: 'cotisations',
        loadComponent: () => import('./features/cotisations/cotisation-list/cotisation-list.component').then(m => m.CotisationListComponent)
      },
      {
        path: 'cotisations/pot',
        loadComponent: () => import('./features/cotisations/pot-tour/pot-tour.component').then(m => m.PotTourComponent)
      },
      {
        path: 'njangi-avance',
        loadComponent: () => import('./features/njangi-v2/njangi-v2.component').then(m => m.NjangiV2Component)
      },
      {
        path: 'paiements',
        loadComponent: () => import('./features/paiements/paiement-form/paiement-form.component').then(m => m.PaiementFormComponent)
      },
      {
        path: 'penalites',
        loadComponent: () => import('./features/penalites/penalite-list/penalite-list.component').then(m => m.PenaliteListComponent)
      },
      {
        path: 'statistiques',
        loadComponent: () => import('./features/statistiques/statistiques.component').then(m => m.StatistiquesComponent)
      },
      {
        path: 'chat',
        loadComponent: () => import('./features/chat/chat.component').then(m => m.ChatComponent)
      },
      {
        path: 'profil',
        loadComponent: () => import('./features/profil/profil.component').then(m => m.ProfilComponent)
      },
      {
        path: 'abonnements',
        loadComponent: () => import('./features/saas/abonnement/abonnement.component').then(m => m.AbonnementComponent)
      },
      {
        path: 'super-admin',
        loadComponent: () => import('./features/saas/super-admin/super-admin.component').then(m => m.SuperAdminComponent)
      }
    ]
  },
  {
    path: '**',
    redirectTo: ''
  }
];
