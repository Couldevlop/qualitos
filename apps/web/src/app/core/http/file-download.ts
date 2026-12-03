import { HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { Observable, from, throwError } from 'rxjs';
import { switchMap } from 'rxjs/operators';

/**
 * Enregistrer un fichier reçu du serveur, sous le nom que le serveur lui donne.
 *
 * <p>Ces deux gestes se réécrivaient dans chaque écran qui propose une
 * extraction, et le nom du fichier finissait par être codé en dur côté
 * navigateur : le jour où le serveur le change, le fichier téléchargé porte
 * l'ancien. C'est l'en-tête `Content-Disposition` qui fait foi.
 */

/** Le nom de fichier annoncé par le serveur, ou `null` s'il n'en annonce pas. */
export function filenameFromResponse(response: HttpResponse<unknown>): string | null {
  const header = response.headers.get('Content-Disposition');
  const match = header ? /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(header) : null;
  return match ? decodeURIComponent(match[1]) : null;
}

/**
 * Déclenche l'enregistrement d'un binaire.
 *
 * <p>L'URL temporaire est libérée aussitôt : la retenir ferait fuir le contenu
 * du fichier en mémoire pour toute la durée de la session.
 */
export function saveBlobAs(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

/**
 * RENDRE UN REFUS LISIBLE quand la réponse attendue est un binaire.
 *
 * <p>Avec `responseType: 'blob'`, Angular enveloppe AUSSI le corps d'erreur
 * dans un Blob : `err.error.userMessage` est alors invisible, et un refus
 * rédigé pour l'utilisateur — « Trop d'écarts à extraire, filtrez d'abord » —
 * s'afficherait « Champs invalides, vérifiez le formulaire », conseil faux
 * puisqu'il n'y a pas de formulaire.
 *
 * <p>Ici et non dans chaque service : ce piège est le même pour toute
 * extraction, et deux copies auraient fini par diverger sur ce qui se lit.
 *
 * @param err le refus reçu, corps enveloppé ou non
 * @returns le même refus, corps relu en JSON quand c'en est
 */
export function readableBlobError(err: HttpErrorResponse): Observable<never> {
  if (!(err.error instanceof Blob)) {
    return throwError(() => err);
  }
  return from(err.error.text()).pipe(switchMap(texte => {
    let corps: unknown = null;
    try {
      corps = JSON.parse(texte);
    } catch {
      // Un corps qui n'est pas du JSON n'a rien a dire a l'utilisateur :
      // `safeErrorMessage` retombera sur le message du code HTTP. Une
      // passerelle qui rend une page HTML passe par ici.
      corps = null;
    }
    return throwError(() => new HttpErrorResponse({
      error: corps,
      status: err.status,
      statusText: err.statusText,
      url: err.url ?? undefined
    }));
  }));
}
