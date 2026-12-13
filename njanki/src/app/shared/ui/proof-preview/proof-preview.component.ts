import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  PLATFORM_ID,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

@Component({
  selector: 'app-proof-preview',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './proof-preview.component.html',
  styleUrl: './proof-preview.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProofPreviewComponent {
  private readonly http = inject(HttpClient);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);

  readonly imageUrl = input<string | undefined>(undefined);
  readonly title = input<string>('Preuve de Paiement Cash (Reçu Signé)');
  readonly closeModal = output<void>();

  readonly isFullscreen = signal<boolean>(false);
  readonly resolvedSrc = signal<string | null>(null);
  readonly isPdf = signal<boolean>(false);
  readonly loading = signal<boolean>(false);
  readonly loadError = signal<string>('');

  private activeObjectUrl: string | null = null;

  constructor() {
    this.destroyRef.onDestroy(() => this.revokeObjectUrl());

    effect(() => {
      const rawUrl = this.imageUrl();
      untracked(() => this.chargerPreuve(rawUrl));
    });
  }

  private chargerPreuve(rawUrl: string | undefined): void {
    this.revokeObjectUrl();
    this.loadError.set('');
    this.isPdf.set(false);

    if (!rawUrl || !rawUrl.trim()) {
      this.resolvedSrc.set(null);
      this.loading.set(false);
      return;
    }

    const url = rawUrl.trim();
    const estEndpointProtege = url.includes('/api/v1/paiements/preuves/');

    if (!estEndpointProtege || !isPlatformBrowser(this.platformId)) {
      this.resolvedSrc.set(url);
      this.isPdf.set(url.toLowerCase().endsWith('.pdf'));
      this.loading.set(false);
      return;
    }

    // Chargement via HttpClient afin d'injecter automatiquement le JWT Bearer (F-23e)
    this.loading.set(true);
    this.resolvedSrc.set(null);

    this.http
      .get(url, { responseType: 'blob' })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (blob) => {
          this.loading.set(false);
          const estPdf = blob.type === 'application/pdf' || url.toLowerCase().endsWith('.pdf');
          this.isPdf.set(estPdf);
          const objUrl = URL.createObjectURL(blob);
          this.activeObjectUrl = objUrl;
          this.resolvedSrc.set(objUrl);
        },
        error: () => {
          this.loading.set(false);
          this.loadError.set('Impossible de charger la preuve sécurisée (vérifiez votre session).');
        },
      });
  }

  private revokeObjectUrl(): void {
    if (this.activeObjectUrl) {
      URL.revokeObjectURL(this.activeObjectUrl);
      this.activeObjectUrl = null;
    }
  }

  toggleFullscreen(): void {
    this.isFullscreen.update((val: boolean) => !val);
  }

  onClose(): void {
    this.closeModal.emit();
  }
}
