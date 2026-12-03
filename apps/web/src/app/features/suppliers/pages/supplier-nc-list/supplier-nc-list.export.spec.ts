import {
  colonnesDExtraction,
  enTetesDExtraction,
  nomDuFichier,
  valeursDExtraction
} from './supplier-nc-list.export';

/**
 * Les mots de l'extraction des écarts fournisseurs.
 *
 * <p>Ce qui compte ici : AUCUN LIBELLÉ NE MANQUE. Le serveur n'a pas de table
 * de traduction — il écrit en en-tête exactement ce qu'on lui envoie, et sort
 * le code brut quand le libellé manque. Un oubli se lirait donc « IN_REVIEW »
 * ou « YES » dans un classeur remis à un acheteur.
 */
describe('supplier-nc-list.export', () => {

  it('propose les SEIZE colonnes de la liste blanche du serveur', () => {
    expect(colonnesDExtraction().map(c => c.code)).toEqual([
      'REFERENCE', 'SUPPLIER_CODE', 'SUPPLIER_NAME', 'LOT', 'PART_NUMBER',
      'PART_QUANTITY', 'DESCRIPTION', 'SEVERITY', 'STATUS', 'DETECTED_ON',
      'RESOLVED_ON', 'RESOLUTION', 'EIGHT_D_REQUESTED', 'EIGHT_D_RECEIVED',
      'DOCUMENT_COUNT', 'CREATED_AT'
    ]);
  });

  it('CHAQUE COLONNE PORTE UN LIBELLE : sans lui, le serveur ecrirait son code', () => {
    for (const colonne of colonnesDExtraction()) {
      expect(colonne.label).withContext(colonne.code).toBeTruthy();
      expect(colonne.label).withContext(colonne.code).not.toEqual(colonne.code);
    }
  });

  it('ouvre sur un choix utile : ni tout, ni rien', () => {
    const colonnes = colonnesDExtraction();
    const cochees = colonnes.filter(c => c.selected);

    expect(cochees.length).toBeGreaterThan(0);
    expect(cochees.length).toBeLessThan(colonnes.length);
    // Les textes longs restent decoches : ils rendent le classeur illisible.
    expect(colonnes.find(c => c.code === 'DESCRIPTION')?.selected).toBeFalse();
    expect(colonnes.find(c => c.code === 'RESOLUTION')?.selected).toBeFalse();
    // Le 8D, lui, est coche : c'est l'ecart entre demande et recu qu'on relance.
    expect(colonnes.find(c => c.code === 'EIGHT_D_REQUESTED')?.selected).toBeTrue();
    expect(colonnes.find(c => c.code === 'EIGHT_D_RECEIVED')?.selected).toBeTrue();
  });

  it('les en-tetes sont indexes par code, pour que le serveur les retrouve', () => {
    const entetes = enTetesDExtraction(colonnesDExtraction());

    expect(Object.keys(entetes).length).toBe(16);
    expect(entetes['REFERENCE']).toBeTruthy();
    expect(entetes['EIGHT_D_RECEIVED']).toBeTruthy();
  });

  it('LES QUATRE ETATS D UN ECART FOURNISSEUR ont leur mot, IN_REVIEW comprise', () => {
    const valeurs = valeursDExtraction();

    for (const code of ['OPEN', 'IN_REVIEW', 'RESOLVED', 'REJECTED']) {
      expect(valeurs[code]).withContext(code).toBeTruthy();
      expect(valeurs[code]).withContext(code).not.toEqual(code);
    }
  });

  it('les gravites aussi', () => {
    const valeurs = valeursDExtraction();

    for (const code of ['MINOR', 'MAJOR', 'CRITICAL']) {
      expect(valeurs[code]).withContext(code).toBeTruthy();
      expect(valeurs[code]).withContext(code).not.toEqual(code);
    }
  });

  it('LES BOOLEENS DU 8D ONT LEUR MOT : le serveur ne connait que YES et NO', () => {
    const valeurs = valeursDExtraction();

    expect(valeurs['YES']).toBe('Oui');
    expect(valeurs['NO']).toBe('Non');
  });

  it('LES ETATS SONT AU FEMININ, comme sur la liste : ils qualifient une non-conformite', () => {
    const valeurs = valeursDExtraction();

    expect(valeurs['OPEN']).toBe('Ouverte');
    expect(valeurs['RESOLVED']).toBe('Résolue');
  });

  it('le nom du fichier porte le jour, en ISO', () => {
    expect(nomDuFichier('nc-fournisseurs', new Date('2026-12-03T22:00:00Z')))
      .toBe('nc-fournisseurs-2026-12-03.xlsx');
  });
});
