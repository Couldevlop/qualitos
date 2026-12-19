import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar, MatSnackBarRef, TextOnlySnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';

import { AuthService } from '../../../../core/auth/auth.service';
import { provideDirectoryStub } from '../../../../core/directory/testing/directory.stub';
import { AiProviderKeysModule } from '../../ai-keys/ai-provider-keys.module';
import { AiProviderKeysService } from '../../ai-keys/ai-provider-keys.service';
import { AiProviderKeyListing } from '../../ai-keys/ai-provider-keys.types';
import { AiProviderKeysComponent } from './ai-provider-keys.component';

/**
 * Les clés des fournisseurs (ADR 0169) : jamais réaffichées, saisies dans un
 * champ masqué, refusées avant l'envoi si elles n'en ont pas la forme, et le
 * second facteur demandé quand le serveur l'exige.
 */
describe('AiProviderKeysComponent', () => {
  let fixture: ComponentFixture<AiProviderKeysComponent>;
  let component: AiProviderKeysComponent;
  let service: jasmine.SpyObj<AiProviderKeysService>;
  let snack: jasmine.SpyObj<MatSnackBar>;
  let auth: jasmine.SpyObj<AuthService>;
  let action$: Subject<void>;
  const hote = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const un = (sel: string) => hote().querySelector<HTMLElement>(`[data-test="${sel}"]`);

  const SECRET = 's'.repeat(20) + 'WXYZ';
  const vide = (scope: 'PLATFORM' | 'TENANT' = 'TENANT', vaultAvailable = true): AiProviderKeyListing => ({
    scope, vaultAvailable,
    keys: [
      { provider: 'anthropic', configured: false, lastFour: null, updatedAt: null, updatedBy: null },
      { provider: 'mistral', configured: false, lastFour: null, updatedAt: null, updatedBy: null }
    ]
  });
  const avecMistral = (): AiProviderKeyListing => ({
    scope: 'TENANT', vaultAvailable: true,
    keys: [
      { provider: 'anthropic', configured: false, lastFour: null, updatedAt: null, updatedBy: null },
      { provider: 'mistral', configured: true, lastFour: 'WXYZ', updatedAt: '2026-12-19T10:00:00Z',
        updatedBy: '22222222-2222-2222-2222-222222222222' }
    ]
  });

  async function setup(scope: 'platform' | 'tenant' = 'tenant',
                       lecture: AiProviderKeyListing | 'erreur' = vide()): Promise<void> {
    service = jasmine.createSpyObj<AiProviderKeysService>('AiProviderKeysService', ['list', 'set', 'remove']);
    service.list.and.returnValue(lecture === 'erreur' ? throwError(() => ({ status: 500 })) : of(lecture));
    action$ = new Subject<void>();
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);
    snack.open.and.returnValue({ onAction: () => action$.asObservable() } as MatSnackBarRef<TextOnlySnackBar>);
    auth = jasmine.createSpyObj<AuthService>('AuthService', ['stepUp']);
    await TestBed.configureTestingModule({
      imports: [AiProviderKeysModule, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        provideDirectoryStub(),
        { provide: AiProviderKeysService, useValue: service },
        { provide: MatSnackBar, useValue: snack },
        { provide: AuthService, useValue: auth }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(AiProviderKeysComponent);
    component = fixture.componentInstance;
    component.scope = scope;
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function saisir(provider: 'mistral' | 'anthropic', valeur: string): void {
    const input = un('saisie-' + provider) as HTMLInputElement;
    input.value = valeur;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  it('lit les clés de la portée demandée et dit ce qui s’applique sans clé propre', async () => {
    await setup('tenant');
    expect(service.list).toHaveBeenCalledWith('tenant');
    expect(un('cle-mistral')!.textContent).toContain('celle de la plateforme');
  });

  it('chez l’éditeur, l’absence de clé renvoie à l’environnement du service', async () => {
    await setup('platform', vide('PLATFORM'));
    expect(service.list).toHaveBeenCalledWith('platform');
    expect(un('cle-anthropic')!.textContent).toContain('environnement');
  });

  it('le champ est masqué et n’est pas proposé à l’autocomplétion', async () => {
    await setup();
    const input = un('saisie-mistral') as HTMLInputElement;
    expect(input.type).toBe('password');
    expect(input.getAttribute('autocomplete')).toBe('new-password');
    expect(input.getAttribute('aria-describedby')).toBe('cle-nom-mistral');
  });

  it('une clé configurée ne montre que ses quatre derniers caractères', async () => {
    await setup('tenant', avecMistral());
    expect(un('configuree')!.textContent).toContain('WXYZ');
    expect(un('retirer-mistral')).not.toBeNull();
    expect(un('retirer-anthropic')).toBeNull();
  });

  it('refuse avant l’envoi une saisie qui n’a pas la forme d’une clé', async () => {
    await setup();
    saisir('mistral', 'trop courte');
    expect(component.valide('mistral')).toBeFalse();
    expect((un('enregistrer-mistral') as HTMLButtonElement).disabled).toBeTrue();
    component.enregistrer(component.listing!.keys[1]);
    expect(service.set).not.toHaveBeenCalled();
  });

  it('enregistre la clé, vide le champ et prévient la politique voisine', async () => {
    await setup();
    service.set.and.returnValue(of(avecMistral()));
    let signale = 0;
    component.changed.subscribe(() => signale++);
    saisir('mistral', '  ' + SECRET + '  ');

    (un('enregistrer-mistral') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(service.set).toHaveBeenCalledWith('tenant', 'mistral', SECRET);
    expect(component.drafts.mistral).toBe('');
    expect(signale).toBe(1);
    expect(un('configuree')!.textContent).toContain('WXYZ');
    expect(hote().textContent).not.toContain(SECRET);
  });

  it('retire une clé', async () => {
    await setup('tenant', avecMistral());
    service.remove.and.returnValue(of(vide()));
    let signale = 0;
    component.changed.subscribe(() => signale++);

    (un('retirer-mistral') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(service.remove).toHaveBeenCalledWith('tenant', 'mistral');
    expect(signale).toBe(1);
    expect(un('configuree')).toBeNull();
  });

  it('sans second facteur, propose de se réauthentifier et revient à l’écran de la portée', async () => {
    await setup('platform', vide('PLATFORM'));
    auth.stepUp.and.returnValue(true);
    service.set.and.returnValue(throwError(() => ({
      status: 403, error: { type: 'https://qualitos.io/errors/step-up-required' } })));
    component.drafts.mistral = SECRET;

    component.enregistrer(component.listing!.keys[1]);
    action$.next();

    expect(auth.stepUp).toHaveBeenCalledWith('/platform/ia');
    expect(component.busy).toBeNull();
  });

  it('un retrait refusé faute de second facteur ramène à la console du client', async () => {
    await setup('tenant', avecMistral());
    auth.stepUp.and.returnValue(false);
    service.remove.and.returnValue(throwError(() => ({
      status: 403, error: { type: 'https://qualitos.io/errors/step-up-required' } })));

    component.retirer(component.listing!.keys[1]);
    action$.next();

    expect(auth.stepUp).toHaveBeenCalledWith('/admin/ia');
    expect(snack.open).toHaveBeenCalledTimes(2);
  });

  it('un autre refus se dit sans demander de second facteur', async () => {
    await setup();
    service.set.and.returnValue(throwError(() => ({ status: 403, error: { type: 'forbidden' } })));
    service.remove.and.returnValue(throwError(() => ({ status: 500 })));
    component.drafts.mistral = SECRET;

    component.enregistrer(component.listing!.keys[1]);
    component.retirer(component.listing!.keys[1]);

    expect(snack.open).toHaveBeenCalledTimes(2);
    expect(auth.stepUp).not.toHaveBeenCalled();
  });

  it('sans clé maître, la saisie est fermée et l’écran le dit', async () => {
    await setup('tenant', vide('TENANT', false));
    expect(un('coffre-absent')).not.toBeNull();
    expect((un('saisie-mistral') as HTMLInputElement).disabled).toBeTrue();
  });

  it('un échec de lecture se dit et se réessaie', async () => {
    await setup('tenant', 'erreur');
    expect(component.failed).toBeTrue();
    service.list.and.returnValue(of(vide()));
    component.charger();
    expect(component.failed).toBeFalse();
  });

  it('une action en cours bloque la suivante', async () => {
    await setup('tenant', avecMistral());
    component.busy = 'anthropic';
    component.drafts.mistral = SECRET;
    component.enregistrer(component.listing!.keys[1]);
    component.retirer(component.listing!.keys[1]);
    expect(service.set).not.toHaveBeenCalled();
    expect(service.remove).not.toHaveBeenCalled();
  });
});
