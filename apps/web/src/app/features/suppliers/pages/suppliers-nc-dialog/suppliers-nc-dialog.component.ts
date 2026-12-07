import { Component, Inject, OnInit } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { finalize } from 'rxjs/operators';

import { catalogCodes } from '../../../../core/catalogs/catalog-overrides';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { NcService } from '../../../nc/nc.service';
import { NcCategory, NcSubcategory } from '../../../nc/nc.types';
import { SuppliersService } from '../../suppliers.service';
import {
  NonConformityResponse,
  NonConformitySeverity,
  NonConformityStatus,
  SimilarSupplierNcRow,
  SupplierResponse
} from '../../suppliers.types';

/**
 * Sans `nc`, la fenêtre crée une NC ; avec, elle la modifie.
 *
 * <p>`supplierId` absent : la NC s'ouvre depuis le registre transverse, qui ne
 * sait pas encore de quel fournisseur il s'agit — le choix se fait alors dans
 * la fenêtre, parmi `suppliers`. Depuis la fiche d'un fournisseur, il est connu
 * et n'est pas redemandé.
 */
export interface SuppliersNcDialogData {
  supplierId?: string;
  nc?: NonConformityResponse;
  /** Les fournisseurs proposés au choix, quand il reste à faire. */
  suppliers?: SupplierResponse[];
}

@Component({
  selector: 'qos-suppliers-nc-dialog',
  templateUrl: './suppliers-nc-dialog.component.html',
  styleUrls: ['./suppliers-nc-dialog.component.scss'],
  standalone: false
})
export class SuppliersNcDialogComponent implements OnInit {

  submitting = false;

  /**
   * LES FAMILLES ET LES NATURES SONT CELLES DES ECARTS INTERNES.
   *
   * <p>« Cote hors specification » designe la meme chose qu'elle vienne de
   * l'atelier ou d'une livraison, et ce catalogue est deja parametrable par
   * client (§18.2 #9). Un second vocabulaire propre au fournisseur aurait fait
   * deux mots pour une seule question, et aucun rapprochement possible entre
   * les deux registres.
   */
  readonly categories = catalogCodes<NcCategory>('nc-category',
    ['PRODUCT', 'PROCESS', 'DOCUMENTATION', 'SUPPLIER', 'SAFETY', 'ENVIRONMENT', 'OTHER']);

  /** Le catalogue des natures du client ; vide si le serveur ne repond pas. */
  subcategories: NcSubcategory[] = [];

  /** Les ecarts anterieurs de ce fournisseur, sur le classement courant. */
  similaires: SimilarSupplierNcRow[] = [];

  /** Ceux que le lecteur a reconnus comme le meme probleme. */
  readonly reconnus = new Set<string>();

  cherchantSimilaires = false;

  private dernierClassement: string | null = null;

  /**
   * LE CLASSEMENT EST EXIGE A LA SAISIE, et sur un ecart qui le porte deja.
   *
   * <p>Il ne l'est PAS sur un ecart saisi avant qu'il existe : la migration les
   * a laisses non classes a dessein -- personne ne peut classer a leur place un
   * constat qu'il n'a pas vu. L'imposer aurait bloque toute correction de
   * statut ou de lot sur l'historique, et pousse a cocher au hasard pour
   * enregistrer. La fenetre le propose vide ; la modification est l'occasion
   * de le faire, pas une obligation.
   */
  private readonly classementExige = !this.data.nc || !!this.data.nc.category;

  readonly severities: { value: NonConformitySeverity; label: string }[] = [
    { value: 'MINOR',    label: $localize`:@@suppliers.nc.severity-minor:Mineure` },
    { value: 'MAJOR',    label: $localize`:@@suppliers.nc.severity-major:Majeure` },
    { value: 'CRITICAL', label: $localize`:@@suppliers.nc.severity-critical:Critique` }
  ];

  /** Ouverte, clôturée ou annulée ; « En revue » reste proposé à une NC qui l'est déjà. */
  readonly statuses: { value: NonConformityStatus; label: string }[] = [
    { value: 'OPEN',     label: $localize`:@@suppliers.nc.status-open:Ouverte` },
    ...(this.data.nc?.status === 'IN_REVIEW'
      ? [{ value: 'IN_REVIEW' as NonConformityStatus, label: $localize`:@@suppliers.nc.status-review:En revue` }] : []),
    { value: 'RESOLVED', label: $localize`:@@suppliers.nc.status-closed:Clôturée` },
    { value: 'REJECTED', label: $localize`:@@suppliers.nc.status-canceled:Annulée` }
  ];

  readonly editing = !!this.data.nc;
  readonly createTitle = $localize`:@@suppliers.nc.title:Nouvelle non-conformité fournisseur`;
  readonly editTitle = $localize`:@@suppliers.nc.edit-title:Modifier la non-conformité fournisseur`;

  /** Le fournisseur est à choisir : la fenêtre s'ouvre depuis le registre transverse. */
  readonly choosingSupplier = !this.data.supplierId && !this.data.nc;
  readonly suppliers = this.data.suppliers ?? [];

  readonly form = this.fb.nonNullable.group({
    // Obligatoire quand il est à choisir : une NC sans fournisseur n'existe pas.
    supplierId: [this.data.supplierId ?? this.data.nc?.supplierId ?? '',
                 this.data.supplierId || this.data.nc ? [] : [Validators.required]],
    status:     ['OPEN' as NonConformityStatus, [Validators.required]],
    detectedOn: ['', [Validators.required]],
    severity:   ['MAJOR' as NonConformitySeverity, [Validators.required]],
    partNumber:   ['', [Validators.required, Validators.maxLength(100), Validators.pattern(/\S/)]],
    partQuantity: [null as number | null, [Validators.required, Validators.min(1), Validators.max(1_000_000_000),
                                          Validators.pattern(/^\d+$/)]],
    /**
     * LE CLASSEMENT DE L'ECART. Obligatoire a la saisie : un ecart fournisseur
     * ne portait que sa reference de piece et son lot -- on savait de qui et
     * sur quoi il venait, jamais de quel ordre il etait, et un defaut de cote
     * se lisait comme un defaut d'aspect. C'est ce classement qui permet de
     * dire « c'est le meme probleme qu'en mars ».
     */
    category:   [null as NcCategory | null, this.classementExige ? [Validators.required] : []],
    natureCode: ['', this.classementExige ? [Validators.required] : []],
    lotReference: ['', [Validators.maxLength(100)]],
    description:  ['', [Validators.maxLength(1000)]],
    eightDRequested: [false],
    eightDReceived:  [false]
  });

  constructor(
    private readonly fb: FormBuilder,
    private readonly svc: SuppliersService,
    private readonly ncs: NcService,
    private readonly snack: MatSnackBar,
    private readonly dialogRef: MatDialogRef<SuppliersNcDialogComponent, NonConformityResponse>,
    @Inject(MAT_DIALOG_DATA) public readonly data: SuppliersNcDialogData
  ) {
    const nc = data.nc;
    if (nc) {
      this.form.patchValue({
        status: nc.status, detectedOn: nc.detectedOn, severity: nc.severity,
        partNumber: nc.partNumber ?? '', partQuantity: nc.partQuantity ?? null,
        lotReference: nc.lotReference ?? '', description: nc.description ?? '',
        eightDRequested: !!nc.eightDRequested, eightDReceived: !!nc.eightDReceived,
        // Un ecart anterieur n'a peut-etre jamais ete classe : le formulaire le
        // propose alors vide, et la modification est l'occasion de le faire.
        category: nc.category ?? null, natureCode: nc.natureCode ?? ''
      });
    }
  }

  ngOnInit(): void {
    // Le catalogue ne bloque pas la fenetre : s'il ne repond pas, les listes
    // restent vides et l'indication sous le champ dit quoi faire.
    this.ncs.subcategories().subscribe({
      next: cat => (this.subcategories = cat.entries ?? []),
      error: () => (this.subcategories = [])
    });
  }

  /** Les familles qui ont au moins une nature au catalogue. */
  get categoryChoices(): NcCategory[] {
    const presentes = new Set(this.subcategories.map(s => s.category));
    return this.categories.filter(c => presentes.has(c));
  }

  /** Les natures de la famille choisie, et elles seules. */
  get subcategoryChoices(): NcSubcategory[] {
    const famille = this.form.getRawValue().category;
    return famille ? this.subcategories.filter(s => s.category === famille) : [];
  }

  /**
   * Changer de famille efface la nature retenue.
   *
   * <p>Sans cela, le formulaire garderait une nature absente de la nouvelle
   * liste : l'ecran afficherait une famille et partirait avec la nature d'une
   * autre, sans que personne ne puisse le voir.
   */
  onCategoryChange(): void {
    this.form.patchValue({ natureCode: '' });
    this.oublierLesSimilaires();
  }

  // ---------- Recidive declaree a la saisie ----------

  /**
   * Recherche les ecarts anterieurs de meme classement, chez CE fournisseur.
   *
   * <p>Appelee a chaque choix de fournisseur, de categorie, de nature ou de
   * reference de piece. Un classement incomplet ne cherche rien : la question
   * n'a de reponse qu'une fois les quatre poses.
   *
   * <p>LE FOURNISSEUR FAIT PARTIE DE LA QUESTION : deux fournisseurs peuvent
   * livrer la meme piece avec le meme defaut sans que ce soit le meme probleme
   * -- ce sont deux problemes, chez deux entreprises, et les confondre ferait
   * porter a l'un la recidive de l'autre.
   */
  chercherSimilaires(): void {
    const v = this.form.getRawValue();
    const fournisseur = this.data.supplierId ?? this.data.nc?.supplierId ?? v.supplierId;
    const piece = v.partNumber?.trim();
    const classement = [fournisseur, v.category, v.natureCode, piece].join('#');
    // LA RECIDIVE SE DECLARE A LA SAISIE, PAS EN MODIFICATION : la mise a jour
    // n'emporte pas les coches, et une case qui ne produit rien mentirait.
    if (this.editing || !fournisseur || !v.category || !v.natureCode || !piece) {
      this.oublierLesSimilaires();
      return;
    }
    // Le meme classement ne se redemande pas : rouvrir une liste sur le meme
    // choix relancait l'appel pour rien.
    if (classement === this.dernierClassement) {
      return;
    }
    this.dernierClassement = classement;
    this.cherchantSimilaires = true;
    this.svc
      .similarNcs(fournisseur, v.category, v.natureCode, piece, this.data.nc?.id)
      .pipe(finalize(() => (this.cherchantSimilaires = false)))
      .subscribe({
        next: lignes => {
          // UNE REPONSE TARDIVE NE S'APPLIQUE PAS A UN AUTRE CLASSEMENT : la
          // reponse lente d'une recherche abandonnee ecrasait la liste de la
          // recherche en cours, et proposait les ecarts d'une autre nature.
          if (classement !== this.dernierClassement) {
            return;
          }
          this.similaires = lignes;
          // CE QUI N'EST PLUS PROPOSE NE RESTE PAS RECONNU : un ecart coche
          // puis sorti de la liste serait parti en lien sans plus etre visible.
          const proposes = new Set(lignes.map(l => l.id));
          [...this.reconnus].filter(id => !proposes.has(id))
            .forEach(id => this.reconnus.delete(id));
        },
        error: () => this.oublierLesSimilaires()
      });
  }

  private oublierLesSimilaires(): void {
    this.dernierClassement = null;
    this.similaires = [];
    this.reconnus.clear();
  }

  estReconnu(id: string): boolean {
    return this.reconnus.has(id);
  }

  basculerRecidive(id: string): void {
    if (this.reconnus.has(id)) {
      this.reconnus.delete(id);
    } else {
      this.reconnus.add(id);
    }
  }

  get recidiveDeclaree(): boolean {
    return this.reconnus.size > 0;
  }

  submit(): void {
    if (this.form.invalid || this.submitting) { this.form.markAllAsTouched(); return; }
    this.submitting = true;
    const v = this.form.getRawValue();
    const body = {
      status: v.status,
      detectedOn: v.detectedOn,
      severity: v.severity,
      partNumber: v.partNumber.trim(),
      partQuantity: Number(v.partQuantity),
      eightDRequested: v.eightDRequested,
      eightDReceived: v.eightDReceived,
      lotReference: v.lotReference?.trim() || undefined,
      description:  v.description?.trim()  || undefined,
      // Non nuls ici : le formulaire est valide (required).
      category: v.category as NcCategory,
      natureCode: v.natureCode
    };
    const nc = this.data.nc;
    const supplierId = this.data.supplierId ?? nc?.supplierId ?? v.supplierId;
    // En modification, un champ vidé s'envoie vide : absent, le serveur le garderait.
    const call = nc
      ? this.svc.updateNc(supplierId, nc.id, {
          ...body, lotReference: v.lotReference.trim(), description: v.description.trim()
        })
      : this.svc.addNc(supplierId, {
          ...body,
          // La recidive part AVEC l'ecart : le serveur refuse l'ensemble si un
          // ecart reconnu est introuvable chez ce fournisseur, et creer l'ecart
          // d'abord aurait laisse la recidive se perdre en silence.
          recurrenceOfNcIds: this.recidiveDeclaree ? [...this.reconnus] : undefined
        });
    call
      .pipe(finalize(() => (this.submitting = false)))
      .subscribe({
        next: nc => { this.snack.open($localize`:@@suppliers.nc.saved:NC fournisseur enregistrée.`, $localize`:@@common.ok:OK`, { duration: 2500 }); this.dialogRef.close(nc); },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[suppliers-nc] failed', err?.status, err?.error?.title);
          this.snack.open(safeErrorMessage(err, $localize`:@@suppliers.save-error:Erreur lors de l'enregistrement.`), $localize`:@@common.ok:OK`, { duration: 4000 });
        }
      });
  }

  cancel(): void { this.dialogRef.close(); }
}
