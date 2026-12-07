import { HttpClient, HttpErrorResponse, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, of, throwError } from 'rxjs';
import { catchError, delay, map } from 'rxjs/operators';

import { readableBlobError } from '../../core/http/file-download';
import { environment } from '../../../environments/environment';
import { ConnectivityService } from '../../core/offline/connectivity.service';
import { OfflineQueueService } from '../../core/offline/offline-queue.service';
import {
  CloseNcRequest,
  ConvertNcRequest,
  CreateNcRequest,
  EightDDiscipline,
  EightDReport,
  EscalateCapaNcRequest,
  NcCategory,
  NcExportRequest,
  NcOrigin,
  NcPage,
  NcPhoto,
  NcResponse,
  NcSeverity,
  NcStatistics,
  NcStatus,
  RejectNcRequest,
  ReopenNcRequest,
  ResolveNcRequest,
  SaveEightDRequest,
  SendBackNcRequest,
  NcSubcategory,
  NcSubcategoryCatalogue,
  StartAnalysisNcRequest,
  UpdateNcRequest,
  VisionAnalysis,
  SimilarNcRow,
  NcRecurrenceSummary
} from './nc.types';

export interface NcListFilters {
  /**
   * Un statut, ou PLUSIEURS : « ouvertes » en designe quatre.
   *
   * <p>L'ensemble est passe tel quel plutot que devine ici : un service qui
   * traduirait tout seul `OPEN` en quatre statuts cacherait a l'appelant ce
   * qu'il demande vraiment.
   */
  status?: NcStatus | readonly NcStatus[];
  severity?: NcSeverity;
  category?: NcCategory;
  /** La nature fine, par son code de catalogue. */
  subcategoryCode?: string;
  /** Interne, externe, ou absent pour les deux. */
  origin?: NcOrigin;
  /** NC d'un produit donné : sert l'onglet « NC liées » de sa fiche. */
  productId?: string;
  /**
   * La recherche par référence ou par intitulé, menée EN BASE.
   *
   * <p>L'écran filtrait la page déjà reçue : chercher une référence absente de la
   * page affichée ne rendait rien, alors que l'écart existait. Une recherche
   * qui dépend de la page où l'on se trouve n'est pas une recherche.
   */
  q?: string;
}

/**
 * Quelques natures d'écart pour la démonstration hors serveur (`useMockApi`).
 *
 * <p>Ce n'est PAS le catalogue : celui-ci vit côté serveur, où il est propre à
 * chaque client. Le recopier ici en entier créerait deux sources de vérité, et
 * c'est la copie du navigateur qui finirait par mentir.
 */
const MOCK_SUBCATEGORIES: NcSubcategory[] = [
  { code: 'PRD-DIM', category: 'PRODUCT', label: 'Cote ou tolérance hors spécification' },
  { code: 'PRD-ASP', category: 'PRODUCT', label: 'Aspect, finition ou état de surface' },
  { code: 'PRC-DER', category: 'PROCESS', label: 'Dérive de paramètre ou sortie des limites de contrôle' },
  { code: 'PRC-PRO', category: 'PROCESS', label: 'Procédure ou mode opératoire non respecté' },
  { code: 'DOC-MAN', category: 'DOCUMENTATION', label: 'Enregistrement ou preuve manquante' },
  { code: 'FOU-REC', category: 'SUPPLIER', label: 'Matière ou pièce réceptionnée non conforme' },
  { code: 'SEC-PRQ', category: 'SAFETY', label: "Presqu'accident ou situation dangereuse" },
  { code: 'ENV-DEC', category: 'ENVIRONMENT', label: 'Gestion ou tri des déchets non conforme' },
  { code: 'AUT-REC', category: 'OTHER', label: 'Réclamation client ou usager' }
];

@Injectable({ providedIn: 'root' })
export class NcService {

  private readonly endpoint = `${environment.apiBaseUrl}/api/v1/nc`;

  private readonly mockStore: NcResponse[] = this.seedMockNcs();

  constructor(
    private readonly http: HttpClient,
    private readonly connectivity: ConnectivityService,
    private readonly offlineQueue: OfflineQueueService
  ) {}

  /**
   * Le registre filtré, en classeur .xlsx.
   *
   * <p>EN POST, bien que ce soit une lecture : la demande porte les libellés de
   * dix-sept colonnes dans la langue de qui regarde, ce qui ne tient pas dans
   * une URL — et des libellés arabes ou japonais y seraient encodés caractère
   * par caractère.
   *
   * <p>LES MOTS PARTENT D'ICI. Le serveur n'a aucune chaîne de traduction : il
   * écrit en en-tête exactement les libellés qu'on lui donne. C'est ce qui rend
   * le classeur lisible dans les six langues de l'application sans qu'un seul
   * mot soit figé côté serveur.
   *
   * <p>Les filtres partent AUX MÊMES NOMS que sur la liste : le bouton est posé
   * au-dessus d'une liste filtrée et doit extraire celle-là.
   */
  exportNcsXlsx(demande: NcExportRequest, filters: NcListFilters = {}): Observable<HttpResponse<Blob>> {
    let params = new HttpParams();
    if (filters.status) {
      for (const statut of [filters.status].flat()) {
        params = params.append('status', statut);
      }
    }
    if (filters.severity) params = params.set('severity', filters.severity);
    if (filters.category) params = params.set('category', filters.category);
    if (filters.subcategoryCode) params = params.set('subcategoryCode', filters.subcategoryCode);
    if (filters.origin) params = params.set('origin', filters.origin);
    if (filters.productId) params = params.set('productId', filters.productId);
    if (filters.q?.trim()) params = params.set('q', filters.q.trim());
    return this.http.post(`${this.endpoint}/export.xlsx`, demande, {
      params, observe: 'response', responseType: 'blob'
    }).pipe(catchError(readableBlobError));
  }

  listNcs(page = 0, size = 50, filters: NcListFilters = {}): Observable<NcPage> {
    if (environment.useMockApi) {
      return of(this.mockPage(filters)).pipe(delay(150));
    }
    let params = new HttpParams().set('page', page).set('size', size);
    // Repete, et non joint par des virgules : `status=OPEN&status=RESOLVED`
    // est la forme que le serveur lie sans convention a partager.
    if (filters.status) {
      for (const statut of [filters.status].flat()) {
        params = params.append('status', statut);
      }
    }
    if (filters.severity) params = params.set('severity', filters.severity);
    if (filters.category) params = params.set('category', filters.category);
    if (filters.subcategoryCode) params = params.set('subcategoryCode', filters.subcategoryCode);
    if (filters.origin) params = params.set('origin', filters.origin);
    if (filters.productId) params = params.set('productId', filters.productId);
    if (filters.q?.trim()) params = params.set('q', filters.q.trim());
    return this.http.get<NcPage>(this.endpoint, { params });
  }

  /**
   * Le catalogue des natures d'écart du client, ou celui de la plateforme faute
   * de réglage. Lu par chaque formulaire de saisie.
   */
  subcategories(): Observable<NcSubcategoryCatalogue> {
    if (environment.useMockApi) {
      return of({ entries: MOCK_SUBCATEGORIES, defaults: true }).pipe(delay(80));
    }
    return this.http.get<NcSubcategoryCatalogue>(`${this.endpoint}/subcategories`);
  }

  /** Remplace le catalogue du client — réservé à l'administrateur du client. */
  replaceSubcategories(entries: NcSubcategory[]): Observable<NcSubcategoryCatalogue> {
    return this.http.put<NcSubcategoryCatalogue>(`${this.endpoint}/subcategories`, { entries });
  }

  /** Revient au catalogue de la plateforme. */
  resetSubcategories(): Observable<NcSubcategoryCatalogue> {
    return this.http.post<NcSubcategoryCatalogue>(`${this.endpoint}/subcategories/reset`, {});
  }

  /**
   * Dénombrements par statut pour les tuiles d'en-tête.
   *
   * <p>L'origine suit celle de la liste affichée : les tuiles surmontent un
   * tableau déjà filtré, et doivent compter le même périmètre que lui.
   */
  statistics(origin?: NcOrigin): Observable<NcStatistics> {
    const params = origin ? new HttpParams().set('origin', origin) : undefined;
    return this.http.get<NcStatistics>(`${this.endpoint}/statistics`, { params });
  }

  getNc(id: string): Observable<NcResponse> {
    if (environment.useMockApi) {
      const found = this.mockStore.find(n => n.id === id);
      return of(found ?? this.mockStore[0]).pipe(delay(120));
    }
    return this.http.get<NcResponse>(`${this.endpoint}/${id}`);
  }

  createNc(input: CreateNcRequest): Observable<NcResponse> {
    if (environment.useMockApi) {
      const now = new Date().toISOString();
      const nc: NcResponse = {
        id: 'nc-' + (this.mockStore.length + 1) + '-' + Math.random().toString(36).slice(2, 7),
        tenantId: 'demo-tenant',
        reference: 'NC-2026-' + String(1000 + this.mockStore.length + 1),
        title: input.title,
        description: input.description,
        category: input.category,
        subcategoryCode: input.subcategoryCode,
        severity: input.severity,
        status: 'OPEN',
        origin: input.origin ?? 'INTERNAL',
        detectedAt: input.detectedAt ?? now,
        zone: input.zone,
        geoLat: input.geoLat,
        geoLng: input.geoLng,
        photoUrls: input.photoUrls,
        reporterId: input.reporterId,
        teamMembers: input.teamMembers,
        createdAt: now,
        updatedAt: now
      };
      this.mockStore.unshift(nc);
      return of(nc).pipe(delay(200));
    }
    // Offline-first terrain (§4.3, §15.2-15.3) : une NC saisie en zone blanche
    // est mise en file et créée pour de vrai à la resynchronisation — réponse
    // optimiste en attendant. Les transitions de workflow restent online-only.
    if (!this.connectivity.isOnline()) {
      return this.enqueueCreate(input);
    }
    return this.http.post<NcResponse>(this.endpoint, input).pipe(
      catchError(err => this.isNetworkError(err) ? this.enqueueCreate(input) : throwError(() => err))
    );
  }

  updateNc(id: string, input: UpdateNcRequest): Observable<NcResponse> {
    if (environment.useMockApi) {
      const n = this.mockStore.find(x => x.id === id);
      if (n) {
        if (input.title !== undefined) n.title = input.title;
        if (input.description !== undefined) n.description = input.description;
        if (input.category !== undefined) n.category = input.category;
        if (input.subcategoryCode !== undefined) n.subcategoryCode = input.subcategoryCode || undefined;
        if (input.severity !== undefined) n.severity = input.severity;
        if (input.zone !== undefined) n.zone = input.zone;
        if (input.geoLat !== undefined) n.geoLat = input.geoLat;
        if (input.geoLng !== undefined) n.geoLng = input.geoLng;
        if (input.photoUrls !== undefined) n.photoUrls = input.photoUrls;
        n.updatedAt = new Date().toISOString();
        return of(n).pipe(delay(120));
      }
      return of(this.mockStore[0]).pipe(delay(120));
    }
    return this.http.put<NcResponse>(`${this.endpoint}/${id}`, input);
  }

  startAnalysis(id: string, input: StartAnalysisNcRequest = {}): Observable<NcResponse> {
    return this.transition(id, 'UNDER_ANALYSIS', 'start-analysis', input);
  }

  defineAction(id: string): Observable<NcResponse> {
    return this.transition(id, 'ACTION_DEFINED', 'define-action', {});
  }

  resolve(id: string, input: ResolveNcRequest): Observable<NcResponse> {
    if (environment.useMockApi) {
      const n = this.mockStore.find(x => x.id === id);
      const now = new Date().toISOString();
      if (n) {
        n.status = 'RESOLVED';
        if (input.resolutionNote) {
          n.resolutionNote = input.resolutionNote;
        }
        n.resolvedAt = now;
        n.updatedAt = now;
        return of(n).pipe(delay(120));
      }
      return of(this.mockStore[0]).pipe(delay(120));
    }
    return this.http.post<NcResponse>(`${this.endpoint}/${id}/resolve`, input);
  }

  close(id: string, input: CloseNcRequest): Observable<NcResponse> {
    if (environment.useMockApi) {
      const n = this.mockStore.find(x => x.id === id);
      const now = new Date().toISOString();
      if (n) {
        n.status = 'CLOSED';
        n.closedAt = now;
        n.updatedAt = now;
        n.pfmeaImpacted = input.pfmeaImpacted;
        n.controlPlanImpacted = input.controlPlanImpacted;
        return of(n).pipe(delay(120));
      }
      return of(this.mockStore[0]).pipe(delay(120));
    }
    return this.http.post<NcResponse>(`${this.endpoint}/${id}/close`, input);
  }

  cancel(id: string): Observable<NcResponse> {
    return this.transition(id, 'CANCELLED', 'cancel', {});
  }

  /**
   * Écarte une réclamation externe, motif à l'appui.
   *
   * <p>Le serveur refuse le geste sur un constat interne : l'écran ne propose
   * donc le bouton que sur l'externe, mais ce n'est pas lui qui tient la règle.
   */
  reject(id: string, input: RejectNcRequest): Observable<NcResponse> {
    return this.transition(id, 'REJECTED', 'reject', input);
  }

  /**
   * REPREND un écart refermé : retour à l'instruction, depuis son début.
   *
   * <p>Vers {@code OPEN} et non {@code ACTION_DEFINED} : un écart qui revient
   * est un écart dont la cause racine ou l'action a manqué, et reprendre à
   * l'étape d'après ferait sauter celle qui a failli. Le serveur tient la même
   * règle, et n'autorise la reprise que depuis les quatre états refermés.
   */
  reopen(id: string, input: ReopenNcRequest = {}): Observable<NcResponse> {
    return this.transition(id, 'OPEN', 'reopen', input);
  }

  /**
   * RENVOIE le traitement au pilote : la seconde réponse du second regard.
   *
   * <p>Vers {@code ACTION_DEFINED} et non {@code OPEN} : renvoyer dit que le
   * traitement n'est pas encore bon, pas que l'instruction est à refaire —
   * l'analyse de cause reste valable, et c'est l'état depuis lequel l'écart se
   * résout à nouveau. La reprise, elle, repart du début, et ne vaut que pour un
   * écart REFERMÉ. Le serveur tient les deux règles.
   */
  sendBack(id: string, input: SendBackNcRequest = {}): Observable<NcResponse> {
    return this.transition(id, 'ACTION_DEFINED', 'send-back', input);
  }

  escalateToCapa(id: string, input: EscalateCapaNcRequest): Observable<NcResponse> {
    if (environment.useMockApi) {
      const n = this.mockStore.find(x => x.id === id);
      const now = new Date().toISOString();
      if (n) {
        n.capaCaseId = 'capa-' + Math.random().toString(36).slice(2, 9);
        n.updatedAt = now;
        return of(n).pipe(delay(120));
      }
      return of(this.mockStore[0]).pipe(delay(120));
    }
    return this.http.post<NcResponse>(`${this.endpoint}/${id}/escalate-capa`, input);
  }

  /**
   * Ouvre, depuis l'ecart, le cycle PDCA ou le projet DMAIC qui le traitera
   * (CLAUDE.md 3.6).
   *
   * <p>Sans `method`, c'est la gravite qui decide, cote serveur : la regle est
   * tenue a un seul endroit, et l'ecran n'en garde qu'une copie pour l'annoncer
   * avant d'agir.
   *
   * <p>Pas de file hors-ligne ici, a la difference de la creation d'un ecart :
   * ouvrir un chantier d'amelioration n'est pas un geste de terrain, et la
   * reponse differee ne pourrait pas rendre l'identifiant du cycle vers lequel
   * l'ecran doit emmener l'utilisateur.
   */
  convert(id: string, input: ConvertNcRequest): Observable<NcResponse> {
    if (environment.useMockApi) {
      const n = this.mockStore.find(x => x.id === id);
      if (n) {
        const methode = input.method ?? (n.severity === 'CRITICAL' ? 'DMAIC' : 'PDCA');
        const cree = methode.toLowerCase() + '-' + Math.random().toString(36).slice(2, 9);
        if (methode === 'DMAIC') {
          n.dmaicProjectId = cree;
        } else {
          n.pdcaCycleId = cree;
        }
        n.updatedAt = new Date().toISOString();
        return of(n).pipe(delay(120));
      }
      return of(this.mockStore[0]).pipe(delay(120));
    }
    return this.http.post<NcResponse>(`${this.endpoint}/${id}/convert`, input);
  }

  // ---- photos (upload binaire, ONLINE-ONLY ce sprint) ------------------------
  // Contrairement à createNc, l'upload de fichiers ne bascule PAS en file
  // hors-ligne : un binaire ne se sérialise pas raisonnablement dans IndexedDB
  // de la file existante (voir docs/web-pwa-offline.md § limites). L'UI désactive
  // le bouton d'ajout hors-ligne ; l'erreur réseau est propagée telle quelle.

  /** Liste les photos d'une NC (URLs présignées ~15 min). */
  listPhotos(ncId: string): Observable<NcPhoto[]> {
    if (environment.useMockApi) {
      return of(this.mockPhotos(ncId)).pipe(delay(120));
    }
    return this.http.get<NcPhoto[]>(`${this.endpoint}/${ncId}/photos`);
  }

  /** Téléverse une photo (multipart, champ 'file'). 201 → métadonnées de la photo. */
  uploadPhoto(ncId: string, file: File): Observable<NcPhoto> {
    if (environment.useMockApi) {
      const now = new Date().toISOString();
      const photo: NcPhoto = {
        id: 'photo-' + Math.random().toString(36).slice(2, 9),
        url: URL.createObjectURL(file),
        contentType: file.type || 'application/octet-stream',
        sizeBytes: file.size,
        originalFilename: file.name,
        createdAt: now
      };
      this.mockPhotoStore(ncId).unshift(photo);
      return of(photo).pipe(delay(250));
    }
    const form = new FormData();
    form.append('file', file, file.name);
    return this.http.post<NcPhoto>(`${this.endpoint}/${ncId}/photos`, form);
  }

  // ---- analyse Vision 5S par IA (§3.2/§1.4, ONLINE-ONLY) ---------------------
  // Détection CV des non-conformités 5S sur photo. Contrat engine figé :
  // POST /api/v1/vision/5s/analyze, multipart champ 'image', JWT requis.
  // Pas de file offline : un binaire ne se sérialise pas dans la file existante
  // et l'inférence est serveur-only. L'UI désactive le bouton hors-ligne.

  /** Analyse une photo (multipart, champ 'image'). 200 → score 5S + findings. */
  analyzePhotoVision(file: File): Observable<VisionAnalysis> {
    if (environment.useMockApi) {
      return of(this.mockVision(file)).pipe(delay(450));
    }
    const form = new FormData();
    form.append('image', file, file.name);
    return this.http.post<VisionAnalysis>(
      `${environment.apiBaseUrl}/api/v1/vision/5s/analyze`, form);
  }

  /** Supprime une photo. 204 → void. */
  deletePhoto(ncId: string, photoId: string): Observable<void> {
    if (environment.useMockApi) {
      const store = this.mockPhotoStore(ncId);
      const idx = store.findIndex(p => p.id === photoId);
      if (idx >= 0) store.splice(idx, 1);
      return of(void 0).pipe(delay(120));
    }
    return this.http.delete<void>(`${this.endpoint}/${ncId}/photos/${photoId}`);
  }

  // ---- rapport 8D (§4.3 — extrait à la clôture) ------------------------------
  // Le rapport AGRÈGE : cinq disciplines sur huit sont relues des autres modules
  // par le serveur. L'écran n'en recompose aucune, il les affiche.

  /** Le rapport de la NC : agrégé tant qu'il est en brouillon, figé dès qu'il est émis. */
  getEightDReport(ncId: string): Observable<EightDReport> {
    if (environment.useMockApi) {
      return of(this.mockEightD(ncId)).pipe(delay(150));
    }
    return this.http.get<EightDReport>(`${this.endpoint}/${ncId}/8d`);
  }

  /** Renseigne D1, D3 et D8 — les trois disciplines sans source. */
  saveEightDReport(ncId: string, input: SaveEightDRequest): Observable<EightDReport> {
    if (environment.useMockApi) {
      const rapport = this.mockEightD(ncId);
      return of(this.mockEightDSaisi(rapport, input)).pipe(delay(150));
    }
    return this.http.put<EightDReport>(`${this.endpoint}/${ncId}/8d`, input);
  }

  /**
   * Émet le rapport : le serveur fige le contenu, signe son empreinte et l'ancre.
   *
   * <p>Geste à sens unique, refusé avant la clôture de la NC et refusé deux fois.
   * L'écran demande confirmation ; la règle, elle, est tenue par le serveur.
   */
  issueEightDReport(ncId: string): Observable<EightDReport> {
    if (environment.useMockApi) {
      const rapport = this.mockEightD(ncId);
      return of(this.mockEightDEmis(rapport)).pipe(delay(250));
    }
    return this.http.post<EightDReport>(`${this.endpoint}/${ncId}/8d/issue`, {});
  }

  /**
   * Télécharge le PDF signé du rapport émis.
   *
   * <p>`responseType: 'blob'` — sans lui, Angular lirait le PDF comme du JSON et
   * échouerait sur le premier octet. `observe: 'response'` pour lire
   * `Content-Disposition` : c'est le SERVEUR qui nomme le fichier, et le
   * refabriquer ici ferait diverger les deux noms à la première évolution.
   */
  downloadEightDPdf(ncId: string): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.endpoint}/${ncId}/8d/pdf`, {
      responseType: 'blob',
      observe: 'response'
    });
  }

  /**
   * Télécharge le rapport EN L'ÉTAT, sans l'émettre.
   *
   * <p>Le PDF n'existait qu'après l'émission, et l'émission exige l'écart clos
   * et un second facteur : il fallait sceller pour voir. Ce document-ci porte
   * la mention « brouillon », n'a pas de code de vérification, et ne prétend
   * pas faire foi. Une fois le rapport émis, le serveur remet le document
   * scellé : il n'y a plus de version de travail qui vaille.
   */
  downloadEightDDraftPdf(ncId: string): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.endpoint}/${ncId}/8d/draft-pdf`, {
      responseType: 'blob',
      observe: 'response'
    });
  }

  private transition(
    id: string,
    targetStatus: NcStatus,
    pathSegment: 'start-analysis' | 'define-action' | 'cancel' | 'reject' | 'reopen'
                 | 'send-back',
    body: unknown
  ): Observable<NcResponse> {
    if (environment.useMockApi) {
      const n = this.mockStore.find(x => x.id === id);
      if (n) {
        n.status = targetStatus;
        n.updatedAt = new Date().toISOString();
        if (targetStatus === 'OPEN') {
          // La REPRISE, en maquette comme en vrai : la date est posée dans tous
          // les cas, le motif seulement s'il a été écrit. Et rien de ce qui
          // avait refermé l'écart n'est effacé -- ce sont des faits datés.
          const corps = body as { reason?: string } | undefined;
          n.reopenedAt = n.updatedAt;
          n.reopenReason = corps?.reason?.trim() || undefined;
        }
        // LE RENVOI, en maquette comme en vrai. Reconnu au chemin et non au
        // statut visé : « définir l'action » mène au même état sans etre un
        // renvoi, et poser la date sur son passage inventerait un refus.
        if (pathSegment === 'send-back') {
          const corps = body as { message?: string } | undefined;
          n.sentBackAt = n.updatedAt;
          n.sentBackReason = corps?.message?.trim() || undefined;
        }
        if (targetStatus === 'REJECTED') {
          // Le motif doit apparaître même en maquette : un rejet sans raison
          // afficherait à l'écran ce que le serveur n'accepte pas.
          const corps = body as { reason?: string } | undefined;
          n.rejectionReason = corps?.reason;
          n.rejectedAt = n.updatedAt;
        }
        return of(n).pipe(delay(120));
      }
      return of(this.mockStore[0]).pipe(delay(120));
    }
    return this.http.post<NcResponse>(`${this.endpoint}/${id}/${pathSegment}`, body ?? {});
  }

  // ---- offline (file d'attente + réponse optimiste) ---------------------------

  private enqueueCreate(input: CreateNcRequest): Observable<NcResponse> {
    const now = new Date().toISOString();
    // Label NON-PII : catégorie + sévérité seulement, jamais le titre saisi.
    return this.offlineQueue
      .enqueue('POST', this.endpoint, input,
        `Création non-conformité — ${input.category} (${input.severity})`)
      .pipe(map(op => ({
        id: 'offline-' + op.id,
        reference: 'NC-EN-ATTENTE',
        title: input.title,
        description: input.description,
        category: input.category,
        severity: input.severity,
        status: 'OPEN' as NcStatus,
        // Même défaut que le serveur : la réponse optimiste ne doit pas afficher
        // une origine que l'enregistrement réel contredira.
        origin: input.origin ?? ('INTERNAL' as NcOrigin),
        detectedAt: input.detectedAt ?? now,
        zone: input.zone,
        geoLat: input.geoLat,
        geoLng: input.geoLng,
        photoUrls: input.photoUrls,
        reporterId: input.reporterId,
        // L'équipe part telle qu'elle a été nommée hors ligne : la fiche en
        // attente nomme déjà qui s'en occupe, et la synchronisation l'enregistre.
        teamMembers: input.teamMembers,
        createdAt: now,
        updatedAt: now,
        pendingSync: true
      })));
  }

  /** status 0 = la requête n'a pas atteint le serveur (coupure pendant l'envoi). */
  private isNetworkError(err: unknown): boolean {
    return err instanceof HttpErrorResponse && err.status === 0;
  }

  /** Mémoire de photos par NC (mock mode uniquement). */
  private readonly mockPhotoStores = new Map<string, NcPhoto[]>();

  private mockPhotoStore(ncId: string): NcPhoto[] {
    let store = this.mockPhotoStores.get(ncId);
    if (!store) { store = []; this.mockPhotoStores.set(ncId, store); }
    return store;
  }

  private mockPhotos(ncId: string): NcPhoto[] {
    return [...this.mockPhotoStore(ncId)];
  }

  /**
   * Analyse vision simulée DÉTERMINISTE : dérivée du nom + de la taille du
   * fichier, donc stable pour un même fichier (parité avec le hash réel).
   */
  private mockVision(file: File): VisionAnalysis {
    const seed = (file.name.length * 31 + file.size) % 100;
    const pin = (n: number): number => Math.max(0, Math.min(100, n));
    const score = {
      seiri: pin(58 + (seed % 40)),
      seiton: pin(62 + (seed % 33)),
      seiso: pin(70 + (seed % 25)),
      seiketsu: pin(66 + (seed % 30)),
      shitsuke: pin(74 + (seed % 22))
    };
    const overall = Math.round(
      (score.seiri + score.seiton + score.seiso + score.seiketsu + score.shitsuke) / 5);
    return {
      imageSha256: 'mock-' + (seed.toString(16)).padStart(2, '0') + '-' + file.size,
      width: 1280,
      height: 720,
      score: { ...score, overall },
      findings: [
        {
          pillar: 'SEIRI', description: 'Objets non identifiés dans la zone de passage.',
          severity: 'MEDIUM', confidence: 0.5 + (seed % 40) / 100, bbox: [120, 80, 240, 180]
        },
        {
          pillar: 'SEITON', description: 'Emplacement outil non matérialisé (étiquette absente).',
          severity: 'LOW', confidence: 0.4 + (seed % 30) / 100, bbox: [640, 300, 160, 120]
        },
        {
          pillar: 'SEISO', description: 'Trace de salissure au sol près du poste.',
          severity: 'HIGH', confidence: 0.6 + (seed % 25) / 100, bbox: null
        }
      ]
    };
  }

  private mockPage(filters: NcListFilters): NcPage {
    const filtered = this.mockStore.filter(n =>
      (!filters.status || [filters.status].flat().includes(n.status)) &&
      (!filters.severity || n.severity === filters.severity) &&
      (!filters.category || n.category === filters.category) &&
      (!filters.origin || n.origin === filters.origin) &&
      (!filters.productId || n.productId === filters.productId));
    return {
      content: filtered, totalElements: filtered.length, totalPages: 1,
      number: 0, size: filtered.length
    };
  }

  private seedMockNcs(): NcResponse[] {
    const now = new Date().toISOString();
    return [
      {
        id: 'nc-1', tenantId: 'demo-tenant', reference: 'NC-2026-1001',
        title: 'Étiquetage lot manquant — ligne 1',
        description: 'Palettes expédiées sans étiquette de traçabilité.',
        category: 'PROCESS', severity: 'MAJOR', status: 'OPEN', origin: 'INTERNAL',
        detectedAt: now, zone: 'Atelier conditionnement A',
        createdAt: now, updatedAt: now
      },
      {
        id: 'nc-2', tenantId: 'demo-tenant', reference: 'NC-2026-1002',
        title: 'Fuite hydraulique presse 4',
        description: 'Risque sécurité opérateur, zone glissante.',
        category: 'SAFETY', severity: 'CRITICAL', status: 'UNDER_ANALYSIS', origin: 'INTERNAL',
        detectedAt: now, zone: 'Atelier mécanique', geoLat: 48.8566, geoLng: 2.3522,
        rootCause: 'Joint d\'étanchéité usé.',
        createdAt: now, updatedAt: now
      },
      {
        id: 'nc-3', tenantId: 'demo-tenant', reference: 'NC-2026-1003',
        title: 'Certificat matière non conforme — fournisseur Acme',
        category: 'SUPPLIER', severity: 'MINOR', status: 'RESOLVED', origin: 'EXTERNAL',
        detectedAt: now, zone: 'Réception',
        resolutionNote: 'Lot retourné, certificat conforme reçu.', resolvedAt: now,
        createdAt: now, updatedAt: now
      }
    ];
  }

  // ---- maquette du rapport 8D ------------------------------------------------

  private readonly mockEightDStore = new Map<string, EightDReport>();

  /**
   * Un rapport de démonstration : trois disciplines à saisir, D2 servie par la NC,
   * et les autres sans source — ce qui est précisément le cas à montrer.
   */
  private mockEightD(ncId: string): EightDReport {
    const existant = this.mockEightDStore.get(ncId);
    if (existant) { return existant; }
    const nc = this.mockStore.find(x => x.id === ncId) ?? this.mockStore[0];
    const rapport: EightDReport = {
      ncId,
      ncReference: nc.reference,
      ncTitle: nc.title,
      status: 'DRAFT',
      issuable: nc.status === 'CLOSED',
      partial: true,
      missingCodes: ['D1', 'D3', 'D4', 'D5', 'D6', 'D7', 'D8'],
      team: null,
      containment: null,
      recognition: null,
      disciplines: [
        this.mockDiscipline('D1', 'Équipe', false, true, []),
        this.mockDiscipline('D2', 'Description du problème', true, false, [
          `Référence : ${nc.reference}`,
          `Intitulé : ${nc.title}`,
          `Gravité : ${nc.severity}`
        ]),
        this.mockDiscipline('D3', "Actions de sécurisation immédiates", false, true, []),
        this.mockDiscipline('D4', 'Cause racine', false, false, []),
        this.mockDiscipline('D5', 'Actions correctives retenues', false, false, []),
        this.mockDiscipline('D6', 'Mise en œuvre et preuves', false, false, []),
        this.mockDiscipline('D7', 'Prévention de la récurrence', false, false, []),
        this.mockDiscipline('D8', "Reconnaissance de l'équipe", false, true, [])
      ],
      seal: null
    };
    this.mockEightDStore.set(ncId, rapport);
    return rapport;
  }

  private mockDiscipline(
    code: string, title: string, sourced: boolean, editable: boolean, lines: string[]
  ): EightDDiscipline {
    return {
      code,
      title,
      sourced,
      // SERVIE, ELLE N'ANNONCE PLUS SA PROVENANCE : le serveur ne la met que
      // sur la discipline vide, où elle dit ce qui manque.
      sourceLabel: sourced ? '' : "Aucune source dans la plateforme — rien à agréger",
      lines,
      tables: [],
      // LE REPLI HORS LIGNE NE PORTE PAS DE FICHE : elle est assemblee par le
      // serveur depuis la fiche de l'ecart, et l'inventer ici ferait lire au
      // terrain des valeurs que personne n'a saisies.
      fields: [],
      editable
    };
  }

  private mockEightDSaisi(rapport: EightDReport, input: SaveEightDRequest): EightDReport {
    rapport.team = input.team?.trim() || null;
    rapport.containment = input.containment?.trim() || null;
    rapport.recognition = input.recognition?.trim() || null;
    const saisies: Record<string, string | null> = {
      D1: rapport.team, D3: rapport.containment, D8: rapport.recognition
    };
    rapport.disciplines = rapport.disciplines.map(d => {
      if (!(d.code in saisies)) { return d; }
      const texte = saisies[d.code];
      return {
        ...d,
        sourced: !!texte,
        lines: texte ? texte.split(/\r?\n/).filter(l => l.trim().length > 0) : [],
        // Servie, elle se tait sur sa provenance : même règle que le serveur.
        sourceLabel: texte ? '' : "Aucune source dans la plateforme — rien à agréger"
      };
    });
    rapport.missingCodes = rapport.disciplines.filter(d => !d.sourced).map(d => d.code);
    rapport.partial = rapport.missingCodes.length > 0;
    return rapport;
  }

  private mockEightDEmis(rapport: EightDReport): EightDReport {
    rapport.status = 'ISSUED';
    rapport.issuable = false;
    rapport.seal = {
      sha256Hex: 'f'.repeat(64),
      anchorTxRef: 'tx-maquette',
      verificationCode: 'MAQUETTE012345678901',
      issuedAt: new Date().toISOString(),
      issuedByName: 'Utilisateur de démonstration'
    };
    return rapport;
  }

  // ---------- Récidive déclarée à la saisie ----------

  /**
   * Les écarts antérieurs de MÊME catégorie, MÊME nature et MÊME produit.
   *
   * <p>Un classement incomplet ne donne RIEN sans appeler le serveur : l'écran
   * interroge à chaque choix du formulaire, et la question n'a de réponse
   * qu'une fois les trois critères posés. L'économie compte — c'est trois
   * appels évités sur quatre, à chaque saisie.
   *
   * <p>La GRAVITÉ n'entre pas dans la question, et c'est délibéré : un défaut
   * mineur qui revient en majeur reste le même défaut, et c'est le cas qu'il
   * importe le plus de montrer.
   */
  similarNcs(
    category: NcCategory | null | undefined,
    subcategoryCode: string | null | undefined,
    productId: string | null | undefined,
    excluded?: string
  ): Observable<SimilarNcRow[]> {
    if (!category || !subcategoryCode || !productId) {
      return of([]);
    }
    let params = new HttpParams()
      .set('category', category)
      .set('nature', subcategoryCode)
      .set('productId', productId);
    if (excluded) {
      params = params.set('excluded', excluded);
    }
    if (environment.useMockApi) {
      return of([]).pipe(delay(60));
    }
    return this.http.get<SimilarNcRow[]>(`${this.endpoint}/recurrence/similar`, { params });
  }

  /** Ce que la fenêtre de relecture montre d'un écart antérieur. */
  ncRecurrenceSummary(ncId: string): Observable<NcRecurrenceSummary> {
    return this.http.get<NcRecurrenceSummary>(`${this.endpoint}/recurrence/${ncId}/summary`);
  }

}
