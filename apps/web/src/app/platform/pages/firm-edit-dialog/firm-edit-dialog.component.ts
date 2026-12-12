import { Component, Inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { PartnerService } from '../../../core/partner/partner.service';
import { PartnerFirm, PartnerFirmRequest } from '../../../core/partner/partner.types';

/** Les types qu'un rapport PDF sait imprimer : PNG et JPEG, sans WebP (ADR 0160). */
const LOGO_TYPES = ['image/png', 'image/jpeg'];
const LOGO_MAX_BYTES = 512 * 1024;

/**
 * Ce qui change dans la marque du cabinet. Une clé absente : rien à faire.
 * `brandColor: null` retire la couleur ; `logo: null` retire le logo.
 */
export interface FirmBrandingChange {
  brandColor?: string | null;
  logo?: File | null;
}

/**
 * Ce que la fenêtre rend : la fiche corrigée, prête pour le serveur, et —
 * seulement si elle a bougé — la marque du cabinet sur les rapports.
 */
export type FirmEditResult = PartnerFirmRequest & { branding?: FirmBrandingChange };

/**
 * Corriger la fiche d'un cabinet partenaire.
 *
 * <p>Un cabinet se déclarait une fois pour toutes : un numéro
 * d'immatriculation saisi de travers, une adresse de contact qui change de
 * main, un nom commercial qui évolue — rien ne se reprenait depuis la console,
 * alors que le serveur acceptait déjà la correction.
 *
 * <p>Le repère (`slug`) est renvoyé tel quel : il nomme le cabinet dans les
 * accords que des clients ont signés, et le changer ferait mentir ces accords.
 * Il est affiché, jamais modifiable.
 *
 * <p>La fiche portait quatre champs quand le cabinet n'était qu'un
 * porte-consultants. Elle en porte douze depuis qu'il figure sur un accord
 * d'engagement : « Cabinet Durand » sans forme juridique, sans adresse et sans
 * numéro de TVA ne désigne personne de vérifiable, alors que nommer qui entre
 * chez le client de façon opposable est tout l'objet de cet accord.
 */
@Component({
  selector: 'qos-firm-edit-dialog',
  templateUrl: './firm-edit-dialog.component.html',
  styleUrls: ['./firm-edit-dialog.component.scss'],
  standalone: false
})
export class FirmEditDialogComponent {

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(255)]],
    legalName: ['', [Validators.maxLength(255)]],
    legalForm: ['', [Validators.maxLength(64)]],
    registrationNumber: ['', [Validators.maxLength(64)]],
    vatNumber: ['', [Validators.maxLength(32)]],
    addressLine1: ['', [Validators.maxLength(255)]],
    addressLine2: ['', [Validators.maxLength(255)]],
    postalCode: ['', [Validators.maxLength(16)]],
    city: ['', [Validators.maxLength(128)]],
    // DEUX LETTRES, dans la casse qu'on veut : le serveur met en majuscules
    // avant d'enregistrer. Refuser « fr » ici apprendrait une regle de forme
    // qui ne sert qu'a la machine ; le vide reste permis, le champ est
    // facultatif.
    countryCode: ['', [Validators.pattern(/^([A-Za-z]{2})?$/)]],
    contactEmail: ['', [Validators.email, Validators.maxLength(254)]],
    contactPhone: ['', [Validators.maxLength(32)]],
    // Vide : pas de couleur. Le serveur refuse une couleur illisible sur le
    // blanc d'un rapport ; ce contrôle-ci ne vérifie que la forme.
    brandColor: ['', [Validators.pattern(/^(#[0-9A-Fa-f]{6})?$/)]]
  });

  /**
   * La marque telle que le serveur la tient, lue à l'ouverture. Tant qu'elle
   * n'est pas lue, la fenêtre ne propose pas de retirer un logo qu'elle ne
   * sait pas présent.
   */
  logoDejaLa = false;
  private couleurDepart = '';
  logoFile: File | null = null;
  logoName: string | null = null;
  logoError: string | null = null;
  logoRetire = false;

  constructor(
    private readonly fb: FormBuilder,
    private readonly dialogRef: MatDialogRef<FirmEditDialogComponent, FirmEditResult>,
    @Inject(MAT_DIALOG_DATA) public readonly firm: PartnerFirm,
    private readonly partner: PartnerService
  ) {
    this.form.setValue({
      name: firm.name,
      legalName: firm.legalName ?? '',
      legalForm: firm.legalForm ?? '',
      registrationNumber: firm.registrationNumber ?? '',
      vatNumber: firm.vatNumber ?? '',
      addressLine1: firm.addressLine1 ?? '',
      addressLine2: firm.addressLine2 ?? '',
      postalCode: firm.postalCode ?? '',
      city: firm.city ?? '',
      countryCode: firm.countryCode ?? '',
      contactEmail: firm.contactEmail ?? '',
      contactPhone: firm.contactPhone ?? '',
      brandColor: ''
    });
    // Une marque illisible n'empêche pas de corriger la fiche : la fenêtre
    // reste utilisable, la marque simplement non préremplie.
    this.partner.firmBranding(firm.id).subscribe({
      next: marque => {
        this.couleurDepart = marque.brandColor ?? '';
        this.form.controls.brandColor.setValue(this.couleurDepart);
        this.logoDejaLa = marque.logoAvailable;
      },
      error: () => { /* la marque reste vide, la fiche reste corrigeable */ }
    });
  }

  /**
   * Le fichier choisi, contrôlé ici par confort ; le serveur, lui, vérifie le
   * type par les octets du fichier.
   */
  pickLogo(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files && input.files.length ? input.files[0] : null;
    this.logoFile = null;
    this.logoName = null;
    this.logoError = null;
    if (!file) {
      return;
    }
    if (!LOGO_TYPES.includes(file.type)) {
      this.logoError = $localize`:@@platform.firms.logo-type:Formats acceptés : PNG ou JPEG — le logo s’imprime dans des rapports PDF.`;
      return;
    }
    if (file.size > LOGO_MAX_BYTES) {
      this.logoError = $localize`:@@admin.clients.logo-size:Le logo ne doit pas dépasser 512 Ko.`;
      return;
    }
    this.logoFile = file;
    this.logoName = file.name;
    this.logoRetire = false;
  }

  clearLogo(): void {
    this.logoFile = null;
    this.logoName = null;
    this.logoError = null;
  }

  retirerLogo(): void {
    this.clearLogo();
    this.logoRetire = true;
  }

  annulerRetrait(): void { this.logoRetire = false; }

  /** Retire la couleur : le cabinet sera nommé sur les rapports, sans aplat. */
  retirerCouleur(): void {
    this.form.controls.brandColor.setValue('');
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const branding: FirmBrandingChange = {};
    const couleur = v.brandColor.trim().toUpperCase();
    if (couleur !== this.couleurDepart.toUpperCase()) {
      branding.brandColor = couleur || null;
    }
    if (this.logoFile) {
      branding.logo = this.logoFile;
    } else if (this.logoRetire) {
      branding.logo = null;
    }
    this.dialogRef.close({
      slug: this.firm.slug,
      name: v.name.trim(),
      // Un champ vidé vaut « pas de valeur » : le serveur range le vide en
      // absence, et renvoyer une chaîne vide ferait afficher un contact qui
      // n'en est pas un.
      legalName: v.legalName.trim() || null,
      legalForm: v.legalForm.trim() || null,
      registrationNumber: v.registrationNumber.trim() || null,
      vatNumber: v.vatNumber.trim() || null,
      addressLine1: v.addressLine1.trim() || null,
      addressLine2: v.addressLine2.trim() || null,
      postalCode: v.postalCode.trim() || null,
      city: v.city.trim() || null,
      countryCode: v.countryCode.trim().toUpperCase() || null,
      contactEmail: v.contactEmail.trim() || null,
      contactPhone: v.contactPhone.trim() || null,
      // La clé n'apparaît que si la marque a bougé : sans changement, rien ne
      // part vers ses routes.
      ...(Object.keys(branding).length ? { branding } : {})
    });
  }

  cancel(): void { this.dialogRef.close(); }
}
