import { ColumnChoice } from '../../../../shared/ui/column-picker/column-picker-dialog.component';
import { severityLabel } from '../../../../shared/ui/severity-label/severity-labels';
import { statusLabel } from '../../../../shared/ui/status-label/status-labels';
import { NonConformitySeverity, NonConformityStatus } from '../../suppliers.types';

/**
 * LES MOTS DE L'EXTRACTION, et le serveur n'en porte aucun.
 *
 * <p>Le serveur d'extraction n'a ni `messages.properties` ni `MessageSource` :
 * il écrit en en-tête exactement les libellés qu'on lui envoie, et traduit les
 * valeurs codées par la table qu'on lui donne. C'est donc ce fichier qui décide
 * de ce qu'on relira dans le classeur, dans les six langues de l'application.
 */

/** Les états d'un écart fournisseur — quatre, et non ceux d'un écart interne. */
const STATUTS: NonConformityStatus[] = ['OPEN', 'IN_REVIEW', 'RESOLVED', 'REJECTED'];
const GRAVITES: NonConformitySeverity[] = ['MINOR', 'MAJOR', 'CRITICAL'];

/**
 * Les seize colonnes extractibles, dans l'ordre où le serveur les écrit.
 *
 * <p>Les codes sont ceux de sa liste blanche : un code inconnu fait refuser
 * TOUTE l'extraction, pour qu'un fichier amputé ne passe jamais pour complet.
 *
 * <p>Cochées par défaut : ce qu'on retrouve sur la liste, plus le lot. La
 * description et la résolution ne le sont pas — ce sont des textes longs, qui
 * rendent le classeur illisible quand on ne les a pas demandés.
 */
export function colonnesDExtraction(): ColumnChoice[] {
  return [
    { code: 'REFERENCE', label: $localize`:@@suppliers.export.col-reference:Référence`, selected: true },
    { code: 'SUPPLIER_CODE', label: $localize`:@@suppliers.export.col-supplier-code:Code fournisseur`, selected: false },
    { code: 'SUPPLIER_NAME', label: $localize`:@@suppliers.export.col-supplier-name:Fournisseur`, selected: true },
    { code: 'LOT', label: $localize`:@@suppliers.export.col-lot:Lot`, selected: true },
    { code: 'PART_NUMBER', label: $localize`:@@suppliers.export.col-part-number:Référence pièce`, selected: true },
    { code: 'PART_QUANTITY', label: $localize`:@@suppliers.export.col-part-quantity:Quantité`, selected: true },
    { code: 'DESCRIPTION', label: $localize`:@@suppliers.export.col-description:Description`, selected: false },
    { code: 'SEVERITY', label: $localize`:@@suppliers.export.col-severity:Gravité`, selected: true },
    { code: 'STATUS', label: $localize`:@@suppliers.export.col-status:Statut`, selected: true },
    { code: 'DETECTED_ON', label: $localize`:@@suppliers.export.col-detected-on:Détecté le`, selected: true },
    { code: 'RESOLVED_ON', label: $localize`:@@suppliers.export.col-resolved-on:Résolu le`, selected: false },
    { code: 'RESOLUTION', label: $localize`:@@suppliers.export.col-resolution:Résolution`, selected: false },
    { code: 'EIGHT_D_REQUESTED', label: $localize`:@@suppliers.export.col-8d-requested:8D demandé`, selected: true },
    { code: 'EIGHT_D_RECEIVED', label: $localize`:@@suppliers.export.col-8d-received:8D reçu`, selected: true },
    { code: 'DOCUMENT_COUNT', label: $localize`:@@suppliers.export.col-document-count:Documents`, selected: false },
    { code: 'CREATED_AT', label: $localize`:@@suppliers.export.col-created-at:Créé le`, selected: false }
  ];
}

/** L'en-tête de chaque colonne, par son code : ce que le serveur écrira. */
export function enTetesDExtraction(colonnes: ColumnChoice[]): Record<string, string> {
  const entetes: Record<string, string> = {};
  for (const colonne of colonnes) {
    entetes[colonne.code] = colonne.label;
  }
  return entetes;
}

/**
 * Le libellé de chaque valeur codée.
 *
 * <p>Repris des tables PARTAGÉES — celles des tuyaux `statusLabel` et
 * `severityLabel`, que la liste utilise déjà — et non réécrit : le classeur
 * doit dire « Ouverte » là où l'écran dit « Ouverte ».
 *
 * <p>Les booléens du 8D voyagent en `YES` / `NO` : le serveur ne connaît pas le
 * mot « Oui », et ne doit pas le connaître.
 */
export function valeursDExtraction(): Record<string, string> {
  const valeurs: Record<string, string> = {};
  for (const statut of STATUTS) {
    valeurs[statut] = statusLabel(statut, 'f');
  }
  for (const gravite of GRAVITES) {
    valeurs[gravite] = severityLabel(gravite);
  }
  valeurs['YES'] = $localize`:@@common.yes:Oui`;
  valeurs['NO'] = $localize`:@@common.no:Non`;
  return valeurs;
}

/**
 * Le nom du fichier : ce qu'on extrait, puis le jour où on l'a extrait.
 *
 * <p>La date dans le nom : deux extractions du même registre à une semaine
 * d'écart ne doivent pas porter le même nom dans un dossier de téléchargements.
 */
export function nomDuFichier(base: string, aujourdhui: Date = new Date()): string {
  const iso = aujourdhui.toISOString().slice(0, 10);
  return `${base}-${iso}.xlsx`;
}
