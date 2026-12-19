import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../../environments/environment';
import { AiKeyedProvider, AiKeyScope, AiProviderKeyListing } from './ai-provider-keys.types';

/**
 * Les clés de fournisseur d'IA (ADR 0169), aux deux surfaces du serveur.
 *
 * <p>Celle du client ne nomme aucun client : c'est celui du jeton, côté
 * serveur. Celle de la plateforme est une autre adresse, gardée par le rôle de
 * super-administrateur ; l'écran ne décide d'aucun droit.
 */
@Injectable({ providedIn: 'root' })
export class AiProviderKeysService {

  private readonly bases: Record<AiKeyScope, string> = {
    tenant: `${environment.apiBaseUrl}/api/v1/ai/provider-keys`,
    platform: `${environment.apiBaseUrl}/api/v1/platform/ai/provider-keys`
  };

  constructor(private readonly http: HttpClient) {}

  list(scope: AiKeyScope): Observable<AiProviderKeyListing> {
    return this.http.get<AiProviderKeyListing>(this.bases[scope]);
  }

  set(scope: AiKeyScope, provider: AiKeyedProvider, apiKey: string): Observable<AiProviderKeyListing> {
    return this.http.put<AiProviderKeyListing>(this.url(scope, provider), { apiKey });
  }

  remove(scope: AiKeyScope, provider: AiKeyedProvider): Observable<AiProviderKeyListing> {
    return this.http.delete<AiProviderKeyListing>(this.url(scope, provider));
  }

  private url(scope: AiKeyScope, provider: AiKeyedProvider): string {
    return `${this.bases[scope]}/${encodeURIComponent(provider)}`;
  }
}
