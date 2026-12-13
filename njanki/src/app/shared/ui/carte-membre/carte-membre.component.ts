import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { I18nService } from '@core/services/i18n.service';
import { QrCodeService, QrMatrixSvg } from '@core/services/qr-code.service';

@Component({
  selector: 'app-carte-membre',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './carte-membre.component.html',
  styleUrl: './carte-membre.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CarteMembreComponent {
  private readonly qrCodeService = inject(QrCodeService);
  readonly i18n = inject(I18nService);

  readonly groupeNom = input.required<string>();
  readonly groupeCode = input<string>('');
  readonly membreId = input.required<string>();
  readonly membreNom = input.required<string>();
  readonly roleLibelle = input<string>('MEMBRE');
  readonly telephone = input<string>('');
  readonly ville = input<string>('');
  readonly scoreFiabilite = input<number | undefined>(undefined);
  readonly qrUrl = input.required<string>();

  readonly identifiantCourt = computed<string>(() => {
    const id = (this.membreId() || '').replace(/[^a-zA-Z0-9]/g, '').toUpperCase();
    return `NJG-${id.slice(0, 8) || 'MEMBRE'}`;
  });

  readonly initiales = computed<string>(() => {
    const parts = (this.membreNom() || 'NJ').trim().split(/\s+/);
    const first = parts[0]?.[0] ?? 'N';
    const second = parts[1]?.[0] ?? parts[0]?.[1] ?? 'J';
    return `${first}${second}`.toUpperCase();
  });

  readonly qrMatrix = computed<QrMatrixSvg | null>(() =>
    this.qrCodeService.genererMatriceSvg(this.qrUrl(), 2)
  );

  telechargerCartePng(): void {
    const slug = (this.membreNom() || 'membre')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-|-$/g, '');
    this.qrCodeService.telechargerCarteMembrePng(
      {
        groupeNom: this.groupeNom(),
        membreNom: this.membreNom(),
        roleLibelle: this.roleLibelle(),
        identifiantCourt: this.identifiantCourt(),
        telephone: this.telephone() || undefined,
        ville: this.ville() || undefined,
        scoreFiabilite: this.scoreFiabilite(),
        qrPayload: this.qrUrl(),
      },
      `carte-membre-njangi-${slug}.png`
    );
  }
}
