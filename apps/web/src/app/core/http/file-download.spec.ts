import { HttpErrorResponse, HttpHeaders, HttpResponse } from '@angular/common/http';

import { filenameFromResponse, readableBlobError, saveBlobAs } from './file-download';

/**
 * Le nom du fichier téléchargé vient du serveur, pas du navigateur : codé en dur
 * côté écran, il garde l'ancien nom le jour où le serveur le change.
 */
describe('file-download', () => {

  function reponse(disposition: string | null): HttpResponse<Blob> {
    return new HttpResponse<Blob>({
      body: new Blob(['x']),
      headers: disposition === null
        ? new HttpHeaders()
        : new HttpHeaders({ 'Content-Disposition': disposition })
    });
  }

  describe('filenameFromResponse', () => {

    it('lit le nom entre guillemets', () => {
      expect(filenameFromResponse(reponse('attachment; filename="rapport.xlsx"')))
        .toBe('rapport.xlsx');
    });

    it('lit le nom sans guillemets', () => {
      expect(filenameFromResponse(reponse('attachment; filename=rapport.xlsx')))
        .toBe('rapport.xlsx');
    });

    // Un nom accentué voyage encodé : le rendre tel quel donnerait « rapport%20qualit%C3%A9 ».
    it('décode un nom encodé en UTF-8', () => {
      expect(filenameFromResponse(reponse("attachment; filename*=UTF-8''rapport%20qualit%C3%A9.xlsx")))
        .toBe('rapport qualité.xlsx');
    });

    it('rend null quand le serveur ne nomme rien', () => {
      expect(filenameFromResponse(reponse(null))).toBeNull();
      expect(filenameFromResponse(reponse('attachment'))).toBeNull();
    });
  });

  describe('saveBlobAs', () => {

    // L'URL temporaire retenue ferait fuir le contenu du fichier en mémoire
    // pour toute la durée de la session.
    it('libère l’URL temporaire aussitôt le clic déclenché', () => {
      const lien = document.createElement('a');
      spyOn(document, 'createElement').and.returnValue(lien);
      const clic = spyOn(lien, 'click');
      spyOn(URL, 'createObjectURL').and.returnValue('blob:faux');
      const liberee = spyOn(URL, 'revokeObjectURL');

      saveBlobAs(new Blob(['x']), 'rapport.xlsx');

      expect(lien.download).toBe('rapport.xlsx');
      expect(lien.href).toContain('blob:faux');
      expect(clic).toHaveBeenCalled();
      expect(liberee).toHaveBeenCalledWith('blob:faux');
    });
  });
});

/**
 * Le dé-emballage d'un refus reçu en Blob.
 *
 * <p>Ce qui compte ici : `userMessage` redevient LISIBLE. Sans ce passage, un
 * refus écrit pour l'utilisateur reste enfermé dans un Blob, et l'écran affiche
 * à sa place le message générique du code HTTP — un conseil faux.
 */
describe('readableBlobError', () => {

  function refusEnBlob(corps: string, status = 400, type = 'application/problem+json') {
    return new HttpErrorResponse({
      error: new Blob([corps], { type }), status, statusText: 'Bad Request',
      url: 'https://exemple/api/v1/nc/export.xlsx'
    });
  }

  it('REND userMessage LISIBLE : c est tout l objet de ce passage', (done) => {
    readableBlobError(refusEnBlob(JSON.stringify({
      userMessage: "Trop d'écarts à extraire.",
      reasons: ['Filtrez la liste.'],
      detail: 'SQL state 23505'
    }))).subscribe({
      next: () => done.fail('le refus devait remonter'),
      error: (err: HttpErrorResponse) => {
        expect(err.error.userMessage).toBe("Trop d'écarts à extraire.");
        expect(err.error.reasons).toEqual(['Filtrez la liste.']);
        done();
      }
    });
  });

  it('garde le code et l adresse : ce qui sert au journal', (done) => {
    readableBlobError(refusEnBlob('{"userMessage":"x"}', 409)).subscribe({
      error: (err: HttpErrorResponse) => {
        expect(err.status).toBe(409);
        expect(err.url).toContain('/export.xlsx');
        done();
      }
    });
  });

  it('UN CORPS QUI N EST PAS DU JSON NE FAIT PAS TOMBER L ECRAN', (done) => {
    readableBlobError(refusEnBlob('<html>passerelle</html>', 502, 'text/html')).subscribe({
      error: (err: HttpErrorResponse) => {
        expect(err.error).toBeNull();
        expect(err.status).toBe(502);
        done();
      }
    });
  });

  it('un refus qui n est PAS enveloppe passe tel quel, sans detour asynchrone', () => {
    const brut = new HttpErrorResponse({ error: { userMessage: 'déjà lisible' }, status: 400 });
    const recus: HttpErrorResponse[] = [];

    readableBlobError(brut).subscribe({ error: (err: HttpErrorResponse) => recus.push(err) });

    // Synchrone : aucun `await`, aucun `tick`. Un Blob, lui, se lit en asynchrone.
    expect(recus).toEqual([brut]);
  });

  it('un corps vide ne rend pas un message faux', (done) => {
    readableBlobError(refusEnBlob('', 500, 'text/plain')).subscribe({
      error: (err: HttpErrorResponse) => {
        expect(err.error).toBeNull();
        done();
      }
    });
  });
});
