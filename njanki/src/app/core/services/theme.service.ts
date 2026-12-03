import { Injectable, PLATFORM_ID, computed, effect, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';

export type NjangiTheme = 'dark' | 'light';

const THEME_STORAGE_KEY = 'njangi_theme';

/**
 * Gestion du thème Clair (haute lisibilité plein soleil WCAG 2.1 AA) / Sombre (F-25).
 * 100 % Signals, compatible SSR.
 */
@Injectable({
  providedIn: 'root',
})
export class ThemeService {
  private readonly platformId = inject(PLATFORM_ID);

  readonly theme = signal<NjangiTheme>(this.restaurerTheme());
  readonly isLight = computed<boolean>(() => this.theme() === 'light');

  constructor() {
    effect(() => {
      const mode = this.theme();
      if (isPlatformBrowser(this.platformId)) {
        const root = document.documentElement;
        root.classList.toggle('theme-light', mode === 'light');
        root.setAttribute('data-theme', mode);
        try {
          localStorage.setItem(THEME_STORAGE_KEY, mode);
        } catch {
          // Ignorer si le stockage local est bloqué
        }
      }
    });
  }

  toggleTheme(): void {
    this.theme.update((current) => (current === 'dark' ? 'light' : 'dark'));
  }

  setTheme(mode: NjangiTheme): void {
    this.theme.set(mode);
  }

  private restaurerTheme(): NjangiTheme {
    if (!isPlatformBrowser(this.platformId)) {
      return 'dark';
    }
    try {
      const saved = localStorage.getItem(THEME_STORAGE_KEY);
      if (saved === 'light' || saved === 'dark') {
        return saved;
      }
    } catch {
      // Fallback par défaut
    }
    return 'dark';
  }
}
