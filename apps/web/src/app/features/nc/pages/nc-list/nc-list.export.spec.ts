import {
  colonnesDExtraction,
  enTetesDExtraction,
  nomDuFichier,
  valeursDExtraction
} from './nc-list.export';

/**
 * Les mots de l'extraction.
 *
 * <p>Ce qui compte ici : AUCUN LIBELLÉ NE MANQUE. Le serveur n'a pas de table
 * de traduction — il écrit en en-tête exactement ce qu'on lui envoie, et sort
 * le code brut quand le libellé manque. Un oubli dans ce fichier se lirait donc
 * « UNDER_ANALYSIS » dans un classeur remis à un client.
 */
describe('nc-list.export', () => {

  it('propose les DIX-SEPT colonnes de la liste blanche du serveur', () => {
    const codes = colonnesDExtraction().map(c => c.code);

    expect(codes).toEqual([
      'REFERENCE', 'TITLE', 'CUSTOMER', 'CATEGORY', 'SUBCATEGORY', 'SEVERITY',
      'STATUS', 'ORIGIN', 'PRODUCT', 'BATCH', 'REPORTER', 'DETECTED_AT',
      'CREATED_AT', 'DESCRIPTION', 'ROOT_CAUSE', 'RESOLVED_AT', 'CLOSED_AT'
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
    // Les colonnes longues restent decochees : elles rendent le classeur
    // illisible quand on ne les a pas demandees.
    expect(colonnes.find(c => c.code === 'DESCRIPTION')?.selected).toBeFalse();
    expect(colonnes.find(c => c.code === 'ROOT_CAUSE')?.selected).toBeFalse();
    // Le client, lui, est coche : c'est avec lui qu'on identifie une reclamation.
    expect(colonnes.find(c => c.code === 'CUSTOMER')?.selected).toBeTrue();
  });

  it('les en-tetes sont indexes par code, pour que le serveur les retrouve', () => {
    const entetes = enTetesDExtraction(colonnesDExtraction());

    expect(Object.keys(entetes).length).toBe(17);
    expect(entetes['REFERENCE']).toBeTruthy();
    expect(entetes['CLOSED_AT']).toBeTruthy();
  });

  it('TOUTES LES VALEURS CODEES ONT LEUR MOT : etats, gravites, categories, origines', () => {
    const valeurs = valeursDExtraction();
    const attendus = [
      'OPEN', 'UNDER_ANALYSIS', 'ACTION_DEFINED', 'RESOLVED', 'CLOSED', 'CANCELLED', 'REJECTED',
      'MINOR', 'MAJOR', 'CRITICAL',
      'PRODUCT', 'PROCESS', 'DOCUMENTATION', 'SUPPLIER', 'SAFETY', 'ENVIRONMENT', 'OTHER',
      'INTERNAL', 'EXTERNAL'
    ];

    for (const code of attendus) {
      expect(valeurs[code]).withContext(code).toBeTruthy();
      expect(valeurs[code]).withContext(code).not.toEqual(code);
    }
  });

  it('LES ETATS SONT AU FEMININ, comme sur la liste : ils qualifient une non-conformite', () => {
    const valeurs = valeursDExtraction();

    expect(valeurs['OPEN']).toBe('Ouverte');
    expect(valeurs['RESOLVED']).toBe('Résolue');
    expect(valeurs['CLOSED']).toBe('Clôturée');
  });

  it('le nom du fichier porte le jour, en ISO : deux extractions ne se confondent pas', () => {
    expect(nomDuFichier('reclamations', new Date('2026-12-03T22:00:00Z')))
      .toBe('reclamations-2026-12-03.xlsx');
  });
});
