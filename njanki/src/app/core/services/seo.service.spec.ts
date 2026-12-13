import { TestBed } from '@angular/core/testing';
import { DOCUMENT } from '@angular/common';
import { Meta, Title } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { SeoService } from './seo.service';

describe('SeoService (F-41 — SEO dynamique, Canonical, OpenGraph & JSON-LD)', () => {
  let service: SeoService;
  let title: Title;
  let meta: Meta;
  let doc: Document;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([])],
    });
    service = TestBed.inject(SeoService);
    title = TestBed.inject(Title);
    meta = TestBed.inject(Meta);
    doc = TestBed.inject(DOCUMENT);
  });

  it('met a jour title, description, robots, canonical, OpenGraph et JSON-LD', () => {
    service.mettreAJour({
      title: 'Njangi Élite Douala — Page Vitrine Officielle',
      description: 'Découvrez les sorties, séances et activités de Njangi Élite Douala.',
      path: '/tontine/njangi-elite-douala?ref=whatsapp',
      robots: 'index, follow',
      jsonLd: {
        '@context': 'https://schema.org',
        '@type': 'Organization',
        name: 'Njangi Élite Douala',
      },
    });

    expect(title.getTitle()).toBe('Njangi Élite Douala — Page Vitrine Officielle');
    expect(meta.getTag('name="description"')?.content).toContain('Njangi Élite Douala');
    expect(meta.getTag('name="robots"')?.content).toBe('index, follow');
    expect(meta.getTag('property="og:url"')?.content).toBe(
      'https://njangi.kopsdev.com/tontine/njangi-elite-douala'
    );

    const canonical = doc.head.querySelector<HTMLLinkElement>('link[rel="canonical"]');
    expect(canonical?.getAttribute('href')).toBe(
      'https://njangi.kopsdev.com/tontine/njangi-elite-douala'
    );

    const jsonLd = doc.head.querySelector('script#njangi-dynamic-jsonld');
    expect(jsonLd?.textContent).toContain('Njangi Élite Douala');
  });

  it('applique noindex sur les espaces prives et nettoie le JSON-LD dynamique', () => {
    service.mettreAJour({
      title: 'Tableau de bord — Njangi',
      description: 'Espace privé membre.',
      path: '/dashboard',
      robots: 'noindex, nofollow',
      jsonLd: null,
    });

    expect(meta.getTag('name="robots"')?.content).toBe('noindex, nofollow');
    expect(doc.head.querySelector('script#njangi-dynamic-jsonld')).toBeNull();
  });
});
