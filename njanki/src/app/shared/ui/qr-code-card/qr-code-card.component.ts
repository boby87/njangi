import {
  ChangeDetectionStrategy,
  Component,
  PLATFORM_ID,
  computed,
  inject,
  input,
  signal,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { I18nService } from '@core/services/i18n.service';
import { QrCodeService, QrMatrixSvg } from '@core/services/qr-code.service';

@Component({
  selector: 'app-qr-code-card',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './qr-code-card.component.html',
  styleUrl: './qr-code-card.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class QrCodeCardComponent {
  private readonly qrCodeService = inject(QrCodeService);
  private readonly platformId = inject(PLATFORM_ID);
  readonly i18n = inject(I18nService);

  readonly value = input.required<string>();
  readonly titre = input<string>('QR Code Njangi');
  readonly sousTitre = input<string>('');
  readonly fileName = input<string>('njangi-qr.png');
  readonly taillePx = input<number>(200);

  readonly lienCopie = signal<boolean>(false);

  readonly matrix = computed<QrMatrixSvg | null>(() =>
    this.qrCodeService.genererMatriceSvg(this.value(), 3)
  );

  telechargerPng(): void {
    this.qrCodeService.telechargerQrPng(
      this.value(),
      this.titre(),
      this.sousTitre() || this.value(),
      this.fileName()
    );
  }

  copierLien(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    const txt = this.value().trim();
    if (!txt) {
      return;
    }
    if (navigator.clipboard) {
      void navigator.clipboard.writeText(txt);
    }
    this.lienCopie.set(true);
    setTimeout(() => this.lienCopie.set(false), 2500);
  }
}
