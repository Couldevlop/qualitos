import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../../../environments/environment';

export type PhotoAnalysisStatus = 'RUNNING' | 'DONE' | 'FAILED';

export type PhotoAnalysisFailure =
  | 'ERROR' | 'UNUSABLE_ANSWER' | 'EXTERNAL_PROVIDER' | 'MODEL_WITHOUT_IMAGES'
  | 'SATURATED' | 'TENANT_BUSY' | 'EXPIRED';

export interface PhotoDefect {
  name: string;
  location: string;
  description: string;
  /** Ce que le modèle déclare, de 0 à 100 ; ce n'est pas une mesure. */
  confidence: number;
}

export interface PhotoAnalysis {
  id: string;
  photoId: string;
  status: PhotoAnalysisStatus;
  subject: string | null;
  defects: PhotoDefect[];
  failure: PhotoAnalysisFailure | null;
  startedAt: string;
  finishedAt: string | null;
}

/** Les défauts que l'IA locale dit voir sur les photos d'un écart (ADR 0176). */
@Injectable({ providedIn: 'root' })
export class NcPhotoAnalysisService {

  constructor(private readonly http: HttpClient) {}

  /** La dernière analyse de chaque photo de l'écart. */
  latest(ncId: string): Observable<PhotoAnalysis[]> {
    return this.http.get<PhotoAnalysis[]>(`${this.photos(ncId)}/defect-analyses`);
  }

  /** Lance l'analyse ; le serveur rend la main tout de suite (202). */
  start(ncId: string, photoId: string): Observable<PhotoAnalysis> {
    return this.http.post<PhotoAnalysis>(`${this.photos(ncId)}/${photoId}/defect-analysis`, {});
  }

  private photos(ncId: string): string {
    return `${environment.apiBaseUrl}/api/v1/nc/${ncId}/photos`;
  }
}
