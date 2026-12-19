import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';

import { AuthService } from '../../../core/auth/auth.service';
import { provideDirectoryStub } from '../../../core/directory/testing/directory.stub';
import { AiProviderKeysModule } from '../../../features/admin/ai-keys/ai-provider-keys.module';
import { AiProviderKeysService } from '../../../features/admin/ai-keys/ai-provider-keys.service';
import { SharedModule } from '../../../shared/shared.module';
import { UiModule } from '../../../shared/ui/ui.module';
import { PlatformAiKeysComponent } from './platform-ai-keys.component';

/** La console de l'éditeur règle la clé de la PLATEFORME, jamais celle d'un client. */
describe('PlatformAiKeysComponent', () => {
  let fixture: ComponentFixture<PlatformAiKeysComponent>;
  let keys: jasmine.SpyObj<AiProviderKeysService>;

  beforeEach(async () => {
    keys = jasmine.createSpyObj<AiProviderKeysService>('AiProviderKeysService', ['list', 'set', 'remove']);
    keys.list.and.returnValue(of({ scope: 'PLATFORM', vaultAvailable: true, keys: [] }));
    await TestBed.configureTestingModule({
      declarations: [PlatformAiKeysComponent],
      imports: [SharedModule, UiModule, AiProviderKeysModule, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        provideDirectoryStub(),
        { provide: AiProviderKeysService, useValue: keys },
        { provide: AuthService, useValue: jasmine.createSpyObj<AuthService>('AuthService', ['stepUp']) }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(PlatformAiKeysComponent);
    fixture.detectChanges();
  });

  it('lit les clés de la plateforme', () => {
    expect(keys.list).toHaveBeenCalledOnceWith('platform');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Clés d\'IA');
  });
});
