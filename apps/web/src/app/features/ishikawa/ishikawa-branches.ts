import {
  FishboneBranchInput,
  FishboneCauseInput
} from './components/ishikawa-fishbone/ishikawa-fishbone.layout';
import { CauseCategory, IshikawaCauseResponse, IshikawaDiagramResponse } from './ishikawa.types';

/** Une cause et ses sous-causes, à tous les niveaux. */
export interface CauseNode {
  cause: IshikawaCauseResponse;
  children: CauseNode[];
}

/** Une branche de l'arête : sa catégorie, son libellé, ses causes de premier niveau. */
export interface BranchView {
  category: CauseCategory;
  label: string;
  /** Causes sans parent uniquement ; les sous-causes pendent de `children`. */
  roots: CauseNode[];
}

/**
 * Les familles de causes, dans l'ordre conventionnel des M.
 *
 * <p>L'ordre est celui de la méthode, pas l'ordre alphabétique ni celui de la
 * base : un qualiticien lit une arête de poisson de haut en bas en s'attendant
 * à retrouver Méthodes, Main-d'œuvre, Machines, Matières, Mesures, Milieu.
 */
const FAMILLES: { value: CauseCategory; label: string }[] = [
  { value: 'METHODS',      label: 'Méthodes' },
  { value: 'MANPOWER',     label: 'Main-d\'œuvre' },
  { value: 'MACHINES',     label: 'Machines' },
  { value: 'MATERIALS',    label: 'Matières' },
  { value: 'MEASUREMENTS', label: 'Mesures' },
  { value: 'ENVIRONMENT',  label: 'Milieu' }
];

/**
 * Range les causes d'un diagramme par famille, et reconstitue l'arbre
 * parent → enfants de chaque branche.
 *
 * <p>Fonction pure, hors de tout composant : le détail du diagramme la consomme
 * pour sa liste et son dessin, et la fiche de la non-conformité pour le même
 * dessin, en lecture. Deux implémentations divergeraient sur l'ordre des
 * familles — et l'ordre est la méthode.
 */
export function buildBranchViews(diagram: IshikawaDiagramResponse): BranchView[] {
  const familles = [...FAMILLES];
  if (diagram.mode === 'SEVEN_M' || diagram.mode === 'EIGHT_M') {
    familles.push({ value: 'MANAGEMENT', label: 'Management' });
  }
  if (diagram.mode === 'EIGHT_M') {
    familles.push({ value: 'MONEY', label: 'Moyens financiers' });
  }
  const parEnfantsDe = new Map<string, IshikawaCauseResponse[]>();
  for (const cause of diagram.causes) {
    const cle = cause.parentId ?? '__root__';
    const deja = parEnfantsDe.get(cle);
    if (deja) {
      deja.push(cause);
    } else {
      parEnfantsDe.set(cle, [cause]);
    }
  }
  const noeud = (cause: IshikawaCauseResponse): CauseNode => ({
    cause,
    children: (parEnfantsDe.get(cause.id) ?? []).map(noeud)
  });
  return familles.map(famille => ({
    category: famille.value,
    label: famille.label,
    roots: (parEnfantsDe.get('__root__') ?? [])
      .filter(cause => cause.category === famille.value)
      .map(noeud)
  }));
}

/**
 * Aplatit l'arbre de causes en PARCOURS PREFIXE, chaque cause portant son rang.
 *
 * <p>Avant, cette fonction ne rendait que le premier niveau et, pour le reste,
 * un simple compte : le dessin affichait « +3 » sans que rien ne permette
 * d'ouvrir ces trois sous-causes. Elles n'étaient atteignables ni à la souris,
 * ni au clavier, ni au lecteur d'écran — l'équivalent textuel qui porte la
 * hiérarchie est `visually-hidden` et ne contient volontairement aucun élément
 * focusable. Le compteur annonçait donc une profondeur inaccessible, et le
 * 5 Pourquoi s'arrêtait au premier niveau (ADR 0157).
 *
 * <p>L'ordre est celui de la lecture : une parente, puis sa descendance, puis
 * la parente suivante. C'est lui qui place une sous-cause SOUS la sienne sur
 * l'oblique, et non en bas de la branche.
 */
export function toFishboneBranches(view: readonly BranchView[]): FishboneBranchInput[] {
  return view.map(branche => ({
    key: branche.category,
    label: branche.label,
    causes: branche.roots.flatMap(n => aplatir(n, 1))
  }));
}

/** Une cause et sa descendance, en profondeur d'abord, chacune avec son rang. */
function aplatir(node: CauseNode, depth: number): FishboneCauseInput[] {
  return [
    {
      id: node.cause.id,
      label: node.cause.label,
      depth,
      // Le score suit la cause jusqu'au dessin : depuis le retrait des cartes de
      // branche, l'arête est le seul endroit où on le lit.
      score: node.cause.rootCauseScore
    },
    ...node.children.flatMap(enfant => aplatir(enfant, depth + 1))
  ];
}

/** Nombre de sous-causes, tous niveaux confondus. */
export function countDescendants(node: CauseNode): number {
  return node.children.reduce((somme, enfant) => somme + 1 + countDescendants(enfant), 0);
}
