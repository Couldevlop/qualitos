/* Ce que l'éditeur sait écrire. Aucune extension n'émet de style en ligne : couleurs, tailles et
   alignements sont des classes, celles que le serveur admet (app/articles/texte_riche.py) et que
   dessine la feuille du site (apps/site/styles.css). */

import { Extension, Mark, Node } from '@tiptap/core';
import { Table, TableCell, TableHeader, TableRow } from '@tiptap/extension-table';
import { Placeholder } from '@tiptap/extensions';
import { NodeSelection, TextSelection } from '@tiptap/pm/state';
import StarterKit from '@tiptap/starter-kit';

const BLOCS = ['paragraph', 'heading'];
const RETRAIT_MAX = 3;

/** La fin de la classe `prefixe-…` si elle est dans `admises`, sinon null. */
function classe(element, prefixe, admises) {
  const trouvee = [...element.classList].find((c) => c.startsWith(`${prefixe}-`))?.slice(prefixe.length + 1);
  return admises.includes(trouvee) ? trouvee : null;
}

/** La règle du serveur : https://, ou un chemin du site. */
export function adresseAdmise(adresse) {
  if (/[\s\u0000-\u001f\u007f]/.test(adresse)) return false;
  return /^https:\/\/./.test(adresse) || /^\/(?![/\\])/.test(adresse);
}

const ALIGNEMENTS = { center: 'centre', right: 'droite', justify: 'justifie' };

/** Alignement et retrait des paragraphes et des titres. */
const Disposition = Extension.create({
  name: 'disposition',
  addGlobalAttributes() {
    return [{
      types: BLOCS,
      attributes: {
        alignement: {
          default: null,
          parseHTML: (el) => classe(el, 'aligne', Object.values(ALIGNEMENTS))
            ?? ALIGNEMENTS[el.getAttribute('align')] ?? null,
          renderHTML: ({ alignement }) => (alignement ? { class: `aligne-${alignement}` } : {}),
        },
        retrait: {
          default: 0,
          parseHTML: (el) => Number(classe(el, 'retrait', ['1', '2', '3'])),
          renderHTML: ({ retrait }) => (retrait ? { class: `retrait-${retrait}` } : {}),
        },
      },
    }];
  },
  addCommands() {
    return {
      aligne: (alignement) => ({ commands }) =>
        BLOCS.map((type) => commands.updateAttributes(type, { alignement })).some(Boolean),
      // Dans une liste, le retrait change de niveau ; ailleurs, il décale le bloc.
      decale: (sens) => ({ editor, commands, state, tr, dispatch }) => {
        if (editor.isActive('listItem')) {
          return sens > 0 ? commands.sinkListItem('listItem') : commands.liftListItem('listItem');
        }
        let change = false;
        state.doc.nodesBetween(state.selection.from, state.selection.to, (node, pos) => {
          if (!BLOCS.includes(node.type.name)) return;
          const retrait = Math.max(0, Math.min(RETRAIT_MAX, node.attrs.retrait + sens));
          if (retrait === node.attrs.retrait) return;
          change = true;
          if (dispatch) tr.setNodeAttribute(pos, 'retrait', retrait);
        });
        return change;
      },
    };
  },
});

/** Une marque dont la valeur est une classe connue : la couleur du texte, le surlignage. */
const marqueDeClasse = (name, balise, prefixe, valeurs) => Mark.create({
  name,
  addAttributes: () => ({
    valeur: {
      default: null,
      parseHTML: (el) => classe(el, prefixe, valeurs),
      renderHTML: ({ valeur }) => ({ class: `${prefixe}-${valeur}` }),
    },
  }),
  parseHTML: () => [{ tag: balise, getAttrs: (el) => (classe(el, prefixe, valeurs) ? null : false) }],
  renderHTML: ({ HTMLAttributes }) => [balise, HTMLAttributes, 0],
});

export const COULEURS = { marine: 'Marine', bleu: 'Bleu', orange: 'Orange foncé' };
export const FONDS = { orange: 'Orange clair', bleu: 'Bleu clair' };

const TAILLES = ['petite', 'moyenne', 'pleine'];
const POSITIONS = ['gauche', 'centre', 'droite'];

/** Une image et sa légende. `images.adresse` rend l'adresse à afficher, ou null si l'image n'est pas des nôtres. */
const ImageArticle = Node.create({
  name: 'imageArticle',
  group: 'block',
  content: 'text*',
  marks: '',
  draggable: true,
  isolating: true,
  addOptions: () => ({ images: null }),
  addAttributes() {
    const image = (el) => (el.localName === 'img' ? el : el.querySelector('img'));
    const parClasse = (prefixe, valeurs, defaut) => ({
      default: defaut,
      parseHTML: (el) => classe(el, prefixe, valeurs) ?? defaut,
      renderHTML: () => ({}),
    });
    return {
      src: {
        isRequired: true,
        parseHTML: (el) => this.options.images.adresse(image(el).getAttribute('src') || ''),
      },
      alt: { default: '', parseHTML: (el) => image(el).getAttribute('alt') || '' },
      taille: parClasse('taille', TAILLES, 'pleine'),
      position: parClasse('position', POSITIONS, 'centre'),
    };
  },
  parseHTML() {
    const nôtre = (img) => (img && this.options.images.adresse(img.getAttribute('src') || '') ? null : false);
    return [
      {
        tag: 'figure',
        getAttrs: (el) => nôtre(el.querySelector('img')),
        contentElement: (el) => el.querySelector('figcaption') ?? el.ownerDocument.createElement('figcaption'),
      },
      { tag: 'img', getAttrs: nôtre },
    ];
  },
  renderHTML({ node }) {
    const { src, alt, taille, position } = node.attrs;
    return ['figure', { class: `taille-${taille} position-${position}` }, ['img', { src, alt }], ['figcaption', 0]];
  },
  addKeyboardShortcuts() {
    return {
      // Une légende tient sur une ligne : Entrée en sort.
      Enter: () => {
        const { $from } = this.editor.state.selection;
        if ($from.parent.type !== this.type) return false;
        return this.editor.commands.command(({ tr, state, dispatch }) => {
          const apres = $from.after();
          if (dispatch) {
            tr.insert(apres, state.schema.nodes.paragraph.create());
            tr.setSelection(TextSelection.create(tr.doc, apres + 1)).scrollIntoView();
          }
          return true;
        });
      },
      // Au début de la légende, on désigne l'image ; une seconde fois l'efface.
      Backspace: () => {
        const { $from, empty } = this.editor.state.selection;
        if (!empty || $from.parent.type !== this.type || $from.parentOffset > 0) return false;
        return this.editor.commands.setNodeSelection($from.before());
      },
    };
  },
});

/** Le tableau du site : dans un cadre qui défile, sans largeur en ligne. */
const Tableau = Table.extend({
  renderHTML: () => ['table', ['tbody', 0]],
  addNodeView: () => () => {
    const dom = document.createElement('div');
    dom.className = 'tableau';
    const contentDOM = document.createElement('tbody');
    dom.appendChild(document.createElement('table')).append(contentDOM);
    return { dom, contentDOM };
  },
});

export function extensions(images) {
  return [
    StarterKit.configure({
      heading: { levels: [2, 3, 4] },
      code: false,
      codeBlock: false,
      link: {
        openOnClick: false,
        defaultProtocol: 'https',
        isAllowedUri: adresseAdmise,
        shouldAutoLink: adresseAdmise,
        HTMLAttributes: { target: null, rel: null },
      },
    }),
    Disposition,
    marqueDeClasse('couleur', 'span', 'couleur', Object.keys(COULEURS)),
    marqueDeClasse('surlignage', 'mark', 'fond', Object.keys(FONDS)),
    ImageArticle.configure({ images }),
    Tableau.configure({ resizable: false }),
    TableRow, TableHeader, TableCell,
    Placeholder.configure({
      includeChildren: true,
      showOnlyCurrent: false,
      placeholder: ({ node, editor }) => {
        if (node.type.name === 'imageArticle') return 'Légende (facultative)';
        return editor.isEmpty ? 'Écrivez ici, ou collez votre texte depuis Word…' : '';
      },
    }),
  ];
}

/** L'image désignée, qu'elle soit sélectionnée ou que le curseur soit dans sa légende. */
export function imageCourante({ selection }) {
  if (selection instanceof NodeSelection && selection.node.type.name === 'imageArticle') {
    return { node: selection.node, pos: selection.from };
  }
  const { $from } = selection;
  return $from.parent.type.name === 'imageArticle' ? { node: $from.parent, pos: $from.before() } : null;
}
