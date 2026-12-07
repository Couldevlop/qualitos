import { ColumnChoice } from '../../../../shared/ui/column-picker/column-picker-dialog.component';
import { ncCategoryLabel, severityLabel } from '../../../../shared/ui/severity-label/severity-labels';
import { statusLabel } from '../../../../shared/ui/status-label/status-labels';
import { NcCategory, NcSeverity, NcStatus } from '../../nc.types';

/**
 * LES MOTS DE L'EXTRACTION, et le serveur n'en porte aucun.
 *
 * <p>L'application se lit en six langues, et ses traductions vivent ici, dans
 * les catalogues du front. Le serveur d'extraction n'a ni
 * `messages.properties` ni `MessageSource` : il écrit en en-tête exactement les
 * libellés qu'on lui envoie. C'est donc ce fichier qui décide de ce qu'on
 * relira dans le classeur.
 *
 * <p>À PART, et non dans le composant de la liste : les mots se lisent d'un
 * coup d'œil, et une colonne oubliée se voit. Les écarts fournisseurs ont
 * leurs propres colonnes, donc leur propre table — ce qu'ils partagent avec
 * celle-ci, c'est la fenêtre et le socle serveur, pas ces libellés.
 */

/** Les codes dont le classeur a besoin, et rien de plus. */
const STATUTS: NcStatus[] = [
  'OPEN', 'UNDER_ANALYSIS', 'ACTION_DEFINED', 'RESOLVED', 'CLOSED', 'CANCELLED', 'REJECTED'
];
const GRAVITES: NcSeverity[] = ['MINOR', 'MAJOR', 'CRITICAL'];
const CATEGORIES: NcCategory[] = [
  'PRODUCT', 'PROCESS', 'DOCUMENTATION', 'SUPPLIER', 'SAFETY', 'ENVIRONMENT', 'OTHER'
];

/**
 * Les dix-sept colonnes extractibles, dans l'ordre où le serveur les écrit.
 *
 * <p>Les codes sont ceux de sa liste blanche : un code inconnu fait refuser
 * TOUTE l'extraction, pour qu'un fichier amputé ne passe jamais pour complet.
 *
 * <p>Cochées par défaut : celles qu'on retrouve sur la liste, plus le lot — ce
 * qu'un client ou un auditeur vient chercher. Les colonnes longues
 * (description, cause racine) ne le sont pas : elles rendent le classeur
 * illisible quand on ne les a pas demandées.
 */
export function colonnesDExtraction(): ColumnChoice[] {
  return [
    { code: 'REFERENCE', label: $localize`:@@nc.export.col-reference:Référence`, selected: true },
    { code: 'TITLE', label: $localize`:@@nc.export.col-title:Titre`, selected: true },
    { code: 'CUSTOMER', label: $localize`:@@nc.export.col-customer:Client`, selected: true },
    { code: 'CATEGORY', label: $localize`:@@nc.export.col-category:Catégorie`, selected: true },
    { code: 'SUBCATEGORY', label: $localize`:@@nc.export.col-subcategory:Nature`, selected: true },
    { code: 'SEVERITY', label: $localize`:@@nc.export.col-severity:Gravité`, selected: true },
    { code: 'STATUS', label: $localize`:@@nc.export.col-status:Statut`, selected: true },
    { code: 'ORIGIN', label: $localize`:@@nc.export.col-origin:Origine`, selected: false },
    { code: 'PRODUCT', label: $localize`:@@nc.export.col-product:Produit`, selected: true },
    { code: 'BATCH', label: $localize`:@@nc.export.col-batch:Lot`, selected: true },
    { code: 'REPORTER', label: $localize`:@@nc.export.col-reporter:Détecté par`, selected: true },
    { code: 'DETECTED_AT', label: $localize`:@@nc.export.col-detected-at:Détecté le`, selected: true },
    { code: 'CREATED_AT', label: $localize`:@@nc.export.col-created-at:Créé le`, selected: false },
    { code: 'DESCRIPTION', label: $localize`:@@nc.export.col-description:Description`, selected: false },
    { code: 'ROOT_CAUSE', label: $localize`:@@nc.export.col-root-cause:Cause racine`, selected: false },
    { code: 'RESOLVED_AT', label: $localize`:@@nc.export.col-resolved-at:Résolu le`, selected: false },
    { code: 'CLOSED_AT', label: $localize`:@@nc.export.col-closed-at:Clos le`, selected: false }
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
 * <p>Repris des tables PARTAGÉES — celles des tuyaux `statusLabel`,
 * `severityLabel` et `ncCategoryLabel` — et non réécrit : le classeur doit dire
 * « Ouverte » là où l'écran dit « Ouverte ». Deux tables auraient fini par se
 * contredire, et c'est dans le fichier remis au client que ça se verrait.
 *
 * <p>Au FÉMININ pour les états, comme la liste : ils qualifient une
 * non-conformité.
 */
export function valeursDExtraction(): Record<string, string> {
  const valeurs: Record<string, string> = {};
  for (const statut of STATUTS) {
    valeurs[statut] = statusLabel(statut, 'f');
  }
  for (const gravite of GRAVITES) {
    valeurs[gravite] = severityLabel(gravite);
  }
  for (const categorie of CATEGORIES) {
    valeurs[categorie] = ncCategoryLabel(categorie);
  }
  // L'origine n'avait aucune table partagée : elle ne s'affichait qu'en titre
  // de page (« Non-conformités internes »), jamais comme valeur de cellule.
  valeurs['INTERNAL'] = $localize`:@@nc.origin.internal:Interne`;
  valeurs['EXTERNAL'] = $localize`:@@nc.origin.external:Externe`;
  return valeurs;
}

/**
 * Le nom du fichier : ce qu'on extrait, puis le jour où on l'a extrait.
 *
 * <p>La date EN ISO, et dans le nom : deux extractions du même registre à une
 * semaine d'écart ne doivent pas porter le même nom dans un dossier de
 * téléchargements.
 */
export function nomDuFichier(base: string, aujourdhui: Date = new Date()): string {
  const iso = aujourdhui.toISOString().slice(0, 10);
  return `${base}-${iso}.xlsx`;
}
