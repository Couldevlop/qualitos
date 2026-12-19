import { provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../../environments/environment';
import { AiProviderKeysService } from './ai-provider-keys.service';

/** Les clés de fournisseur : deux adresses distinctes, et la clé dans le seul corps d'un PUT. */
describe('AiProviderKeysService', () => {
  const tenant = `${environment.apiBaseUrl}/api/v1/ai/provider-keys`;
  const platform = `${environment.apiBaseUrl}/api/v1/platform/ai/provider-keys`;
  let service: AiProviderKeysService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptorsFromDi()), provideHttpClientTesting()]
    });
    service = TestBed.inject(AiProviderKeysService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('la clé du client ne nomme aucun client', () => {
    service.list('tenant').subscribe();
    const req = http.expectOne(tenant);
    expect(req.request.method).toBe('GET');
    req.flush({});
  });

  it('la clé de plateforme a sa propre adresse', () => {
    service.list('platform').subscribe();
    http.expectOne(platform).flush({});
  });

  const KEY = 's'.repeat(20) + 'WXYZ';

  it('enregistre par un PUT qui porte la clé dans le corps, jamais dans l\'adresse', () => {
    service.set('platform', 'mistral', KEY).subscribe();
    const req = http.expectOne(`${platform}/mistral`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ apiKey: KEY });
    expect(req.request.urlWithParams).not.toContain('WXYZ');
    req.flush({});
  });

  it('retire par un DELETE', () => {
    service.remove('tenant', 'anthropic').subscribe();
    const req = http.expectOne(`${tenant}/anthropic`);
    expect(req.request.method).toBe('DELETE');
    req.flush({});
  });
});
