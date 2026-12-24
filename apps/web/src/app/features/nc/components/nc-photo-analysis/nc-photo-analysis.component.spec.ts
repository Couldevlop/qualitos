import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed, discardPeriodicTasks, fakeAsync, tick } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject, of } from 'rxjs';

import { environment } from '../../../../../environments/environment';
import { AuthzService } from '../../../../core/authz/authz.service';
import { ConnectivityService } from '../../../../core/offline/connectivity.service';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { NcPhoto } from '../../nc.types';
import { NcPhotoAnalysisComponent, PHOTO_ANALYSIS_POLL_MS } from './nc-photo-analysis.component';
import { PhotoAnalysis, PhotoAnalysisFailure } from './nc-photo-analysis.service';

const BASE = `${environment.apiBaseUrl}/api/v1/nc/nc-1/photos`;

function photo(id: string, contentType: string): NcPhoto {
  return {
    id, url: 'data:image/png;base64,', contentType, sizeBytes: 3, originalFilename: `${id}.jpg`,
    createdAt: '2026-12-24T09:00:00Z'
  };
}

function analysis(over: Partial<PhotoAnalysis> = {}): PhotoAnalysis {
  return {
    id: 'a1', photoId: 'p1', status: 'DONE', subject: 'Une bielle', failure: null,
    defects: [{ name: 'Fissure', location: 'bord gauche', description: 'Ligne sombre', confidence: 70 }],
    startedAt: '2026-12-24T09:00:00Z', finishedAt: '2026-12-24T09:01:20Z', ...over
  };
}

const RUNNING = analysis({ status: 'RUNNING', subject: null, defects: [], finishedAt: null });

describe('NcPhotoAnalysisComponent', () => {
  let fixture: ComponentFixture<NcPhotoAnalysisComponent>;
  let http: HttpTestingController;
  let online: BehaviorSubject<boolean>;
  let allowed: boolean;

  function setup(photos: NcPhoto[] | null, latest: PhotoAnalysis[] = []): void {
    fixture = TestBed.createComponent(NcPhotoAnalysisComponent);
    fixture.componentInstance.ncId = 'nc-1';
    fixture.componentInstance.photos = photos;
    fixture.detectChanges();
    http.expectOne(`${BASE}/defect-analyses`).flush(latest);
    fixture.detectChanges();
  }

  function all(test: string): HTMLElement[] {
    return Array.from(fixture.nativeElement.querySelectorAll(`[data-test="${test}"]`));
  }

  beforeEach(() => {
    online = new BehaviorSubject<boolean>(true);
    allowed = true;
    TestBed.configureTestingModule({
      declarations: [NcPhotoAnalysisComponent],
      imports: [SharedModule, UiModule, HttpClientTestingModule, NoopAnimationsModule],
      providers: [
        { provide: ConnectivityService, useValue: { online$: online } },
        { provide: AuthzService, useValue: { can: () => of(allowed) } }
      ]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('ne propose que les photos JPEG et PNG déjà jointes', () => {
    setup([photo('p1', 'image/jpeg'), photo('p2', 'IMAGE/PNG'), photo('d', 'application/pdf'), photo('h', 'image/heic')]);
    expect(all('photo').length).toBe(2);
    expect(all('analyze').length).toBe(2);
    expect(fixture.nativeElement.querySelector('input[type=file]')).toBeNull();
  });

  it('sans photo lisible, dit quoi joindre', () => {
    setup(null);
    expect(all('no-photo').length).toBe(1);
    expect(all('photo').length).toBe(0);
  });

  it('montre les défauts relevés, avec la confiance que l’IA déclare', () => {
    setup([photo('p1', 'image/jpeg')], [analysis()]);
    expect(all('subject')[0].textContent).toContain('Une bielle');
    const defect = all('defect')[0].textContent!;
    expect(defect).toContain('Fissure');
    expect(defect).toContain('bord gauche');
    expect(defect).toContain('Ligne sombre');
    expect(defect).toContain('70 %');
  });

  it('dit quand aucun défaut n’est relevé', () => {
    setup([photo('p1', 'image/jpeg')], [analysis({ defects: [] })]);
    expect(all('none').length).toBe(1);
    expect(all('defect').length).toBe(0);
  });

  it('lance l’analyse, la relit jusqu’à son terme, puis s’arrête', fakeAsync(() => {
    setup([photo('p1', 'image/jpeg')]);
    all('analyze')[0].click();
    fixture.componentInstance.analyze(photo('p1', 'image/jpeg')); // un second clic ne part pas
    const req = http.expectOne(`${BASE}/p1/defect-analysis`);
    expect(req.request.method).toBe('POST');
    req.flush(RUNNING);
    fixture.detectChanges();
    expect(all('running').length).toBe(1);
    expect(all('analyze').length).toBe(0);

    tick(PHOTO_ANALYSIS_POLL_MS);
    http.expectOne(`${BASE}/defect-analyses`).flush([RUNNING]);
    tick(PHOTO_ANALYSIS_POLL_MS);
    http.expectOne(`${BASE}/defect-analyses`).flush([analysis()]);
    fixture.detectChanges();
    expect(all('defect').length).toBe(1);

    tick(PHOTO_ANALYSIS_POLL_MS * 3);
    http.expectNone(`${BASE}/defect-analyses`);
  }));

  it('une relecture en échec n’arrête pas la suivante, quitter l’écran oui', fakeAsync(() => {
    setup([photo('p1', 'image/jpeg')], [RUNNING]);
    tick(PHOTO_ANALYSIS_POLL_MS);
    http.expectOne(`${BASE}/defect-analyses`).flush(null, { status: 503, statusText: 'x' });
    tick(PHOTO_ANALYSIS_POLL_MS);
    http.expectOne(`${BASE}/defect-analyses`).flush([RUNNING]);
    fixture.destroy();
    tick(PHOTO_ANALYSIS_POLL_MS);
    http.expectNone(`${BASE}/defect-analyses`);
    discardPeriodicTasks();
  }));

  it('un lancement refusé se dit et rend le bouton', () => {
    setup([photo('p1', 'image/jpeg')]);
    const snack = spyOn(TestBed.inject(MatSnackBar), 'open');
    all('analyze')[0].click();
    http.expectOne(`${BASE}/p1/defect-analysis`).flush(null, { status: 500, statusText: 'x' });
    fixture.detectChanges();
    expect(snack).toHaveBeenCalled();
    expect((all('analyze')[0] as HTMLButtonElement).disabled).toBeFalse();
  });

  it('un échec dit sa raison et peut se relancer', () => {
    const expected: Record<PhotoAnalysisFailure, string> = {
      EXTERNAL_PROVIDER: 'fournisseur d\'IA externe', MODEL_WITHOUT_IMAGES: 'ne lit pas les images', SATURATED: 'déjà en cours', TENANT_BUSY: 'déjà en cours',
      EXPIRED: 'délai', ERROR: 'pas abouti', UNUSABLE_ANSWER: 'pas abouti'
    };
    setup([photo('p1', 'image/jpeg')], [analysis({ status: 'FAILED', subject: null, defects: [], failure: 'ERROR' })]);
    expect(all('failed')[0].textContent).toContain('pas abouti');
    expect(all('analyze').length).toBe(1);
    for (const failure of Object.keys(expected) as PhotoAnalysisFailure[]) {
      expect(fixture.componentInstance.failureText(analysis({ failure }))).toContain(expected[failure]);
    }
  });

  it('hors-ligne, le bouton se désactive et l’écran le dit', () => {
    online.next(false);
    setup([photo('p1', 'image/jpeg')]);
    expect((all('analyze')[0] as HTMLButtonElement).disabled).toBeTrue();
    expect(all('offline').length).toBe(1);
  });

  it('sans le droit de joindre une photo, on lit sans lancer', () => {
    allowed = false;
    setup([photo('p1', 'image/jpeg')], [analysis()]);
    expect(all('defect').length).toBe(1);
    expect(all('analyze').length).toBe(0);
  });
});
