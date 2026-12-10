import {
  Component,
  ChangeDetectionStrategy,
  DestroyRef,
  computed,
  inject,
  input,
  signal,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  BilanImportComplet,
  ClasseurImportParse,
  ExcelImportService,
  TypeImportOnglet,
} from '@core/services/excel-import.service';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { Membre } from '@shared/models/membre.model';

@Component({
  selector: 'app-import-excel-tab',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './import-excel-tab.component.html',
  styleUrl: './import-excel-tab.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ImportExcelTabComponent {
  readonly excelImportService = inject(ExcelImportService);
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupeId = input.required<string>();
  readonly groupeNom = input<string>('');
  readonly sessionId = input<string | undefined>(undefined);
  readonly membresExistants = input<Membre[]>([]);
  readonly peutImporter = input<boolean>(false);

  readonly cibleCsv = signal<'AUTO' | TypeImportOnglet>('AUTO');
  readonly lectureEnCours = signal<boolean>(false);
  readonly importEnCours = signal<boolean>(false);
  readonly classeur = signal<ClasseurImportParse | null>(null);
  readonly apercuOnglet = signal<TypeImportOnglet>('membres');
  readonly bilan = signal<BilanImportComplet | null>(null);
  readonly erreurFichier = signal<string>('');

  readonly membresValidesCount = computed<number>(
    () => this.classeur()?.membres.filter((m) => m.valide).length ?? 0
  );
  readonly paiementsValidesCount = computed<number>(
    () => this.classeur()?.paiements.filter((p) => p.valide).length ?? 0
  );
  readonly pretsValidesCount = computed<number>(
    () => this.classeur()?.prets.filter((p) => p.valide).length ?? 0
  );

  readonly totalValides = computed<number>(
    () => this.membresValidesCount() + this.paiementsValidesCount() + this.pretsValidesCount()
  );

  readonly totalErreurs = computed<number>(() => {
    const c = this.classeur();
    if (!c) {
      return 0;
    }
    return (
      c.membres.filter((m) => !m.valide).length +
      c.paiements.filter((p) => !p.valide).length +
      c.prets.filter((p) => !p.valide).length
    );
  });

  readonly montantPaiementsValidesXaf = computed<number>(() => {
    const c = this.classeur();
    if (!c) {
      return 0;
    }
    return c.paiements
      .filter((p) => p.valide && p.statut === 'PAYE')
      .reduce((acc, p) => acc + p.montantXaf, 0);
  });

  telechargerModeleXlsx(): void {
    this.excelImportService.telechargerModeleXlsx(this.groupeNom());
  }

  telechargerModeleCsv(type: TypeImportOnglet): void {
    this.excelImportService.telechargerModeleCsv(type);
  }

  onCibleCsvChange(event: Event): void {
    const val = (event.target as HTMLSelectElement).value as 'AUTO' | TypeImportOnglet;
    this.cibleCsv.set(val);
  }

  onFichierSelectionne(event: Event): void {
    const inputEl = event.target as HTMLInputElement;
    const file = inputEl.files?.[0];
    if (!file) {
      return;
    }
    this.traiterFichier(file);
    inputEl.value = '';
  }

  traiterFichier(file: File): void {
    const nom = file.name.toLowerCase();
    if (!nom.endsWith('.xlsx') && !nom.endsWith('.csv') && !nom.endsWith('.txt')) {
      this.erreurFichier.set(
        this.i18n.isEn()
          ? 'Unsupported file format. Please upload an .xlsx (Excel) or .csv file.'
          : 'Format non pris en charge. Veuillez sélectionner un fichier Excel (.xlsx) ou .csv.'
      );
      return;
    }
    if (file.size > 10 * 1024 * 1024) {
      this.erreurFichier.set(
        this.i18n.isEn()
          ? 'File is too large (maximum 10 MB).'
          : 'Le fichier dépasse la limite de 10 Mo.'
      );
      return;
    }

    this.lectureEnCours.set(true);
    this.erreurFichier.set('');
    this.bilan.set(null);

    const cible = this.cibleCsv() === 'AUTO' ? undefined : (this.cibleCsv() as TypeImportOnglet);

    this.excelImportService
      .lireFichier(file, cible)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.lectureEnCours.set(false);
        if (res.erreurLecture) {
          this.erreurFichier.set(res.erreurLecture);
          this.classeur.set(null);
          return;
        }
        this.classeur.set(res);
        if (res.membres.length > 0) {
          this.apercuOnglet.set('membres');
        } else if (res.paiements.length > 0) {
          this.apercuOnglet.set('paiements');
        } else if (res.prets.length > 0) {
          this.apercuOnglet.set('prets');
        }
      });
  }

  reinitialiser(): void {
    this.classeur.set(null);
    this.bilan.set(null);
    this.erreurFichier.set('');
  }

  lancerImportation(): void {
    const c = this.classeur();
    const gid = this.groupeId();
    if (!c || !gid || !this.peutImporter() || this.totalValides() === 0 || this.importEnCours()) {
      return;
    }

    this.importEnCours.set(true);
    this.erreurFichier.set('');

    this.excelImportService
      .executerImportComplet(gid, this.sessionId(), c, this.membresExistants())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.importEnCours.set(false);
        this.bilan.set(res);
        if (res.succes) {
          this.tontineService.chargerDonneesGroupe(gid);
        }
      });
  }
}
