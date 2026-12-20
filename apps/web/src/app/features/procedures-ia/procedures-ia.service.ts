import { HttpClient, HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, throwError, timer } from 'rxjs';
import { catchError, exhaustMap, first, switchMap, timeout } from 'rxjs/operators';

import { environment } from '../../../environments/environment';
import { readableBlobError } from '../../core/http/file-download';
import {
  AddSectionRequest,
  DocumentProcess,
  ExportFormat,
  GenerateProcedureRequest,
  GenerationJob,
  ProcedureContentUpdate,
  ProcedureOptions,
  ProcedureSummary,
  ProcedureView,
  SignatoryInput,
  SignRequest
} from './procedures-ia.types';

/** Intervalle entre deux lectures de l'état d'une rédaction par l'IA. */
export const GENERATION_POLL_MS = 2500;
/**
 * Durée d'une tâche quand le serveur n'en donne pas l'échéance : celle du moteur
 * (`GenerationJob.MAX_DURATION`, 20 min). Passé l'échéance, le serveur lit une tâche
 * encore en cours comme un échec.
 */
export const GENERATION_DEFAULT_DURATION_MS = 20 * 60 * 1000;
/**
 * Marge au-delà de l'échéance : deux lectures, pour que celle qui suit l'échéance,
 * où le serveur rend l'échec, ait le temps d'aboutir.
 */
export const GENERATION_DEADLINE_GRACE_MS = 2 * GENERATION_POLL_MS;

/**
 * Combien de temps l'écran attend une tâche : sa durée selon le serveur
 * (`deadlineAt` − `startedAt`, deux heures du serveur, insensibles au décalage de
 * l'horloge du poste), plus la marge. Sans échéance lisible, la durée du moteur.
 */
export function generationMaxWaitMs(job: GenerationJob): number {
  const start = job.startedAt ? Date.parse(job.startedAt) : NaN;
  const end = job.deadlineAt ? Date.parse(job.deadlineAt) : NaN;
  const duration = end - start;
  return (Number.isFinite(duration) && duration > 0 ? duration : GENERATION_DEFAULT_DURATION_MS)
    + GENERATION_DEADLINE_GRACE_MS;
}

/** L'écran a cessé d'attendre une rédaction qui se poursuit côté serveur. */
export class GenerationWaitExceeded extends Error {
  constructor() {
    super('generation-wait-exceeded');
  }
}

/**
 * Accès aux procédures rédigées par l'IA (`/api/v1/procedures`).
 *
 * <p>Le tenant et l'auteur de chaque geste sont tirés du jeton côté serveur ;
 * aucun corps de requête ne les porte. Chaque mutation rend la procédure
 * complète : statut, empreinte, signatures et journal se relisent ensemble.
 */
@Injectable({ providedIn: 'root' })
export class ProceduresIaService {

  private readonly base = `${environment.apiBaseUrl}/api/v1/procedures`;

  constructor(private readonly http: HttpClient) {}

  options(): Observable<ProcedureOptions> {
    return this.http.get<ProcedureOptions>(`${this.base}/options`);
  }

  list(): Observable<ProcedureSummary[]> {
    return this.http.get<ProcedureSummary[]>(this.base);
  }

  get(id: string): Observable<ProcedureView> {
    return this.http.get<ProcedureView>(`${this.base}/${encodeURIComponent(id)}`);
  }

  /** Le modèle local : le serveur rédige sur-le-champ et rend la procédure (201). */
  generate(req: GenerateProcedureRequest): Observable<ProcedureView> {
    return this.http.post<ProcedureView>(`${this.base}/generate`, req);
  }

  /** L'IA : le serveur lance la rédaction en arrière-plan et rend la tâche (202). */
  startGeneration(req: GenerateProcedureRequest): Observable<GenerationJob> {
    return this.http.post<GenerationJob>(`${this.base}/generate`, req);
  }

  generation(jobId: string): Observable<GenerationJob> {
    return this.http.get<GenerationJob>(`${this.base}/generations/${encodeURIComponent(jobId)}`);
  }

  /**
   * Rédige avec l'IA : lance la tâche, lit son état toutes les
   * {@link GENERATION_POLL_MS} ms, puis rend la procédure créée. Une tâche en
   * échec rend son refus comme l'aurait fait l'appel direct (même statut) ;
   * au-delà de l'échéance de la tâche ({@link generationMaxWaitMs}),
   * {@link GenerationWaitExceeded}.
   * Se désabonner cesse d'attendre sans rien annuler côté serveur.
   */
  draftWithAi(req: GenerateProcedureRequest): Observable<ProcedureView> {
    return this.startGeneration(req).pipe(
      switchMap(job => timer(GENERATION_POLL_MS, GENERATION_POLL_MS).pipe(
        exhaustMap(() => this.generation(job.id)),
        first(j => j.status !== 'EN_COURS'),
        timeout({ first: generationMaxWaitMs(job), with: () => throwError(() => new GenerationWaitExceeded()) })
      )),
      switchMap(j => j.status === 'TERMINEE' && j.procedureId
        ? this.get(j.procedureId)
        : throwError(() => ({ status: j.error?.status ?? 500, error: j.error })))
    );
  }

  updateContent(id: string, body: ProcedureContentUpdate): Observable<ProcedureView> {
    return this.http.put<ProcedureView>(`${this.url(id)}/content`, body);
  }

  aiEditSection(id: string, sectionId: string, instruction: string): Observable<ProcedureView> {
    return this.http.post<ProcedureView>(
      `${this.url(id)}/sections/${encodeURIComponent(sectionId)}/ai-edit`, { instruction });
  }

  addSection(id: string, body: AddSectionRequest): Observable<ProcedureView> {
    return this.http.post<ProcedureView>(`${this.url(id)}/sections`, body);
  }

  validate(id: string): Observable<ProcedureView> {
    return this.http.post<ProcedureView>(`${this.url(id)}/validate`, {});
  }

  requestModification(id: string, message: string): Observable<ProcedureView> {
    return this.http.post<ProcedureView>(`${this.url(id)}/modification-request`, { message });
  }

  updateSignatories(id: string, signatories: SignatoryInput[]): Observable<ProcedureView> {
    return this.http.put<ProcedureView>(`${this.url(id)}/signatories`, { signatories });
  }

  requestSignatures(id: string): Observable<ProcedureView> {
    return this.http.post<ProcedureView>(`${this.url(id)}/signature-requests`, {});
  }

  sign(id: string, signatoryId: string, body: SignRequest): Observable<ProcedureView> {
    return this.http.post<ProcedureView>(
      `${this.url(id)}/signatories/${encodeURIComponent(signatoryId)}/sign`, body);
  }

  /** Le fichier Word ou PDF ; le nom vient de l'en-tête `Content-Disposition`. */
  export(id: string, format: ExportFormat): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.url(id)}/export`, {
      params: { format }, observe: 'response', responseType: 'blob'
    }).pipe(catchError((err: HttpErrorResponse) => readableBlobError(err)));
  }

  publish(id: string, processId: string): Observable<ProcedureView> {
    return this.http.post<ProcedureView>(`${this.url(id)}/publish`, { processId });
  }

  /** Les processus documentaires de la GED, sous lesquels classer la procédure. */
  documentProcesses(): Observable<DocumentProcess[]> {
    return this.http.get<DocumentProcess[]>(`${environment.apiBaseUrl}/api/v1/documents/processes`);
  }

  private url(id: string): string {
    return `${this.base}/${encodeURIComponent(id)}`;
  }
}
