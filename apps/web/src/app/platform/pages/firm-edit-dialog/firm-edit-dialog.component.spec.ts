import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Observable, of, throwError } from 'rxjs';

import { PartnerService } from '../../../core/partner/partner.service';
import { PartnerFirmBranding } from '../../../core/partner/partner.types';

import { PartnerFirm } from '../../../core/partner/partner.types';
import { SharedModule } from '../../../shared/shared.module';
import { UiModule } from '../../../shared/ui/ui.module';
import { FirmEditDialogComponent } from './firm-edit-dialog.component';

/**
 * « La fiche d'un cabinet se corrige. »
 *
 * Un cabinet déménage, change de référent, régularise son immatriculation. Ce
 * qui ne change pas, c'est son repère : il nomme le cabinet dans des accords
 * que des clients ont signés.
 */
describe('FirmEditDialogComponent', () => {

  let fixture: ComponentFixture<FirmEditDialogComponent>;
  let component: FirmEditDialogComponent;
  let dialogRef: jasmine.SpyObj<MatDialogRef<FirmEditDialogComponent>>;
  let partner: jasmine.SpyObj<PartnerService>;

  const SANS_MARQUE: PartnerFirmBranding = { firmId: 'f1', brandColor: null, logoAvailable: false, logoSha256: null };

  const CABINET = {
    id: 'f1', slug: 'qualiconseil', name: 'QualiConseil', registrationNumber: '123 456 789',
    contactEmail: 'contact@qualiconseil.fr', contactPhone: '+33 1 02 03 04 05',
    active: true, consultantCount: 2, grantedCount: 1, createdAt: '2026-10-01T00:00:00Z'
  } as PartnerFirm;

  async function monter(firm: PartnerFirm = CABINET,
                        marque: Observable<PartnerFirmBranding> = of(SANS_MARQUE)): Promise<void> {
    dialogRef = jasmine.createSpyObj<MatDialogRef<FirmEditDialogComponent>>('MatDialogRef', ['close']);
    partner = jasmine.createSpyObj<PartnerService>('PartnerService', ['firmBranding']);
    partner.firmBranding.and.returnValue(marque);
    await TestBed.resetTestingModule().configureTestingModule({
      declarations: [FirmEditDialogComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: firm },
        { provide: PartnerService, useValue: partner }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(FirmEditDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(async () => monter());

  it('part de la fiche réelle du cabinet', () => {
    expect(component.form.getRawValue()).toEqual({
      name: 'QualiConseil', legalName: '', legalForm: '',
      registrationNumber: '123 456 789', vatNumber: '',
      addressLine1: '', addressLine2: '', postalCode: '', city: '', countryCode: '',
      contactEmail: 'contact@qualiconseil.fr', contactPhone: '+33 1 02 03 04 05',
      brandColor: ''
    });
  });

  it('affiche les champs vides plutôt que « null » quand la fiche est incomplète', async () => {
    await monter({ ...CABINET, registrationNumber: null, contactEmail: null, contactPhone: null });

    expect(component.form.getRawValue().registrationNumber).toBe('');
    expect(component.form.getRawValue().contactEmail).toBe('');
  });

  it('renvoie le repère inchangé avec la fiche corrigée', () => {
    component.form.patchValue({ name: '  QualiConseil & Associés  ' });

    component.submit();

    expect(dialogRef.close).toHaveBeenCalledWith(jasmine.objectContaining({
      slug: 'qualiconseil', name: 'QualiConseil & Associés'
    }));
  });

  it('rend « aucune valeur » pour un champ vidé, et non une chaîne vide', () => {
    component.form.patchValue({ contactPhone: '   ' });

    component.submit();

    expect(dialogRef.close).toHaveBeenCalledWith(jasmine.objectContaining({ contactPhone: null }));
  });

  it('refuse une adresse de contact qui n’en est pas une', () => {
    component.form.patchValue({ contactEmail: 'pas-une-adresse' });

    component.submit();

    expect(dialogRef.close).not.toHaveBeenCalled();
  });

  it('ferme sans rien rendre quand on renonce', () => {
    component.cancel();

    expect(dialogRef.close).toHaveBeenCalledWith();
  });

  /**
   * L'identite complete repart vers le serveur. Elle designe le cabinet sur un
   * accord d'engagement : un champ saisi puis perdu a l'envoi ferait croire a
   * une fiche remplie alors que l'accord continuerait de ne nommer qu'un nom
   * d'usage.
   */
  it('renvoie toute l’identité saisie', () => {
    component.form.patchValue({
      legalName: 'QualiConseil & Associés SARL', legalForm: 'SARL',
      vatNumber: 'FR32812345678', addressLine1: '12 rue de la Qualité',
      postalCode: '75011', city: 'Paris', countryCode: 'fr'
    });

    component.submit();

    const envoye = dialogRef.close.calls.mostRecent().args[0];
    expect(envoye.legalName).toBe('QualiConseil & Associés SARL');
    expect(envoye.legalForm).toBe('SARL');
    expect(envoye.vatNumber).toBe('FR32812345678');
    expect(envoye.addressLine1).toBe('12 rue de la Qualité');
    expect(envoye.postalCode).toBe('75011');
    expect(envoye.city).toBe('Paris');
    // « fr » est un code pays juste, ecrit en minuscules : on le normalise
    // plutot que de le refuser.
    expect(envoye.countryCode).toBe('FR');
  });

  /** Un champ vide part en `null` : « renseigné à vide » n'est pas une mention. */
  it('envoie null, et non une chaîne vide, pour ce qui n’est pas renseigné', () => {
    component.form.patchValue({ legalName: '  ', vatNumber: '', countryCode: '' });

    component.submit();

    const envoye = dialogRef.close.calls.mostRecent().args[0];
    expect(envoye.legalName).toBeNull();
    expect(envoye.vatNumber).toBeNull();
    expect(envoye.countryCode).toBeNull();
  });

  /**
   * UN CODE PAYS QUI N'EN EST PAS UN BLOQUE L'ENVOI. La contrainte existe en
   * base (V13) : laisser partir « France » ferait echouer l'enregistrement
   * avec une erreur de base que personne ne sait lire, apres que la fenetre
   * s'est fermee en donnant l'impression que c'etait pris.
   */
  it('refuse un pays qui n’est pas deux lettres, sans fermer la fenêtre', () => {
    component.form.patchValue({ countryCode: 'France' });

    component.submit();

    expect(component.form.controls.countryCode.valid).toBeFalse();
    expect(dialogRef.close).not.toHaveBeenCalled();
  });

  // ---------- la marque du cabinet sur les rapports (ADR 0160) ----------

  const fichier = (type: string, taille = 10, nom = 'logo.png'): File =>
    new File([new Uint8Array(taille)], nom, { type });

  const choisir = (file: File | null): void => {
    const input = { files: file ? [file] : [] } as unknown as HTMLInputElement;
    component.pickLogo({ target: input } as unknown as Event);
  };

  const rendu = () => dialogRef.close.calls.mostRecent().args[0]!;

  it('ne fait rien partir vers la marque quand elle n’a pas bougé', () => {
    component.submit();

    expect(partner.firmBranding).toHaveBeenCalledWith('f1');
    expect(rendu().branding).toBeUndefined();
  });

  it('préremplit la couleur et le logo déjà posés', async () => {
    await monter(CABINET, of({ firmId: 'f1', brandColor: '#1A3D7C', logoAvailable: true, logoSha256: 'ab' }));

    expect(component.form.controls.brandColor.value).toBe('#1A3D7C');
    expect(component.logoDejaLa).toBeTrue();
    // Couleur inchangée, en minuscules comme la rend le sélecteur natif : rien ne part.
    component.form.controls.brandColor.setValue('#1a3d7c');
    component.submit();
    expect(rendu().branding).toBeUndefined();
  });

  it('reste corrigeable quand la marque n’a pas pu être lue', async () => {
    await monter(CABINET, throwError(() => new Error('coupure')));

    expect(component.form.controls.brandColor.value).toBe('');
    expect(component.logoDejaLa).toBeFalse();
  });

  it('rend la nouvelle couleur en majuscules, et null quand on la retire', async () => {
    component.form.controls.brandColor.setValue('#7a1c1c');
    component.submit();
    expect(rendu().branding).toEqual({ brandColor: '#7A1C1C' });

    await monter(CABINET, of({ firmId: 'f1', brandColor: '#1A3D7C', logoAvailable: false, logoSha256: null }));
    component.retirerCouleur();
    component.submit();
    expect(rendu().branding).toEqual({ brandColor: null });
  });

  it('refuse une couleur mal formée sans fermer la fenêtre', () => {
    component.form.controls.brandColor.setValue('rouge');
    component.submit();
    expect(dialogRef.close).not.toHaveBeenCalled();
  });

  it('rend le logo choisi, PNG ou JPEG', () => {
    choisir(fichier('image/jpeg', 10, 'logo.jpg'));
    expect(component.logoName).toBe('logo.jpg');
    component.submit();
    expect(rendu().branding!.logo!.name).toBe('logo.jpg');
  });

  it('refuse le WebP, le SVG et ce qui dépasse 512 Ko', () => {
    choisir(fichier('image/webp'));
    expect(component.logoError).toContain('PNG ou JPEG');
    expect(component.logoFile).toBeNull();

    choisir(fichier('image/svg+xml'));
    expect(component.logoFile).toBeNull();

    choisir(fichier('image/png', 512 * 1024 + 1));
    expect(component.logoError).toContain('512');
    expect(component.logoFile).toBeNull();

    choisir(null);
    expect(component.logoError).toBeNull();
  });

  it('retire un logo en place, et le retrait s’annule', async () => {
    await monter(CABINET, of({ firmId: 'f1', brandColor: null, logoAvailable: true, logoSha256: 'ab' }));
    fixture.detectChanges();
    const noeud = (t: string): HTMLElement | null =>
      fixture.nativeElement.querySelector(`[data-test="${t}"]`);
    expect(noeud('cabinet-edit-logo-retirer')).not.toBeNull();

    component.retirerLogo();
    fixture.detectChanges();
    expect(noeud('cabinet-edit-logo-retire')).not.toBeNull();
    component.annulerRetrait();
    expect(component.logoRetire).toBeFalse();

    component.retirerLogo();
    component.submit();
    expect(rendu().branding).toEqual({ logo: null });
  });

  it('un nouveau choix efface le retrait, et le choix s’efface', () => {
    component.retirerLogo();
    choisir(fichier('image/png'));
    expect(component.logoRetire).toBeFalse();
    component.clearLogo();
    expect(component.logoFile).toBeNull();
    expect(component.logoName).toBeNull();
  });
});
