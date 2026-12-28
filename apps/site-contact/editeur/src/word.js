/* Le collage depuis Word, un tableur ou une page web.
   L'éditeur ne connaît ni police, ni marge, ni style : ils tombent d'eux-mêmes. Reste ce que
   Word n'écrit pas comme du HTML ordinaire : ses listes sont des paragraphes qui portent leur
   puce en toutes lettres, et ses titres commencent au niveau du titre de la page. */

const LISTE = /mso-list:\s*l(\d+)\s+level(\d+)/i;

const estWord = (html) => /class="?Mso|xmlns:w=|mso-/i.test(html);

function deplie(element) {
  element.replaceWith(...element.childNodes);
}

/** Les déclarations d'un style en ligne, lues dans l'attribut : la politique de la page empêche de les appliquer. */
function style(element) {
  return Object.fromEntries((element.getAttribute('style') || '').split(';')
    .map((declaration) => declaration.split(':').map((partie) => partie.trim().toLowerCase())));
}

const ALIGNEMENTS = { center: 'centre', right: 'droite', justify: 'justifie' };

/** Gras, italique, souligné, barré et alignement écrits en style deviennent des balises et des classes. */
function traduisLesStyles(doc) {
  doc.querySelectorAll('[style]').forEach((element) => {
    const s = style(element);
    if (element.localName === 'b' && /^(normal|400)$/.test(s['font-weight'])) {
      deplie(element); // Google Docs enveloppe tout le contenu dans un faux gras.
      return;
    }
    if (ALIGNEMENTS[s['text-align']]) element.classList.add(`aligne-${ALIGNEMENTS[s['text-align']]}`);
    if (element.localName !== 'span') return;
    const trait = `${s['text-decoration']} ${s['text-decoration-line']}`;
    const balises = [
      /^(bold|bolder|[6-9]00)$/.test(s['font-weight']) && 'strong', s['font-style'] === 'italic' && 'em',
      trait.includes('underline') && !element.closest('a') && 'u', trait.includes('line-through') && 's',
    ].filter(Boolean);
    for (const balise of balises) {
      const enveloppe = doc.createElement(balise);
      enveloppe.append(...element.childNodes);
      element.append(enveloppe);
    }
  });
}

/** Les paragraphes de liste de Word, remis en `<ul>` et `<ol>` imbriqués. */
function refaisLesListes(doc) {
  const parents = new Set([...doc.querySelectorAll('p[style*="mso-list"]')].map((p) => p.parentNode));
  for (const parent of parents) {
    let pile = []; // du niveau le plus haut au plus profond
    for (const enfant of [...parent.childNodes]) {
      const repere = enfant.nodeName === 'P' && LISTE.exec(enfant.getAttribute('style') || '');
      if (!repere) {
        if (enfant.nodeType === 1 || enfant.textContent.trim()) pile = [];
        continue;
      }
      const [, liste, niveau] = repere;
      const marque = enfant.querySelector('[style*="mso-list:Ignore"], [style*="mso-list: Ignore"]');
      const puce = (marque ? marque.textContent : '').trim();
      marque?.remove();
      const balise = /^\(?([0-9]+|[a-z]{1,4})[.)]/i.test(puce) ? 'ol' : 'ul';

      while (pile.length && pile.at(-1).niveau > Number(niveau)) pile.pop();
      const voisine = pile.at(-1);
      if (voisine && voisine.niveau === Number(niveau) && (voisine.liste !== liste || voisine.noeud.localName !== balise)) {
        pile.pop();
      }
      if (!pile.length || pile.at(-1).niveau < Number(niveau)) {
        const noeud = doc.createElement(balise);
        const debut = parseInt(puce, 10);
        if (balise === 'ol' && debut > 1) noeud.setAttribute('start', debut);
        if (pile.length) pile.at(-1).noeud.lastElementChild.append(noeud);
        else parent.insertBefore(noeud, enfant);
        pile.push({ niveau: Number(niveau), liste, noeud });
      }
      const element = doc.createElement('li');
      const paragraphe = doc.createElement('p');
      paragraphe.append(...enfant.childNodes);
      element.append(paragraphe);
      pile.at(-1).noeud.append(element);
      enfant.remove();
    }
  }
}

/**
 * Prépare le HTML collé. Rend le HTML et le nombre d'images écartées : seules celles de
 * l'article (`estDeLArticle`) restent, les autres s'ajoutent avec le bouton Image.
 */
export function prepareLeCollage(html, estDeLArticle) {
  // Copié depuis l'éditeur lui-même : rien à traduire.
  if (html.includes('data-pm-slice')) return { html, ecartees: 0 };
  const word = estWord(html);
  const doc = new DOMParser().parseFromString(html, 'text/html');

  doc.querySelectorAll('script, style, title, meta, link, xml, svg').forEach((n) => n.remove());
  refaisLesListes(doc);
  doc.querySelectorAll('br[style*="page-break"]').forEach((n) => n.remove());
  traduisLesStyles(doc);
  doc.querySelectorAll('[style]').forEach((n) => n.removeAttribute('style'));

  let ecartees = 0;
  doc.querySelectorAll('img').forEach((image) => {
    if (estDeLArticle(image.getAttribute('src') || '')) return;
    ecartees += 1;
    image.remove();
  });

  if (word) {
    doc.querySelectorAll('p.MsoTitle').forEach((p) => {
      const titre = doc.createElement('h1');
      titre.append(...p.childNodes);
      p.replaceWith(titre);
    });
    // Word écrit un paragraphe vide pour espacer : la feuille du site s'en charge.
    doc.querySelectorAll('p').forEach((p) => {
      if (!p.textContent.trim() && !p.querySelector('img') && !p.closest('td, th')) p.remove();
    });
  }

  // Le titre de l'article est le seul <h1> de la page : les titres collés descendent d'un niveau.
  const decalage = word || doc.querySelector('h1') ? 1 : 0;
  doc.querySelectorAll('h1, h2, h3, h4, h5, h6').forEach((ancien) => {
    const niveau = Math.min(Number(ancien.localName[1]) + decalage, 4);
    const nouveau = doc.createElement(`h${niveau}`);
    for (const { name, value } of ancien.attributes) nouveau.setAttribute(name, value);
    nouveau.append(...ancien.childNodes);
    ancien.replaceWith(nouveau);
  });
  return { html: doc.body.innerHTML, ecartees };
}
