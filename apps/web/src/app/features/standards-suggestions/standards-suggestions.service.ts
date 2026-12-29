import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import {
  AdoptionCompliance, AdoptionSuggestions, AnalysisView, EvidenceSuggestion, RefusalReason,
  RequirementProposal, SuggestionOverview
} from './standards-suggestions.types';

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

  /**
   * Lancée après le rattachement d'une preuve de type document. Le serveur rend la
   * main tout de suite (202) : l'analyse se lit ensuite jusqu'à son terme.
   */
  analyze(adoptionId: string, evidenceId: string): Observable<AnalysisView> {
    return this.http.post<AnalysisView>(`${this.endpoint}/analyze`, { adoptionId, evidenceId });
  }

  /** Les exigences de la norme les plus proches d'un document de la GED (ADR 0181). */
  proposeForDocument(adoptionId: string, documentId: string): Observable<RequirementProposal> {
    return this.http.post<RequirementProposal>(
      `${environment.apiBaseUrl}/api/v1/standards/requirement-proposals`, { adoptionId, documentId });
  }

  /** Les mêmes pour un fichier : le serveur le lit sans le déposer dans la GED. */
  proposeForFile(adoptionId: string, file: File): Observable<RequirementProposal> {
    const form = new FormData();
    form.append('file', file, file.name);
    return this.http.post<RequirementProposal>(
      `${environment.apiBaseUrl}/api/v1/document-files/standards-evidence/${adoptionId}/requirement-proposals`, form);
  }

  analysis(id: string): Observable<AnalysisView> {
    return this.http.get<AnalysisView>(`${this.endpoint}/analyses/${id}`);
  }

  /** Les analyses encore en cours des preuves de cette norme adoptée. */
  runningAnalyses(adoptionId: string): Observable<AnalysisView[]> {
    return this.http.get<AnalysisView[]>(`${this.endpoint}/analyses`,
      { params: new HttpParams().set('adoptionId', adoptionId) });
  }

  /** Les suggestions nées des preuves de cette norme adoptée, et sa conformité. */
  forAdoption(adoptionId: string): Observable<AdoptionSuggestions> {
    return this.http.get<AdoptionSuggestions>(`${this.endpoint}/adoptions/${adoptionId}`);
  }

  /** Prouvé et suggéré en attente, norme adoptée par norme adoptée. */
  compliance(): Observable<AdoptionCompliance[]> {
    return this.http.get<AdoptionCompliance[]>(`${this.endpoint}/compliance`);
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
