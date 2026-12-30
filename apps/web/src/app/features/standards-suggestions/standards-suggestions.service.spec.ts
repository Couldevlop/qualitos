import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { StandardsSuggestionsService } from './standards-suggestions.service';
import {
  clauseLabel, linkLabel, refusalLabel, standardLabel, verdictLabel, versionLabel
} from './standards-suggestions.labels';

describe('StandardsSuggestionsService', () => {
  const base = `${environment.apiBaseUrl}/api/v1/standards/evidence-suggestions`;
  let svc: StandardsSuggestionsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    svc = TestBed.inject(StandardsSuggestionsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lit la vue d\'ensemble, filtrée ou non par norme cible', () => {
    svc.overview().subscribe();
    expect(http.expectOne(base).request.params.has('targetStandard')).toBeFalse();

    svc.overview('iso-14001').subscribe();
    expect(http.expectOne(r => r.url === base).request.params.get('targetStandard')).toBe('iso-14001');
  });

  it('demande les exigences proches d\'un document, ou d\'un fichier transmis tel quel', () => {
    svc.proposeForDocument('ad1', 'doc1').subscribe();
    const byDocument = http.expectOne(`${environment.apiBaseUrl}/api/v1/standards/requirement-proposals`);
    expect(byDocument.request.body).toEqual({ adoptionId: 'ad1', documentId: 'doc1' });

    const file = new File(['x'], 'PV.pdf');
    svc.proposeForFile('ad1', file).subscribe();
    const byFile = http.expectOne(
      `${environment.apiBaseUrl}/api/v1/document-files/standards-evidence/ad1/requirement-proposals`);
    expect((byFile.request.body as FormData).get('file')).toEqual(file);
  });

  it('cherche les normes qui partagent une clause, les compare et y lie la pièce', () => {
    const url = `${environment.apiBaseUrl}/api/v1/standards/shared-clauses`;
    svc.sharedClauses('ad1', 'r1').subscribe();
    http.expectOne(r => r.url === url && r.params.get('adoptionId') === 'ad1' && r.params.get('requirementId') === 'r1');
    svc.compareClauses('ad1', 'r1', ['ad2']).subscribe();
    expect(http.expectOne(`${url}/compare`).request.body)
      .toEqual({ adoptionId: 'ad1', requirementId: 'r1', otherAdoptionIds: ['ad2'] });
    svc.linkShared('doc1', 'PV', [{
      adoptionId: 'ad2', standardCode: 'iso-14001', standardName: 'ISO 14001', clauseCode: '7.2', clauseTitle: 'C',
      origin: 'CATALOGUE', requirements: [{ id: 'e72', code: '7.2', clauseTitle: 'C', text: 'T' }]
    }]).subscribe();
    expect(http.expectOne(`${url}/evidence`).request.body)
      .toEqual({ documentId: 'doc1', note: 'PV', targets: [{ adoptionId: 'ad2', requirementIds: ['e72'] }] });
  });

  it('adresse chaque geste à son point d\'entrée', () => {
    svc.analyze('ad1', 'ev1').subscribe();
    const analyze = http.expectOne(`${base}/analyze`);
    expect(analyze.request.method).toBe('POST');
    expect(analyze.request.body).toEqual({ adoptionId: 'ad1', evidenceId: 'ev1' });

    svc.accept('s1').subscribe();
    expect(http.expectOne(`${base}/s1/accept`).request.method).toBe('POST');

    svc.acceptAsPartial('s1').subscribe();
    expect(http.expectOne(`${base}/s1/accept-partial`).request.method).toBe('POST');

    svc.refuse('s1', 'OUT_OF_SCOPE').subscribe();
    expect(http.expectOne(`${base}/s1/refuse`).request.body).toEqual({ reason: 'OUT_OF_SCOPE' });
  });

  it('lit une analyse, celles en cours d\'une norme, son espace et la conformité par norme', () => {
    svc.analysis('an1').subscribe();
    expect(http.expectOne(`${base}/analyses/an1`).request.method).toBe('GET');

    svc.runningAnalyses('ad1').subscribe();
    expect(http.expectOne(r => r.url === `${base}/analyses`).request.params.get('adoptionId')).toBe('ad1');

    svc.forAdoption('ad1').subscribe();
    expect(http.expectOne(`${base}/adoptions/ad1`).request.method).toBe('GET');

    svc.compliance().subscribe();
    expect(http.expectOne(`${base}/compliance`).request.method).toBe('GET');
  });
});

describe('libellés des suggestions', () => {
  it('écrit les normes et les clauses comme on les lit', () => {
    expect(standardLabel('iso-14001')).toBe('ISO 14001');
    expect(standardLabel('custom')).toBe('CUSTOM');
    expect(clauseLabel('iso-9001', '5.2')).toBe('ISO 9001 §5.2');
  });

  it('nomme verdicts, liens et motifs', () => {
    expect(verdictLabel('FITS')).toBe('Convient');
    expect(verdictLabel('PARTIAL')).toBe('Partiel');
    expect(verdictLabel(null)).toBe('');
    expect(linkLabel('EQUIVALENT')).toBe('Équivalente');
    expect(linkLabel('COVERS')).toBe('Couvre');
    expect(linkLabel('RELATED')).toBe('Liée');
    expect(refusalLabel('INSUFFICIENT_CONTENT')).toBe('Contenu insuffisant');
    expect(refusalLabel('OUT_OF_SCOPE')).toBe('Hors périmètre');
    expect(refusalLabel('OTHER')).toBe('Autre');
    expect(refusalLabel(null)).toBe('');
  });

  it('dit la version lue et sa signature', () => {
    expect(versionLabel('APPROVED', true)).toBe('Version approuvée, signée');
    expect(versionLabel('PUBLISHED', false)).toBe('Version publiée');
    expect(versionLabel('IN_REVIEW', false)).toBe('Version en revue');
    expect(versionLabel('OBSOLETE', false)).toBe('Version obsolète');
    expect(versionLabel('DRAFT', false)).toBe('Version brouillon');
    expect(versionLabel(null, false)).toBe('Version brouillon');
  });
});
