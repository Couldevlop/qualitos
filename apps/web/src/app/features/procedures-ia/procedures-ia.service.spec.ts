import { HttpHeaders } from '@angular/common/http';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { ProceduresIaService } from './procedures-ia.service';
import { view } from './testing/procedure-fixture';

describe('ProceduresIaService', () => {
  let svc: ProceduresIaService;
  let http: HttpTestingController;
  const base = `${environment.apiBaseUrl}/api/v1/procedures`;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    svc = TestBed.inject(ProceduresIaService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lit les listes, la liste des procédures et une procédure', () => {
    const got: unknown[] = [];
    svc.options().subscribe(x => got.push(x));
    http.expectOne({ method: 'GET', url: `${base}/options` }).flush({});
    svc.list().subscribe(x => got.push(x));
    http.expectOne({ method: 'GET', url: base }).flush([]);
    svc.get('a/b').subscribe(x => got.push(x));
    http.expectOne({ method: 'GET', url: `${base}/a%2Fb` }).flush(view());
    expect(got.length).toBe(3);
  });

  it('génère une procédure sans jamais porter de tenant dans le corps', () => {
    const req = {
      organisation: 'Acme', redacteurAccountId: 'acc', pilotFunction: 'RQ', category: 'QUA', subcategory: 'QUA-1',
      type: 'SUPPORT', detail: 'STANDARD', sector: 'ALL', referentials: ['ISO9001'], context: '', mode: 'AI' as const
    };
    svc.generate(req).subscribe();
    const t = http.expectOne({ method: 'POST', url: `${base}/generate` });
    expect(t.request.body).toEqual(req);
    expect(Object.keys(t.request.body)).not.toContain('tenantId');
    t.flush(view());
  });

  it('envoie chaque geste à son adresse', () => {
    svc.updateContent('p', { titre: 't', organisation: 'o', code: 'c', dateApplication: 'd', sections: [], motif: 'm', lockVersion: 3 }).subscribe();
    const put = http.expectOne({ method: 'PUT', url: `${base}/p/content` }).request.body;
    expect(put.motif).toBe('m');
    expect(put.lockVersion).toBe(3);

    svc.aiEditSection('p', 's 1', 'plus court').subscribe();
    expect(http.expectOne({ method: 'POST', url: `${base}/p/sections/s%201/ai-edit` }).request.body)
      .toEqual({ instruction: 'plus court' });

    svc.addSection('p', { optionCode: null, name: 'N', description: 'D', useAi: true }).subscribe();
    expect(http.expectOne({ method: 'POST', url: `${base}/p/sections` }).request.body.useAi).toBeTrue();

    svc.validate('p').subscribe();
    http.expectOne({ method: 'POST', url: `${base}/p/validate` });

    svc.requestModification('p', 'msg').subscribe();
    expect(http.expectOne({ method: 'POST', url: `${base}/p/modification-request` }).request.body).toEqual({ message: 'msg' });

    svc.updateSignatories('p', [{ id: null, accountId: 'a', functionCode: 'RQ', required: true }]).subscribe();
    expect(http.expectOne({ method: 'PUT', url: `${base}/p/signatories` }).request.body.signatories.length).toBe(1);

    svc.requestSignatures('p').subscribe();
    http.expectOne({ method: 'POST', url: `${base}/p/signature-requests` });

    svc.sign('p', 'g', { typedName: 'N', certified: true, contentHash: 'h' }).subscribe();
    expect(http.expectOne({ method: 'POST', url: `${base}/p/signatories/g/sign` }).request.body.contentHash).toBe('h');

    svc.publish('p', 'proc').subscribe();
    expect(http.expectOne({ method: 'POST', url: `${base}/p/publish` }).request.body).toEqual({ processId: 'proc' });

    svc.documentProcesses().subscribe();
    http.expectOne({ method: 'GET', url: `${environment.apiBaseUrl}/api/v1/documents/processes` }).flush([]);
  });

  it('télécharge l’export en binaire et rend le refus lisible', async () => {
    let name: string | null = null;
    svc.export('p', 'pdf').subscribe(r => { name = r.headers.get('Content-Disposition'); });
    const t = http.expectOne(r => r.url === `${base}/p/export` && r.params.get('format') === 'pdf');
    expect(t.request.responseType).toBe('blob');
    t.flush(new Blob(['x']), { headers: new HttpHeaders({ 'Content-Disposition': 'attachment; filename="a.pdf"' }) });
    expect(name).toContain('a.pdf');

    let message: string | undefined;
    const done = new Promise<void>(resolve => {
      svc.export('p', 'docx').subscribe({ error: e => { message = e.error?.userMessage; resolve(); } });
    });
    http.expectOne(r => r.url === `${base}/p/export`).flush(
      new Blob([JSON.stringify({ userMessage: 'Refusé' })], { type: 'application/json' }),
      { status: 409, statusText: 'Conflict' });
    await done;
    expect(message).toBe('Refusé');
  });
});
