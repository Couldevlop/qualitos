import { DiagramInput, DiagramKind, svgFor } from './procedure-svg';
import { ProcedureSection, ProcedureStatus, ProcedureView } from './procedures-ia.types';

/**
 * Lecture du document : libellés, tableaux affichés, texte brut et HTML pour
 * Word. Fonctions pures — la même lecture sert à l'écran, au presse-papiers et
 * aux tests.
 */

const T = (x: unknown): string => (x == null ? '' : String(x));

export function statusLabel(status: ProcedureStatus): string {
  switch (status) {
    case 'MODIF': return $localize`:@@procia.status.modif:Modification demandée`;
    case 'VALIDE': return $localize`:@@procia.status.valide:Validé · prêt pour signature`;
    case 'SIGNATURE': return $localize`:@@procia.status.signature:En signature`;
    case 'APPROUVE': return $localize`:@@procia.status.approuve:Approuvé`;
    default: return $localize`:@@procia.status.brouillon:Brouillon`;
  }
}

/** Classe de pastille du statut : orange au brouillon, vert approuvé, bleu entre les deux. */
export function statusBadgeClass(status: ProcedureStatus): string {
  return status === 'APPROUVE' ? 'v' : status === 'BROUILLON' ? '' : 'b';
}

export interface TableView {
  cols: string[];
  rows: string[][];
  /** Rang de la colonne « Criticité » calculée, -1 sans elle. */
  ci: number;
}

/**
 * Le tableau tel qu'on le lit : quand il porte une gravité et une probabilité,
 * une colonne « Criticité » (gravité × probabilité) s'insère après elles. Elle
 * n'est pas stockée — elle se recalcule, donc ne peut pas contredire ses termes.
 */
export function viewOf(s: ProcedureSection): TableView {
  const cols = [...(s.cols ?? [])];
  let rows = (s.rows ?? []).map(r => [...r]);
  let ci = -1;
  const g = cols.findIndex(c => /^(Gravit|Graved|Severity|Schweregrad)/i.test(c));
  const p = cols.findIndex(c => /^(Probab|Wahrscheinlich)/i.test(c));
  if (g > -1 && p > -1) {
    ci = Math.max(g, p) + 1;
    cols.splice(ci, 0, $localize`:@@procia.doc.criticality:Criticité`);
    rows = rows.map(r => {
      r.splice(ci, 0, String((Number(r[g]) || 1) * (Number(r[p]) || 1)));
      return r;
    });
  }
  return { cols, rows, ci };
}

/** Rang de la colonne stockée qui correspond à la colonne affichée `shown`. */
export function storedColumn(shown: number, ci: number): number {
  return ci > -1 && shown > ci ? shown - 1 : shown;
}

export function critClass(value: string): string {
  const v = Number(value);
  return 'c' + (v >= 15 ? 3 : v >= 8 ? 2 : 1);
}

export type DateFormatter = (iso: string) => string;

export function revisionRows(view: ProcedureView, fmtDate: DateFormatter): string[][] {
  return view.revisions.map(r => [r.version, r.date ? fmtDate(r.date) : '—', r.nature, r.auteur || '—']);
}

export function sigRows(view: ProcedureView, fmt: DateFormatter): string[][] {
  return view.signatories.map(s => {
    const fn = (s.pilot ? $localize`:@@procia.sig.pilot-prefix:Pilote · ` : '') + s.function.label
      + (s.required && !s.pilot ? $localize`:@@procia.sig.required-suffix: (obligatoire)`
        : s.pilot ? '' : $localize`:@@procia.sig.optional-suffix: (optionnel)`);
    const state = s.status === 'SIGNED' ? $localize`:@@procia.sig.state-signed:Signé`
      : s.status === 'REQUESTED' ? $localize`:@@procia.sig.state-pending:En attente`
        : $localize`:@@procia.sig.state-none:Non demandé`;
    const when = s.status === 'SIGNED' && s.signedAt
      ? fmt(s.signedAt) + ' · ' + T(s.hash).slice(0, 12) : '—';
    return [fn, s.displayName || '—', state, when];
  });
}

export function stepColumns(): string[] {
  return [
    $localize`:@@procia.doc.col-no:N°`,
    $localize`:@@procia.doc.col-activity:Activité`,
    $localize`:@@procia.doc.col-owner:Responsable`,
    $localize`:@@procia.doc.col-input:Entrée`,
    $localize`:@@procia.doc.col-output:Sortie`,
    $localize`:@@procia.doc.col-record:Enregistrement`
  ];
}

export function revisionColumns(): string[] {
  return [
    $localize`:@@procia.doc.col-version:Version`,
    $localize`:@@procia.doc.col-date:Date`,
    $localize`:@@procia.doc.col-nature:Nature de la modification`,
    $localize`:@@procia.doc.col-author:Auteur`
  ];
}

export function signatureColumns(): string[] {
  return [
    $localize`:@@procia.doc.col-function:Fonction`,
    $localize`:@@procia.doc.col-name:Nom`,
    $localize`:@@procia.doc.col-state:État`,
    $localize`:@@procia.doc.col-when:Date et empreinte`
  ];
}

export function diagramInput(view: ProcedureView): DiagramInput {
  return { titre: view.titre, pilot: view.criteria.pilotFunction.label, sections: view.sections };
}

export function diagramKindOf(s: ProcedureSection): DiagramKind | null {
  return s.type === 'steps' ? 'flow' : s.type === 'org' ? 'org' : s.type === 'turtle' ? 'turtle' : null;
}

/** Le texte brut du document (« Copier le texte »). */
export function toText(view: ProcedureView): string {
  const head = view.organisation + ' — ' + $localize`:@@procia.doc.procedure-prefix:Procédure : `
    + view.titre + ' (' + view.code + ', V' + view.version + ')';
  return [head, ...view.sections.map((s, i) => {
    const h = '\n' + (i + 1) + '. ' + s.titre.toUpperCase() + '\n';
    if (s.type === 'text') { return h + (s.paras ?? []).join('\n\n'); }
    if (s.type === 'list') { return h + (s.items ?? []).map(x => '- ' + x).join('\n'); }
    if (s.type === 'table') { return h + (s.rows ?? []).map(r => r.join(' | ')).join('\n'); }
    if (s.type === 'steps') {
      return h + (s.steps ?? []).map((x, k) => (k + 1) + '. ' + x.activite + ' (' + x.responsable + ') : ' + x.description)
        .join('\n');
    }
    return '';
  })].join('\n');
}

export type Block =
  | { t: 'title' | 'h' | 'h3' | 'p'; x: string; small?: boolean }
  | { t: 'ul'; items: string[] }
  | { t: 'table'; cols: string[]; rows: string[][] }
  | { t: 'img'; url: string; w: number; h: number };

export interface Png { url: string; w: number; h: number }
export type SvgRasterizer = (svg: string) => Promise<Png>;

/** Le document en blocs, dans l'ordre de la maquette (titre, cartouche, sections, empreinte). */
export async function buildBlocks(view: ProcedureView, raster: SvgRasterizer, fmt: DateFormatter,
                                  fmtDate: DateFormatter): Promise<Block[]> {
  const b: Block[] = [];
  const pil = view.signatories.find(s => s.pilot);
  const d = diagramInput(view);
  b.push({ t: 'title', x: $localize`:@@procia.doc.procedure-prefix:Procédure : ` + view.titre });
  b.push({
    t: 'table',
    cols: [
      $localize`:@@procia.doc.organisation:Organisation`, $localize`:@@procia.doc.code:Code`,
      $localize`:@@procia.doc.col-version:Version`, $localize`:@@procia.doc.status:Statut`,
      $localize`:@@procia.doc.application:Application`, $localize`:@@procia.doc.pilot:Pilote`,
      $localize`:@@procia.doc.redacteur:Rédacteur`
    ],
    rows: [[view.organisation, view.code, view.version, statusLabel(view.status), view.dateApplication,
      view.criteria.pilotFunction.label + (pil?.displayName ? ' — ' + pil.displayName : ''),
      view.criteria.redacteur?.displayName || '—']]
  });
  for (let i = 0; i < view.sections.length; i++) {
    const s = view.sections[i];
    const n = i + 1;
    b.push({ t: 'h', x: n + '. ' + s.titre });
    if (s.type === 'text') { (s.paras ?? []).forEach(x => b.push({ t: 'p', x })); }
    if (s.type === 'list') { b.push({ t: 'ul', items: s.items ?? [] }); }
    if (s.type === 'table') { const v = viewOf(s); b.push({ t: 'table', cols: v.cols, rows: v.rows }); }
    if (s.type === 'org' || s.type === 'turtle') {
      const svg = svgFor(s.type === 'org' ? 'org' : 'turtle', d);
      if (svg) { b.push({ t: 'img', ...(await raster(svg)) }); }
    }
    if (s.type === 'steps') {
      const steps = s.steps ?? [];
      if (s.declencheur) { b.push({ t: 'p', x: $localize`:@@procia.doc.trigger:Déclencheur : ` + s.declencheur }); }
      if (steps.length) { b.push({ t: 'img', ...(await raster(svgFor('flow', d))) }); }
      b.push({
        t: 'table', cols: stepColumns(),
        rows: steps.map((x, k) => [String(k + 1), x.activite, x.responsable, x.entree, x.sortie, x.enregistrement])
      });
      steps.forEach((x, k) => {
        b.push({ t: 'h3', x: n + '.' + (k + 1) + ' ' + x.activite + ' — ' + x.responsable });
        b.push({ t: 'p', x: x.description });
      });
    }
    if (s.type === 'hist') { b.push({ t: 'table', cols: revisionColumns(), rows: revisionRows(view, fmtDate) }); }
    if (s.type === 'sig') { b.push({ t: 'table', cols: signatureColumns(), rows: sigRows(view, fmt) }); }
  }
  b.push({ t: 'p', x: $localize`:@@procia.doc.hash-line:Empreinte SHA-256 du contenu : ` + view.contentHash, small: true });
  return b;
}

const X = (s: unknown): string => T(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  .replace(/"/g, '&quot;');

/** Le HTML collé dans Word : tableaux et schémas inclus (« Copier pour Word »). */
export function blocksToHtml(blocks: Block[]): string {
  return blocks.map(b => {
    switch (b.t) {
      case 'title': return '<h1 style="color:#0E2A4D">' + X(b.x) + '</h1>';
      case 'h': return '<h2 style="color:#1B5FB8">' + X(b.x) + '</h2>';
      case 'h3': return '<h3 style="color:#0E2A4D">' + X(b.x) + '</h3>';
      case 'p': return '<p>' + X(b.x) + '</p>';
      case 'ul': return '<ul>' + b.items.map(i => '<li>' + X(i) + '</li>').join('') + '</ul>';
      case 'img': return '<p><img src="' + X(b.url) + '" width="' + Math.min(640, b.w) + '"></p>';
      default:
        return '<table border="1" cellspacing="0" cellpadding="4" style="border-collapse:collapse;width:100%;font-size:10pt"><tr>'
          + b.cols.map(c => '<th style="background:#E7EEF8">' + X(c) + '</th>').join('') + '</tr>'
          + b.rows.map(r => '<tr>' + r.map(c => '<td>' + X(c) + '</td>').join('') + '</tr>').join('')
          + '</table><p></p>';
    }
  }).join('');
}

/** Rastérise un schéma SVG en PNG (x2) par un canevas du navigateur. */
export function svgToPng(svg: string, scale = 2): Promise<Png> {
  return new Promise((resolve, reject) => {
    const m = svg.match(/width="(\d+)" height="(\d+)"/);
    if (!m) { reject(new Error('svg')); return; }
    const w = Number(m[1]);
    const h = Number(m[2]);
    const img = new Image();
    img.onload = () => {
      const c = document.createElement('canvas');
      c.width = w * scale;
      c.height = h * scale;
      const ctx = c.getContext('2d');
      if (!ctx) { reject(new Error('canvas')); return; }
      ctx.fillStyle = '#fff';
      ctx.fillRect(0, 0, c.width, c.height);
      ctx.drawImage(img, 0, 0, c.width, c.height);
      resolve({ url: c.toDataURL('image/png'), w, h });
    };
    img.onerror = () => reject(new Error($localize`:@@procia.doc.raster-failed:Rendu d’un schéma impossible.`));
    img.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg);
  });
}
