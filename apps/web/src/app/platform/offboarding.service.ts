import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../environments/environment';
import { OffboardingExportLink, OffboardingView } from './offboarding.types';

/**
 * La fin de contrat d'un client, côté éditeur (super administrateur).
 *
 * L'ingress route `/api/v1/offboarding` vers api-core, qui orchestre l'export et
 * l'effacement dans les autres services. Le serveur réserve ces appels au super
 * administrateur et exige un second facteur pour l'effacement : l'écran ne fait
 * que les rendre accessibles.
 */
@Injectable({ providedIn: 'root' })
export class OffboardingService {

  private readonly endpoint = `${environment.apiBaseUrl}/api/v1/offboarding/tenants`;

  constructor(private readonly http: HttpClient) {}

  /** L'état de la fin de contrat ; 404 tant qu'aucune n'est engagée. */
  get(tenantId: string): Observable<OffboardingView> {
    return this.http.get<OffboardingView>(this.base(tenantId));
  }

  /** Gèle le client et lance la construction de l'archive. */
  startExport(tenantId: string): Observable<OffboardingView> {
    return this.http.post<OffboardingView>(`${this.base(tenantId)}/export`, null);
  }

  /** Fait le point avec les travaux de fond (archive, effacement) et produit le certificat. */
  sync(tenantId: string): Observable<OffboardingView> {
    return this.http.post<OffboardingView>(`${this.base(tenantId)}/sync`, null);
  }

  /** Un lien de téléchargement de l'archive, de courte durée. */
  exportLink(tenantId: string): Observable<OffboardingExportLink> {
    return this.http.get<OffboardingExportLink>(`${this.base(tenantId)}/export/link`);
  }

  /** L'effacement : le nom du client, retapé, confirme le geste. */
  purge(tenantId: string, tenantName: string): Observable<OffboardingView> {
    return this.http.post<OffboardingView>(`${this.base(tenantId)}/purge`, { tenantName });
  }

  /** Le certificat d'effacement signé, en PDF. */
  certificate(tenantId: string): Observable<Blob> {
    return this.http.get(`${this.base(tenantId)}/certificate`, { responseType: 'blob' });
  }

  private base(tenantId: string): string {
    return `${this.endpoint}/${encodeURIComponent(tenantId)}`;
  }
}
