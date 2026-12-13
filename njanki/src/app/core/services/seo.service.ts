import { DOCUMENT } from '@angular/common';
import { DestroyRef, Injectable, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';
import { ActivatedRoute, NavigationEnd, Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter } from 'rxjs';

export interface SeoConfig {
  title: string;
  description: string;
  path?: string;
  image?: string;
  robots?: 'index, follow' | 'noindex, nofollow';
  type?: 'website' | 'article';
  jsonLd?: Record<string, unknown> | null;
}

const SITE_ORIGIN = 'https://njangi.kopsdev.com';
const DEFAULT_IMAGE = `${SITE_ORIGIN}/og-cover.jpg`;
const DYNAMIC_JSONLD_ID = 'njangi-dynamic-jsonld';

export const DEFAULT_SEO: SeoConfig = {
  title: 'Njangi — Application de Gestion de Tontine Camerounaise & Diaspora (FCFA)',
  description:
    'Digitalisez votre tontine camerounaise (Njangi) au Cameroun et dans la Diaspora : séances live, QR Code d’émargement, prêts & cassation, caisse secours, procurations, reçus PDF certifiés SHA-256 et import Excel.',
  path: '/',
  image: DEFAULT_IMAGE,
  robots: 'index, follow',
  type: 'website',
};

@Injectable({
  providedIn: 'root',
})
export class SeoService {
  private readonly titleService = inject(Title);
  private readonly metaService = inject(Meta);
  private readonly router = inject(Router);
  private readonly activatedRoute = inject(ActivatedRoute);
  private readonly document = inject(DOCUMENT);
  private readonly destroyRef = inject(DestroyRef);

  private initialized = false;

  /**
   * Initialise l'écoute automatique des navigations pour synchroniser
   * <title>, <meta description>, robots, canonical et OpenGraph sur chaque route (SSR + Browser).
   */
  initRouteTracking(): void {
    if (this.initialized) {
      return;
    }
    this.initialized = true;

    this.appliquerDepuisRouteActive();

    this.router.events
      .pipe(
        filter((ev): ev is NavigationEnd => ev instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(() => {
        this.appliquerDepuisRouteActive();
      });
  }

  /**
   * Met à jour l'ensemble des métadonnées SEO (Title, Meta, Canonical, OpenGraph, Twitter & JSON-LD).
   */
  mettreAJour(config: Partial<SeoConfig>): void {
    const merged: SeoConfig = {
      ...DEFAULT_SEO,
      ...config,
    };

    const fullPath = this.normaliserChemin(merged.path ?? this.router.url);
    const canonicalUrl = `${SITE_ORIGIN}${fullPath}`;
    const imageUrl = this.normaliserImage(merged.image);
    const robots = merged.robots ?? 'index, follow';

    this.titleService.setTitle(merged.title);

    this.metaService.updateTag({ name: 'description', content: merged.description });
    this.metaService.updateTag({ name: 'robots', content: robots });

    // OpenGraph (WhatsApp, Facebook, LinkedIn)
    this.metaService.updateTag({ property: 'og:type', content: merged.type ?? 'website' });
    this.metaService.updateTag({ property: 'og:url', content: canonicalUrl });
    this.metaService.updateTag({ property: 'og:title', content: merged.title });
    this.metaService.updateTag({ property: 'og:description', content: merged.description });
    this.metaService.updateTag({ property: 'og:image', content: imageUrl });

    // Twitter / X
    this.metaService.updateTag({ name: 'twitter:card', content: 'summary_large_image' });
    this.metaService.updateTag({ name: 'twitter:title', content: merged.title });
    this.metaService.updateTag({ name: 'twitter:description', content: merged.description });
    this.metaService.updateTag({ name: 'twitter:image', content: imageUrl });

    this.mettreAJourCanonical(canonicalUrl);
    this.mettreAJourJsonLd(merged.jsonLd ?? null);
  }

  private appliquerDepuisRouteActive(): void {
    let route = this.activatedRoute;
    while (route.firstChild) {
      route = route.firstChild;
    }
    const routeSeo = route.snapshot.data?.['seo'] as Partial<SeoConfig> | undefined;
    if (routeSeo) {
      this.mettreAJour({
        ...routeSeo,
        path: this.router.url,
      });
    } else {
      this.mettreAJour({
        ...DEFAULT_SEO,
        path: this.router.url,
      });
    }
  }

  private mettreAJourCanonical(url: string): void {
    const head = this.document.head;
    if (!head) {
      return;
    }
    let link = head.querySelector<HTMLLinkElement>('link[rel="canonical"]');
    if (!link) {
      link = this.document.createElement('link');
      link.setAttribute('rel', 'canonical');
      head.appendChild(link);
    }
    link.setAttribute('href', url);
  }

  private mettreAJourJsonLd(data: Record<string, unknown> | null): void {
    const head = this.document.head;
    if (!head) {
      return;
    }
    const existant = head.querySelector(`script#${DYNAMIC_JSONLD_ID}`);
    if (!data) {
      existant?.remove();
      return;
    }
    const script = existant ?? this.document.createElement('script');
    script.id = DYNAMIC_JSONLD_ID;
    script.setAttribute('type', 'application/ld+json');
    script.textContent = JSON.stringify(data);
    if (!existant) {
      head.appendChild(script);
    }
  }

  private normaliserChemin(rawPath: string): string {
    const sansQuery = (rawPath || '/').split('?')[0].split('#')[0].trim();
    if (!sansQuery || sansQuery === '/') {
      return '/';
    }
    return sansQuery.startsWith('/') ? sansQuery : `/${sansQuery}`;
  }

  private normaliserImage(rawImage?: string): string {
    if (!rawImage || !rawImage.trim()) {
      return DEFAULT_IMAGE;
    }
    const trimmed = rawImage.trim();
    if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
      return trimmed;
    }
    return `${SITE_ORIGIN}${trimmed.startsWith('/') ? trimmed : '/' + trimmed}`;
  }
}
