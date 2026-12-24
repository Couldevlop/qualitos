import { HttpHeaders } from '@angular/common/http';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed, discardPeriodicTasks, fakeAsync, tick } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import {
  GENERATION_DEADLINE_GRACE_MS,
  GENERATION_DEFAULT_DURATION_MS,
  GENERATION_POLL_MS,
  GenerationWaitExceeded,
  generationMaxWaitMs,
  ProceduresIaService
} from './procedures-ia.service';
import { GenerateProcedureRequest, ProcedureView } from './procedures-ia.types';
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
      type: 'SUPPORT', detail: 'STANDARD', sector: 'ALL', language: 'fr', referentials: ['ISO9001'], context: '', mode: 'AI' as const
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

  describe('rédaction par l’IA', () => {
    const req: GenerateProcedureRequest = {
      organisation: '', redacteurAccountId: null, pilotFunction: 'RQ', category: 'QUA', subcategory: 'QUA-1',
      type: 'SUPPORT', detail: 'STANDARD', sector: 'ALL', language: 'fr', referentials: [], context: '', mode: 'AI'
    };
    const jobUrl = `${base}/generations/job%201`;

    function started(): void {
      const t = http.expectOne({ method: 'POST', url: `${base}/generate` });
      expect(t.request.body).toEqual(req);
      t.flush({ id: 'job 1', status: 'EN_COURS' }, { status: 202, statusText: 'Accepted' });
    }

    it('suit la tâche puis rend la procédure créée', fakeAsync(() => {
      let got: ProcedureView | null = null;
      svc.draftWithAi(req).subscribe(v => { got = v; });
      started();
      tick(GENERATION_POLL_MS - 1);
      http.expectNone(jobUrl);
      tick(1);
      http.expectOne({ method: 'GET', url: jobUrl }).flush({ id: 'job 1', status: 'EN_COURS' });
      tick(GENERATION_POLL_MS);
      http.expectOne({ method: 'GET', url: jobUrl }).flush({ id: 'job 1', status: 'TERMINEE', procedureId: 'proc-9' });
      http.expectOne({ method: 'GET', url: `${base}/proc-9` }).flush(view());
      expect(got).not.toBeNull();
      tick(GENERATION_POLL_MS);
      http.expectNone(jobUrl);
    }));

    it('rend le refus d’une tâche en échec avec son statut', fakeAsync(() => {
      let err: { status?: number; error?: { type?: string } } | null = null;
      svc.draftWithAi(req).subscribe({ error: e => { err = e; } });
      started();
      tick(GENERATION_POLL_MS);
      http.expectOne(jobUrl).flush({
        id: 'job 1', status: 'ECHEC',
        error: { type: 'procedure-ai-output', status: 502, detail: 'Réponse non exploitable.' }
      });
      expect(err!.status).toBe(502);
      expect(err!.error!.type).toBe('procedure-ai-output');
    }));

    it('une tâche en échec sans refus détaillé vaut une erreur serveur', fakeAsync(() => {
      let status: number | undefined;
      svc.draftWithAi(req).subscribe({ error: e => { status = e.status; } });
      started();
      tick(GENERATION_POLL_MS);
      http.expectOne(jobUrl).flush({ id: 'job 1', status: 'ECHEC' });
      expect(status).toBe(500);
    }));

    /** Suit une tâche toujours en cours pendant `ms`, une lecture par intervalle. */
    function pollRunning(ms: number): void {
      for (let waited = GENERATION_POLL_MS; waited <= ms; waited += GENERATION_POLL_MS) {
        tick(GENERATION_POLL_MS);
        http.match(jobUrl).filter(t => !t.cancelled).forEach(t => t.flush({ id: 'job 1', status: 'EN_COURS' }));
      }
    }

    it('attend jusqu’à l’échéance donnée par le serveur, pas cinq minutes', fakeAsync(() => {
      let err: unknown = null;
      svc.draftWithAi(req).subscribe({ error: e => { err = e; } });
      http.expectOne({ method: 'POST', url: `${base}/generate` }).flush({
        id: 'job 1', status: 'EN_COURS', startedAt: '2026-12-19T19:33:47Z', deadlineAt: '2026-12-19T19:53:47Z'
      }, { status: 202, statusText: 'Accepted' });
      pollRunning(10 * 60 * 1000);
      expect(err).toBeNull();
      // Le serveur rend l'échec final après dix minutes : l'écran le voit.
      tick(GENERATION_POLL_MS);
      http.expectOne(jobUrl).flush({
        id: 'job 1', status: 'ECHEC',
        error: { type: 'ai-gateway-unavailable', status: 503, detail: 'Passerelle IA indisponible' }
      });
      expect((err as { status?: number }).status).toBe(503);
    }));

    it('cesse d’attendre une fois l’échéance et sa marge passées', fakeAsync(() => {
      let err: unknown = null;
      svc.draftWithAi(req).subscribe({ error: e => { err = e; } });
      http.expectOne({ method: 'POST', url: `${base}/generate` }).flush({
        id: 'job 1', status: 'EN_COURS', startedAt: '2026-12-19T19:33:47Z', deadlineAt: '2026-12-19T19:43:47Z'
      }, { status: 202, statusText: 'Accepted' });
      const wait = 10 * 60 * 1000 + GENERATION_DEADLINE_GRACE_MS;
      pollRunning(wait - GENERATION_POLL_MS);
      expect(err).toBeNull();
      pollRunning(GENERATION_POLL_MS);
      expect(err).toEqual(jasmine.any(GenerationWaitExceeded));
      discardPeriodicTasks();
    }));

    it('sans échéance lisible, attend la durée d’une tâche du moteur', fakeAsync(() => {
      let err: unknown = null;
      svc.draftWithAi(req).subscribe({ error: e => { err = e; } });
      started();
      pollRunning(GENERATION_DEFAULT_DURATION_MS);
      expect(err).toBeNull();
      pollRunning(GENERATION_DEADLINE_GRACE_MS);
      expect(err).toEqual(jasmine.any(GenerationWaitExceeded));
      discardPeriodicTasks();
    }));

    it('se désabonner cesse d’interroger le serveur', fakeAsync(() => {
      const sub = svc.draftWithAi(req).subscribe();
      started();
      sub.unsubscribe();
      tick(GENERATION_POLL_MS * 3);
      http.expectNone(jobUrl);
    }));
  });

  describe('durée d’attente d’une tâche', () => {
    it('vaut l’écart entre échéance et début, plus la marge', () => {
      expect(generationMaxWaitMs({
        id: 'j', status: 'EN_COURS', startedAt: '2026-12-19T19:33:47Z', deadlineAt: '2026-12-19T19:53:47Z'
      })).toBe(20 * 60 * 1000 + GENERATION_DEADLINE_GRACE_MS);
    });

    it('retombe sur la durée du moteur sans échéance, avec une date illisible ou à rebours', () => {
      const fallback = GENERATION_DEFAULT_DURATION_MS + GENERATION_DEADLINE_GRACE_MS;
      expect(generationMaxWaitMs({ id: 'j', status: 'EN_COURS' })).toBe(fallback);
      expect(generationMaxWaitMs({ id: 'j', status: 'EN_COURS', startedAt: '2026-12-19T19:33:47Z' })).toBe(fallback);
      expect(generationMaxWaitMs({
        id: 'j', status: 'EN_COURS', startedAt: 'hier', deadlineAt: '2026-12-19T19:53:47Z'
      })).toBe(fallback);
      expect(generationMaxWaitMs({
        id: 'j', status: 'EN_COURS', startedAt: '2026-12-19T19:53:47Z', deadlineAt: '2026-12-19T19:33:47Z'
      })).toBe(fallback);
    });
  });
});
