import { HttpClient, HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { catchError } from 'rxjs/operators';

import { environment } from '../../../environments/environment';
import { readableBlobError } from '../../core/http/file-download';
import {
  AddSectionRequest,
  DocumentProcess,
  ExportFormat,
  GenerateProcedureRequest,
  ProcedureContentUpdate,
  ProcedureOptions,
  ProcedureSummary,
  ProcedureView,
  SignatoryInput,
  SignRequest
} from './procedures-ia.types';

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

  generate(req: GenerateProcedureRequest): Observable<ProcedureView> {
    return this.http.post<ProcedureView>(`${this.base}/generate`, req);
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
