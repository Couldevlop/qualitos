import { provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../environments/environment';
import { OffboardingService } from './offboarding.service';

/** La fin de contrat d'un client : chaque geste vise la ressource du client désigné. */
describe('OffboardingService', () => {
  const base = `${environment.apiBaseUrl}/api/v1/offboarding/tenants/t-1`;
  let service: OffboardingService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptorsFromDi()), provideHttpClientTesting()]
    });
    service = TestBed.inject(OffboardingService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lit l\'état de la fin de contrat', () => {
    service.get('t-1').subscribe();
    const req = http.expectOne(base);
    expect(req.request.method).toBe('GET');
    req.flush({});
  });

  it('lance l\'export et fait le point par des POST sans corps', () => {
    service.startExport('t-1').subscribe();
    const exp = http.expectOne(`${base}/export`);
    expect(exp.request.method).toBe('POST');
    expect(exp.request.body).toBeNull();
    exp.flush({});

    service.sync('t-1').subscribe();
    const sync = http.expectOne(`${base}/sync`);
    expect(sync.request.method).toBe('POST');
    sync.flush({});
  });

  it('demande le lien de téléchargement de l\'archive', () => {
    let url = '';
    service.exportLink('t-1').subscribe(l => (url = l.url));
    const req = http.expectOne(`${base}/export/link`);
    expect(req.request.method).toBe('GET');
    req.flush({ url: 'https://s3/x.zip', expiresAt: '2026-12-15T10:00:00Z' });
    expect(url).toBe('https://s3/x.zip');
  });

  it('envoie le nom retapé avec la demande d\'effacement', () => {
    service.purge('t-1', 'Hôpital Nord').subscribe();
    const req = http.expectOne(`${base}/purge`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ tenantName: 'Hôpital Nord' });
    req.flush({});
  });

  it('télécharge le certificat en binaire', () => {
    service.certificate('t-1').subscribe();
    const req = http.expectOne(`${base}/certificate`);
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['%PDF']));
  });

  it('encode l\'identifiant du client dans le chemin', () => {
    service.get('a/b').subscribe();
    http.expectOne(`${environment.apiBaseUrl}/api/v1/offboarding/tenants/a%2Fb`).flush({});
  });
});
