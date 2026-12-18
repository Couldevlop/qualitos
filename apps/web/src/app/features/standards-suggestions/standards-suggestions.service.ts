import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AnalysisResult, EvidenceSuggestion, RefusalReason, SuggestionOverview } from './standards-suggestions.types';

/**
 * Suggestions de rattachement de preuves entre normes (ADR 0165). Le client et
 * la personne qui décide viennent du jeton, côté serveur (§18.2 #2).
 */
@Injectable({ providedIn: 'root' })
export class StandardsSuggestionsService {

  private readonly endpoint = `${environment.apiBaseUrl}/api/v1/standards/evidence-suggestions`;

  constructor(private readonly http: HttpClient) {}

  overview(targetStandard?: string | null): Observable<SuggestionOverview> {
    let params = new HttpParams();
    if (targetStandard) {
      params = params.set('targetStandard', targetStandard);
    }
    return this.http.get<SuggestionOverview>(this.endpoint, { params });
  }

  /** Lancée après le rattachement d'une preuve de type document. */
  analyze(adoptionId: string, evidenceId: string): Observable<AnalysisResult> {
    return this.http.post<AnalysisResult>(`${this.endpoint}/analyze`, { adoptionId, evidenceId });
  }

  accept(id: string): Observable<EvidenceSuggestion> {
    return this.http.post<EvidenceSuggestion>(`${this.endpoint}/${id}/accept`, {});
  }

  acceptAsPartial(id: string): Observable<EvidenceSuggestion> {
    return this.http.post<EvidenceSuggestion>(`${this.endpoint}/${id}/accept-partial`, {});
  }

  refuse(id: string, reason: RefusalReason): Observable<EvidenceSuggestion> {
    return this.http.post<EvidenceSuggestion>(`${this.endpoint}/${id}/refuse`, { reason });
  }
}
