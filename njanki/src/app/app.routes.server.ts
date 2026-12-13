import { RenderMode, ServerRoute } from '@angular/ssr';

export const serverRoutes: ServerRoute[] = [
  {
    path: 'groupes/:id',
    renderMode: RenderMode.Client
  },
  {
    path: 'rejoindre/:code',
    renderMode: RenderMode.Client
  },
  {
    path: 'tontine/:slug',
    renderMode: RenderMode.Client
  },
  {
    path: 'reunions/emarger/:reunionId',
    renderMode: RenderMode.Client
  },
  {
    path: '**',
    renderMode: RenderMode.Prerender
  }
];
