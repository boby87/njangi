import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

export type BrandLogoSize = 'sm' | 'md' | 'lg' | 'xl';

@Component({
  selector: 'app-brand-logo',
  standalone: true,
  templateUrl: './brand-logo.component.html',
  styleUrl: './brand-logo.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BrandLogoComponent {
  readonly size = input<BrandLogoSize>('md');
  readonly alt = input<string>('Logo Plateforme Njangi');

  readonly sizeClass = computed<string>(() => {
    switch (this.size()) {
      case 'sm':
        return 'w-8 h-8 rounded-lg';
      case 'lg':
        return 'w-14 h-14 rounded-2xl';
      case 'xl':
        return 'w-16 h-16 rounded-2xl';
      default:
        return 'w-10 h-10 rounded-xl';
    }
  });
}
