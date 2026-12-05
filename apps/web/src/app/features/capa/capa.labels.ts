import { catalogLabel, catalogOptions } from '../../core/catalogs/catalog-overrides';
import { CapaActionType, CapaCriticity, CapaSourceType, CapaType } from './capa.types';

/**
 * Libellés des raisons d'ouverture d'un dossier CAPA.
 *
 * <p>Écrits ici une fois : le dialogue de création, la liste et la fiche
 * affichaient jusqu'ici la valeur brute de l'énumération (« CORRECTIVE »), ce
 * qui ne se traduit dans aucune langue et se lit mal partout.
 */
export const CAPA_TYPES: ReadonlyArray<{ value: CapaType; label: string }> = [
  { value: 'CONTAINMENT', label: $localize`:@@capa.type.containment:Confinement` },
  { value: 'CORRECTIVE',  label: $localize`:@@capa.type.corrective:Corrective` },
  { value: 'PREVENTIVE',  label: $localize`:@@capa.type.preventive:Préventive` }
];

/** Libellé lisible d'un type de dossier ; la valeur brute si elle est inconnue. */
export function capaTypeLabel(type: CapaType | string | undefined | null): string {
  if (!type) return '—';
  // Le mot du client passe devant (ADR 0111).
  return catalogLabel('capa-nature', type)
    ?? CAPA_TYPES.find(t => t.value === type)?.label
    ?? String(type);
}

/** Les natures proposées à l'ouverture d'un dossier, dans les mots du client. */
export function capaTypeOptions(): Array<{ value: CapaType; label: string }> {
  return catalogOptions('capa-nature', CAPA_TYPES);
}

/** Libellés des criticités ; la liste et la fiche affichaient « HIGH », « CRITICAL ». */
/**
 * Les natures d'action, dans l'ordre du déroulé réel d'un traitement :
 * on endigue, on corrige, puis on prévient.
 *
 * <p>Ici et non dans un composant : la fiche CAPA et le panneau lu depuis la
 * fiche d'un écart affichent la même nature, et deux listes divergeraient au
 * premier libellé retouché d'un seul côté.
 */
export const CAPA_ACTION_TYPES: ReadonlyArray<{ value: CapaActionType; label: string }> = [
  { value: 'CONTAINMENT', label: $localize`:@@capa.action-type.containment:Confinement` },
  { value: 'CORRECTIVE',  label: $localize`:@@capa.action-type.corrective:Corrective` },
  { value: 'PREVENTIVE',  label: $localize`:@@capa.action-type.preventive:Préventive` }
];

/** Libellé lisible d'une nature d'action, avec repli sur le code inconnu. */
export function actionTypeLabel(type: CapaActionType | string | undefined | null): string {
  if (!type) {
    return '';
  }
  return CAPA_ACTION_TYPES.find(t => t.value === type)?.label ?? String(type);
}

export const CAPA_CRITICITIES: ReadonlyArray<{ value: CapaCriticity; label: string }> = [
  { value: 'LOW',      label: $localize`:@@capa.open.criticity-low:Faible` },
  { value: 'MEDIUM',   label: $localize`:@@capa.open.criticity-medium:Moyenne` },
  { value: 'HIGH',     label: $localize`:@@capa.open.criticity-high:Élevée` },
  { value: 'CRITICAL', label: $localize`:@@capa.open.criticity-critical:Critique` }
];

/** Libellé lisible d'une criticité ; la valeur brute si elle est inconnue. */
export function capaCriticityLabel(criticity: CapaCriticity | string | undefined | null): string {
  if (!criticity) return '—';
  return CAPA_CRITICITIES.find(c => c.value === criticity)?.label ?? String(criticity);
}

/**
 * De quel registre se tire la référence de la source.
 *
 * <p>Une CAPA qui dit « Audit » sans dire LEQUEL ne se rattache à rien : la
 * référence tapée à la main se perd dès qu'elle est mal recopiée, et le dossier
 * devient orphelin de sa cause. Les sources qui désignent un objet de la
 * plateforme nomment donc ici le registre où la choisir, et la fenêtre de
 * création n'accepte plus qu'une référence existante.
 *
 * <p>`undefined` pour les sources qui ne désignent aucun objet — une détection
 * interne, une alerte IoT, « autre » : là, le texte libre est la seule réponse
 * honnête.
 */
export type CapaSourceRegister = 'nc-internal' | 'nc-external' | 'audit' | 'risk';

/**
 * Libellés des sources d'un dossier. La création libre depuis la liste n'en
 * propose qu'une partie (`manual`) : un dossier de carte de contrôle ou
 * d'anomalie ne s'ouvre que depuis son écran d'origine, qui le rattache.
 */
export const CAPA_SOURCES: ReadonlyArray<{
  value: CapaSourceType; label: string; manual: boolean; register?: CapaSourceRegister;
}> = [
  // « Non-conformité » tout court laissait croire que la source couvrait aussi
  // l'écart remonté par un client. Elle ne couvre que l'écart constaté en
  // interne : le dire lève l'ambiguïté sans changer le code de l'énumération,
  // qu'un dossier déjà ouvert porte toujours.
  { value: 'NON_CONFORMITY', label: $localize`:@@capa.source.non-conformity-internal:Non-conformité interne`, manual: true, register: 'nc-internal' },
  // Ouverte depuis une « NC externe » : le dossier affichait « Non-conformité
  // interne » sur l'écran même qui sert à répondre au client. Pas proposée à la
  // création libre : c'est l'escalade depuis la fiche de l'écart qui la pose,
  // et elle seule sait si l'écart vient du dehors.
  { value: 'EXTERNAL_NON_CONFORMITY', label: $localize`:@@capa.source.non-conformity-external:Non-conformité externe (réclamation client)`, manual: false },
  { value: 'AUDIT',          label: $localize`:@@capa.source.audit:Audit`, manual: true, register: 'audit' },
  { value: 'COMPLAINT',      label: $localize`:@@capa.source.complaint:Réclamation client`, manual: true, register: 'nc-external' },
  // PLUS PROPOSÉE À LA CRÉATION. « Détection interne » n'adosse le dossier à
  // AUCUN registre : la référence s'y tapait à la main, et un dossier ouvert
  // ainsi en citant « Int-NC-2026-0046 » restait orphelin — la fiche de l'écart
  // ne le trouvait pas (elle cherche par source ET référence), son rapport 8D
  // ne le voyait pas, et ses actions ne paraissaient dans aucune discipline.
  // Le libellé reste : les dossiers déjà ouverts sous cette source le portent.
  { value: 'INTERNAL',       label: $localize`:@@capa.source.internal:Détection interne`, manual: false },
  { value: 'IOT_ALERT',      label: $localize`:@@capa.source.iot-alert:Alerte IoT`, manual: true },
  { value: 'SPC_ALERT',      label: $localize`:@@capa.source.spc-alert:Carte de contrôle`, manual: false },
  { value: 'ANOMALY',        label: $localize`:@@capa.source.anomaly:Anomalie détectée`, manual: false },
  // Ouvrable depuis la liste : §6.1 traite le risque AVANT qu'il se réalise, et
  // obliger à passer par la fiche du registre privait d'un chemin légitime. Le
  // rattachement reste garanti, mais par la référence — choisie au registre.
  { value: 'RISK',           label: $localize`:@@capa.source.risk:Risque`, manual: true, register: 'risk' },
  // Ouverte depuis la revue « Objectifs vs KPI réels », et de là seulement : le
  // dossier se rattache à l'objectif dont l'indicateur a décroché, et c'est cet
  // écran-là qui sait lequel. Pas proposée à la création libre, faute d'un
  // registre où en choisir la référence.
  { value: 'QUALITY_OBJECTIVE', label: $localize`:@@capa.source.quality-objective:Objectif qualité`, manual: false },
  // Ouverte depuis la fiche de résolution d'un projet DMAIC, et de là
  // seulement : action de confinement ou action du plan d'amélioration. Ces
  // dossiers s'ouvraient sous « Détection interne », qui ne les rattache à
  // rien. Pas proposée à la création libre, faute d'un registre où en choisir
  // la référence — c'est la fiche du projet qui la pose.
  { value: 'DMAIC_PROJECT', label: $localize`:@@capa.source.dmaic-project:Projet DMAIC`, manual: false },
  { value: 'OTHER',          label: $localize`:@@capa.source.other:Autre`, manual: true }
];

/** Libellé lisible d'une source ; la valeur brute si elle est inconnue. */
export function capaSourceLabel(source: CapaSourceType | string | undefined | null): string {
  if (!source) return '—';
  return CAPA_SOURCES.find(s => s.value === source)?.label ?? String(source);
}

/**
 * Le registre où choisir la référence de cette source, s'il y en a un.
 *
 * <p>C'est la seule question que posent la fenêtre de création et ses tests :
 * faut-il une référence choisie, ou un texte libre ?
 */
export function capaSourceRegister(
  source: CapaSourceType | string | undefined | null
): CapaSourceRegister | undefined {
  if (!source) return undefined;
  return CAPA_SOURCES.find(s => s.value === source)?.register;
}

/**
 * Le nom du pilote d'un dossier — jamais un identifiant (ADR 0088).
 *
 * Ordre : le nom recopié à la désignation ; à défaut celui que l'annuaire
 * (ADR 0091) donne à ce compte, via `nameOf` ; sinon « — ».
 */
export function capaOwnerLabel(
  c: { ownerId?: string; ownerName?: string },
  nameOf: (accountId: string) => string | undefined
): string {
  if (c.ownerName && c.ownerName.trim()) return c.ownerName;
  return (c.ownerId ? nameOf(c.ownerId) : undefined) ?? '—';
}

/** Les comptes des pilotes dont le dossier n'a pas recopié le nom. */
export function unnamedOwners(cases: ReadonlyArray<{ ownerId?: string; ownerName?: string }>): string[] {
  return cases.filter(c => !!c.ownerId && !c.ownerName?.trim()).map(c => c.ownerId as string);
}

/**
 * La référence de source, RENDUE LISIBLE quand elle n'était pas faite pour
 * être lue.
 *
 * <p>Un dossier né d'un objectif qualité porte une référence composite —
 * `objective:<id>:<niveau>:<début>..<fin>` — dont le rôle est de RELIER le
 * dossier à l'objectif, pas de s'afficher. Elle se lisait pourtant telle
 * quelle sur la fiche : « Quality objective · objective:ec9170fd-d016-42f4-
 * a5f1-7c0730126be5:CRITICAL:2026-12-01T00:00:00Z ». Un identifiant technique
 * et un horodatage ISO, là où le lecteur cherche de quel écart il s'agit.
 *
 * <p>On n'en garde que ce qui se lit : le niveau atteint et la période. Le
 * titre de l'objectif n'est pas dans la clé — il est dans celui du dossier,
 * juste au-dessus. La clé elle-même ne bouge pas en base : c'est l'AFFICHAGE
 * qui change, et le lien reste.
 *
 * <p><b>La période est une FENÊTRE, pas un mois.</b> Celle d'un objectif
 * trimestriel dont le dernier relevé est de décembre court d'octobre à
 * décembre. N'afficher que son premier mois donnait à lire « période de
 * octobre 2026 » à qui venait de saisir décembre, et laissait chercher d'où
 * sortait ce mois-là. Une référence d'avant ce changement n'a qu'une date :
 * elle garde alors son mois seul, faute de savoir où la fenêtre s'arrête.
 *
 * <p>Le mois suit la LANGUE DE L'ÉCRAN, que l'appelant passe. Laissé à
 * `undefined`, `Intl` prend celle du navigateur : on lisait « period of
 * octobre 2026 » — une phrase anglaise et un mois français.
 *
 * <p>Toute autre référence — `Int-NC-2026-0007`, `AUD-2026-Q2`, `R-014` — est
 * déjà lisible et ressort telle quelle.
 */
export function capaSourceRefLabel(sourceRef: string | undefined | null,
                                   locale: string): string {
  if (!sourceRef) return '';
  if (!sourceRef.startsWith('objective:')) return sourceRef;

  // `objective`, id, niveau, puis la fenêtre — dont les horodatages portent
  // eux-mêmes des deux-points (2026-12-01T00:00:00Z) et qui ne se découpe donc
  // qu'en limitant le nombre de morceaux. Sans cette limite, l'heure se
  // retrouvait en cinquième champ.
  const morceaux = sourceRef.split(':');
  const niveau = morceaux[2];
  const [debut, fin] = morceaux.slice(3).join(':').split('..');

  const niveauLu = niveau === 'CRITICAL'
    ? $localize`:@@capa.source.objective-level-critical:niveau critique`
    : niveau === 'WARNING'
      ? $localize`:@@capa.source.objective-level-warning:niveau alerte`
      : niveau;

  const periode = periodeLue(debut, fin, locale);
  if (!periode) {
    // Sans période datée — l'objectif n'a pas encore été mesuré —, la référence
    // reste unique par son niveau, et c'est tout ce qu'on peut en dire.
    return niveauLu ?? sourceRef;
  }
  return $localize`:@@capa.source.objective-ref:${niveauLu}:level:, période ${periode}:period:`;
}

/**
 * La fenêtre en toutes lettres : « octobre 2026 », ou « octobre – décembre
 * 2026 » quand elle couvre plusieurs mois.
 *
 * <p>La fin est EXCLUSIVE — une fenêtre d'octobre à décembre se termine au
 * 1er janvier. Le dernier mois affiché est donc celui de la veille, sans quoi
 * un trimestre s'annoncerait sur quatre mois.
 *
 * <p>`formatRange` écrit la plage selon la langue, et n'y répète pas l'année
 * quand elle est la même. À défaut — un moteur qui ne l'a pas —, les deux mois
 * sont rendus l'un après l'autre : moins soigné, jamais faux.
 */
function periodeLue(debut: string, fin: string | undefined, locale: string): string | null {
  const depuis = debut ? new Date(debut) : null;
  if (!depuis || Number.isNaN(depuis.getTime())) return null;

  // EN UTC, parce que les bornes le sont : le serveur les pose au 1er du mois
  // a 00:00Z. Lues dans le fuseau du lecteur, le dernier instant d'un trimestre
  // — 31 decembre 23:59:59,999Z — bascule en janvier des qu'on est a l'est de
  // Greenwich, et le trimestre s'annoncait sur quatre mois.
  const format = new Intl.DateTimeFormat(locale,
    { year: 'numeric', month: 'long', timeZone: 'UTC' });
  const borne = fin ? new Date(fin) : null;
  if (!borne || Number.isNaN(borne.getTime())) return format.format(depuis);

  const dernier = new Date(borne.getTime() - 1);
  if (dernier <= depuis
      || (dernier.getFullYear() === depuis.getFullYear()
          && dernier.getMonth() === depuis.getMonth())) {
    return format.format(depuis);
  }
  return typeof format.formatRange === 'function'
    ? format.formatRange(depuis, dernier)
    : `${format.format(depuis)} – ${format.format(dernier)}`;
}
