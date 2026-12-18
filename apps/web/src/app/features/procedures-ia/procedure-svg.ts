import { ProcedureSection } from './procedures-ia.types';

/**
 * Les trois schémas de la procédure — logigramme en couloirs, organigramme
 * fonctionnel, diagramme tortue — rendus en SVG à partir du contenu.
 *
 * <p>SÉCURITÉ : le SVG est ensuite inséré tel quel dans la page (le nettoyeur
 * d'Angular supprimerait le SVG). Tout texte venu du document — donc de l'IA ou
 * d'une saisie — passe par {@link esc} ; les seules valeurs non échappées sont
 * des nombres calculés ici. C'est la condition pour pouvoir contourner le
 * nettoyeur sans ouvrir d'injection.
 */

export interface DiagramInput {
  titre: string;
  /** Libellé de la fonction du pilote. */
  pilot: string;
  sections: ProcedureSection[];
}

export type DiagramKind = 'flow' | 'org' | 'turtle';

const T = (x: unknown): string => (x == null ? '' : String(x));

export function esc(s: unknown): string {
  return T(s).replace(/[&<>"']/g, c => (
    { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', '\'': '&#39;' } as Record<string, string>)[c]);
}

/** Coupe un texte en lignes de `n` caractères au plus, `m` lignes au plus (« … » au-delà). */
export function wrap(s: unknown, n: number, m: number): string[] {
  const words = T(s).split(/\s+/);
  const lines: string[] = [];
  let cur = '';
  words.forEach(w => {
    if ((cur + ' ' + w).trim().length > n && cur) {
      lines.push(cur);
      cur = w;
    } else {
      cur = (cur + ' ' + w).trim();
    }
  });
  if (cur) { lines.push(cur); }
  if (lines.length > m) {
    lines.length = m;
    lines[m - 1] = lines[m - 1].replace(/.{0,2}$/, '…');
  }
  return lines.length ? lines : [''];
}

function tx(lines: string[], x: number, y: number, sz = 11, fill = '#16202e', bold = false, anc = 'middle'): string {
  const lh = sz * 1.25;
  const y0 = y - (lines.length - 1) * lh / 2 + sz * 0.35;
  return '<text x="' + x + '" y="' + y0 + '" font-family="Arial,Helvetica,sans-serif" font-size="' + sz
    + '" fill="' + fill + '" text-anchor="' + anc + '"' + (bold ? ' font-weight="bold"' : '') + '>'
    + lines.map((l, i) => '<tspan x="' + x + '" dy="' + (i ? lh : 0) + '">' + esc(l) + '</tspan>').join('')
    + '</text>';
}

function svgHead(w: number, h: number): string {
  return '<svg xmlns="http://www.w3.org/2000/svg" width="' + w + '" height="' + h + '" viewBox="0 0 ' + w + ' ' + h
    + '"><defs><marker id="ar" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7"'
    + ' orient="auto-start-reverse"><path d="M0,0L10,5L0,10z" fill="#5D6978"/></marker></defs>'
    + '<rect width="' + w + '" height="' + h + '" fill="#fff"/>';
}

function pl(pts: number[][], arrow = true): string {
  return '<polyline points="' + pts.map(p => p.join(',')).join(' ')
    + '" fill="none" stroke="#5D6978" stroke-width="1.5"' + (arrow ? ' marker-end="url(#ar)"' : '') + '/>';
}

export function stepsSection(sections: ProcedureSection[]): ProcedureSection | undefined {
  return sections.find(s => s.type === 'steps');
}

export function turtleSection(sections: ProcedureSection[]): ProcedureSection | undefined {
  return sections.find(s => s.type === 'turtle');
}

export function indicatorsSection(sections: ProcedureSection[]): ProcedureSection | undefined {
  return sections.find(s => s.id === 'indicateurs')
    ?? sections.find(s => s.type === 'table' && /^Indicateur/i.test(T(s.cols?.[0])));
}

/**
 * Numéro (1..n) de l'étape où renvoie la réponse « non » d'une décision placée
 * au rang `rank` (1..n). Une cible absente, hors bornes ou égale à la décision
 * renvoie à l'étape précédente — comme la maquette.
 */
export function loopTarget(non: unknown, rank: number, n: number): number {
  let t = Math.round(Number(non));
  if (!(t >= 1 && t <= n) || t === rank) {
    t = Math.max(1, rank - 1);
  }
  return t;
}

interface FlowNode {
  x: number; y: number; w: number; h: number;
  k: 'e' | 'a' | 'd';
  lines: string[];
  non?: number;
}

export function flowSvg(d: DiagramInput): string {
  const e = stepsSection(d.sections);
  const st = e?.steps ?? [];
  if (!e || !st.length) { return ''; }
  const rs = st.map(x => x.responsable || '—');
  const lanes = [...new Set(rs)].slice(0, 7);
  const li = (r: string): number => { const i = lanes.indexOf(r); return i < 0 ? lanes.length - 1 : i; };
  const LW = 180, HH = 42, RH = 100, n = st.length, W = lanes.length * LW + 50, H = HH + (n + 2) * RH;
  const cx = (l: number): number => l * LW + LW / 2;
  const cy = (r: number): number => HH + r * RH + RH / 2;
  const tor = turtleSection(d.sections);
  const nodes: FlowNode[] = [{
    x: cx(li(rs[0])), y: cy(0), w: 130, h: 34, k: 'e',
    lines: wrap(e.declencheur || $localize`:@@procia.svg.trigger:Déclencheur`, 20, 2)
  }];
  st.forEach((s, i) => {
    const dec = s.type === 'decision';
    nodes.push({
      x: cx(li(rs[i])), y: cy(i + 1), w: dec ? 156 : 148, h: dec ? 78 : 54, k: dec ? 'd' : 'a',
      lines: wrap((i + 1) + '. ' + s.activite, dec ? 17 : 21, 3), non: s.non
    });
  });
  nodes.push({
    x: cx(li(rs[n - 1])), y: cy(n + 1), w: 130, h: 34, k: 'e',
    lines: wrap(tor?.sorties?.[0] || $localize`:@@procia.svg.end:Fin du processus`, 20, 2)
  });
  let o = svgHead(W, H);
  lanes.forEach((l, i) => {
    o += '<rect x="' + i * LW + '" y="0" width="' + LW + '" height="' + H + '" fill="' + (i % 2 ? '#fff' : '#F5F7FA')
      + '" stroke="#DBE1E9"/><rect x="' + i * LW + '" y="0" width="' + LW + '" height="' + HH + '" fill="#0E2A4D"/>'
      + tx(wrap(l, 24, 2), i * LW + LW / 2, HH / 2, 11, '#fff', true);
  });
  const yes = $localize`:@@procia.svg.yes:Oui`;
  const no = $localize`:@@procia.svg.no:Non`;
  for (let i = 0; i < nodes.length - 1; i++) {
    const a = nodes[i], b = nodes[i + 1], y1 = a.y + a.h / 2, y2 = b.y - b.h / 2;
    o += a.x === b.x ? pl([[a.x, y1], [b.x, y2]])
      : pl([[a.x, y1], [a.x, (y1 + y2) / 2], [b.x, (y1 + y2) / 2], [b.x, y2]]);
    if (a.k === 'd') { o += tx([yes], a.x + 16, y1 + 11, 10, '#13805B', true); }
  }
  let loops = 0;
  nodes.forEach((a, i) => {
    if (a.k !== 'd') { return; }
    const b = nodes[loopTarget(a.non, i, n)];
    const lx = W - 14 - 8 * loops++;
    o += pl([[a.x + a.w / 2, a.y], [lx, a.y], [lx, b.y], [b.x + b.w / 2, b.y]])
      + tx([no], a.x + a.w / 2 + 16, a.y - 7, 10, '#C0392B', true);
  });
  nodes.forEach(a => {
    if (a.k === 'e') {
      o += '<rect x="' + (a.x - a.w / 2) + '" y="' + (a.y - a.h / 2) + '" width="' + a.w + '" height="' + a.h
        + '" rx="17" fill="#0E2A4D"/>' + tx(a.lines, a.x, a.y, 10, '#fff', true);
    } else if (a.k === 'a') {
      o += '<rect x="' + (a.x - a.w / 2) + '" y="' + (a.y - a.h / 2) + '" width="' + a.w + '" height="' + a.h
        + '" rx="6" fill="#E7EEF8" stroke="#1B5FB8" stroke-width="1.5"/>' + tx(a.lines, a.x, a.y, 10.5);
    } else {
      o += '<polygon points="' + a.x + ',' + (a.y - a.h / 2) + ' ' + (a.x + a.w / 2) + ',' + a.y + ' ' + a.x + ','
        + (a.y + a.h / 2) + ' ' + (a.x - a.w / 2) + ',' + a.y + '" fill="#FDF0E0" stroke="#F08A1C" stroke-width="1.5"/>'
        + tx(a.lines, a.x, a.y, 10);
    }
  });
  return o + '</svg>';
}

export function orgSvg(d: DiagramInput): string {
  const e = stepsSection(d.sections);
  const p = d.pilot;
  const kids = [...new Set((e?.steps ?? []).map(s => s.responsable).filter(r => r && r !== p))].slice(0, 8);
  const bw = 150, g = 20, W = Math.max(kids.length, 2) * (bw + g) + g, H = 230, rx = W / 2;
  let o = svgHead(W, H) + '<rect x="' + (rx - 100) + '" y="20" width="200" height="58" rx="8" fill="#0E2A4D"/>'
    + tx([$localize`:@@procia.svg.pilot:Pilote du processus`], rx, 38, 10, '#F5A041', true)
    + tx(wrap(p, 26, 2), rx, 60, 12, '#fff', true);
  if (kids.length) {
    o += pl([[rx, 78], [rx, 120]], false);
    const xs = kids.map((_, i) => g + i * (bw + g) + bw / 2);
    o += '<polyline points="' + xs[0] + ',120 ' + xs[xs.length - 1] + ',120" fill="none" stroke="#5D6978" stroke-width="1.5"/>';
    kids.forEach((k, i) => {
      o += '<polyline points="' + xs[i] + ',120 ' + xs[i] + ',150" fill="none" stroke="#5D6978" stroke-width="1.5"/>'
        + '<rect x="' + (xs[i] - bw / 2) + '" y="150" width="' + bw + '" height="58" rx="8" fill="#E7EEF8"'
        + ' stroke="#1B5FB8" stroke-width="1.5"/>' + tx(wrap(k, 22, 3), xs[i], 179, 11, '#16202e', true);
    });
  }
  return o + '</svg>';
}

function box(x: number, y: number, w: number, h: number, title: string, items: string[], col: string): string {
  const mx = Math.max(1, Math.floor((h - 34) / 14));
  const ch = Math.floor((w - 24) / 5.6);
  const lines: string[] = [];
  items.forEach(it => wrap(it, ch, 2).forEach((l, k) => lines.push((k ? '  ' : '• ') + l)));
  if (lines.length > mx) {
    lines.length = mx;
    lines[mx - 1] = lines[mx - 1].replace(/.{0,2}$/, '…');
  }
  return '<rect x="' + x + '" y="' + y + '" width="' + w + '" height="' + h + '" rx="8" fill="#fff" stroke="' + col
    + '" stroke-width="1.5"/><path d="M' + x + ',' + (y + 26) + ' v-18 a8,8 0 0 1 8,-8 h' + (w - 16)
    + ' a8,8 0 0 1 8,8 v18z" fill="' + col + '"/>' + tx([title], x + w / 2, y + 13, 11, '#fff', true)
    + lines.map((l, i) => '<text x="' + (x + 12) + '" y="' + (y + 46 + i * 14)
      + '" font-family="Arial,Helvetica,sans-serif" font-size="10.5" fill="#16202e">' + esc(l) + '</text>').join('');
}

export function turtleSvg(d: DiagramInput): string {
  const t = turtleSection(d.sections);
  if (!t) { return ''; }
  const ind = (indicatorsSection(d.sections)?.rows ?? []).map(r => T(r[0]));
  return svgHead(760, 470)
    + box(10, 10, 240, 130, $localize`:@@procia.svg.resources:Ressources (avec quoi ?)`, t.ressources ?? [], '#1B5FB8')
    + box(260, 10, 240, 130, $localize`:@@procia.svg.methods:Méthodes et documents (comment ?)`, t.methodes ?? [], '#1B5FB8')
    + box(510, 10, 240, 130, $localize`:@@procia.svg.skills:Compétences (avec qui ?)`, t.competences ?? [], '#1B5FB8')
    + box(10, 160, 200, 150, $localize`:@@procia.svg.inputs:Entrées`, t.entrees ?? [], '#0E2A4D')
    + box(550, 160, 200, 150, $localize`:@@procia.svg.outputs:Sorties`, t.sorties ?? [], '#0E2A4D')
    + '<rect x="250" y="170" width="260" height="130" rx="60" fill="#FDF0E0" stroke="#F08A1C" stroke-width="2"/>'
    + tx([$localize`:@@procia.svg.process:PROCESSUS`], 380, 205, 10, '#B45F06', true)
    + tx(wrap(d.titre, 26, 3), 380, 245, 13, '#0E2A4D', true)
    + pl([[212, 235], [248, 235]]) + pl([[512, 235], [548, 235]])
    + box(10, 330, 740, 130, $localize`:@@procia.svg.indicators:Indicateurs de pilotage (quoi mesurer ?)`, ind, '#F08A1C')
    + '</svg>';
}

export function svgFor(kind: DiagramKind, d: DiagramInput): string {
  return kind === 'flow' ? flowSvg(d) : kind === 'org' ? orgSvg(d) : turtleSvg(d);
}
