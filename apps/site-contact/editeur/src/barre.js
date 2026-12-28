/* La barre d'outils et la barre du bas (image, tableau, compteur).
   Motif ARIA « toolbar » : une seule étape de tabulation, puis les flèches. */

import { COULEURS, FONDS, imageCourante } from './extensions.js';
import { icone } from './icones.js';

const MAC = /Mac|iPhone|iPad/.test(navigator.platform);
const touche = (raccourci) => (MAC ? raccourci.replace('Ctrl', '⌘').replace('Maj', '⇧') : raccourci);

function cree(balise, attributs = {}, ...enfants) {
  const element = document.createElement(balise);
  for (const [nom, valeur] of Object.entries(attributs)) element.setAttribute(nom, valeur);
  element.append(...enfants);
  return element;
}

/** Un bouton ; `etat(editor)` dit s'il est pressé, `possible(editor)` s'il est utilisable. */
function bouton(barre, { nom, dessin, texte, raccourci, action, etat, possible }) {
  const aide = raccourci ? `${nom} (${touche(raccourci)})` : nom;
  const element = cree('button', { type: 'button', class: 'outil', title: aide });
  if (texte) element.textContent = texte;
  else {
    element.setAttribute('aria-label', aide);
    element.append(icone(dessin));
  }
  // Le clic ne prend pas le curseur au texte : la sélection reste celle qu'on veut mettre en forme.
  element.addEventListener('mousedown', (evenement) => evenement.preventDefault());
  element.addEventListener('click', () => action(element));
  barre.suivis.push((editor) => {
    if (etat) element.setAttribute('aria-pressed', String(Boolean(etat(editor))));
    if (possible) element.disabled = !possible(editor);
  });
  return element;
}

const groupe = (nom, ...enfants) => cree('div', { class: 'groupe', role: 'group', 'aria-label': nom }, ...enfants);

/** Un bouton qui ouvre un choix de couleurs. */
function palette(barre, editor, { nom, dessin, marque, prefixe, valeurs, aucune }) {
  const menu = cree('div', { class: 'palette', role: 'menu', 'aria-label': nom });
  menu.hidden = true;
  const enveloppe = cree('div', { class: 'menu-couleur' });
  const ferme = (rendre) => {
    menu.hidden = true;
    ouvreur.setAttribute('aria-expanded', 'false');
    if (rendre) ouvreur.focus();
  };
  const ouvreur = bouton(barre, {
    nom, dessin,
    action: () => {
      if (!menu.hidden) return ferme(true);
      menu.hidden = false;
      ouvreur.setAttribute('aria-expanded', 'true');
      (menu.querySelector('[aria-checked="true"]') ?? menu.firstElementChild).focus();
    },
  });
  ouvreur.setAttribute('aria-haspopup', 'menu');
  ouvreur.setAttribute('aria-expanded', 'false');
  for (const [valeur, libelle] of [[null, aucune], ...Object.entries(valeurs)]) {
    const choix = cree('button', { type: 'button', role: 'menuitemradio', tabindex: '-1', class: 'nuance' },
      cree('span', { class: valeur ? `pastille ${prefixe}-${valeur}` : 'pastille', 'aria-hidden': 'true' }, 'A'), libelle);
    choix.addEventListener('click', () => {
      ferme(false);
      const suite = editor.chain().focus();
      (valeur ? suite.setMark(marque, { valeur }) : suite.unsetMark(marque)).run();
    });
    barre.suivis.push(() => {
      const active = editor.getAttributes(marque).valeur ?? null;
      choix.setAttribute('aria-checked', String(active === valeur));
    });
    menu.append(choix);
  }
  menu.addEventListener('keydown', (evenement) => {
    const choix = [...menu.children];
    const rang = choix.indexOf(document.activeElement);
    const cible = { ArrowDown: rang + 1, ArrowUp: rang - 1, Home: 0, End: choix.length - 1 }[evenement.key];
    if (cible !== undefined) choix.at(cible % choix.length).focus();
    else if (evenement.key === 'Escape') ferme(true);
    else if (evenement.key === 'Tab') return ferme(false);
    else return undefined;
    evenement.preventDefault();
    evenement.stopPropagation();
    return undefined;
  });
  enveloppe.addEventListener('focusout', (evenement) => {
    if (!enveloppe.contains(evenement.relatedTarget)) ferme(false);
  });
  enveloppe.append(ouvreur, menu);
  return enveloppe;
}

/** Une seule étape de tabulation pour toute la barre ; les flèches vont d'un outil à l'autre. */
function navigationAuxFleches(element) {
  const outils = () => [...element.querySelectorAll('select, .outil')].filter((o) => !o.disabled && o.offsetParent);
  const retient = (courant) => element.querySelectorAll('select, .outil')
    .forEach((o) => { o.tabIndex = o === courant ? 0 : -1; });
  retient(element.querySelector('select, .outil:not(:disabled)'));
  element.addEventListener('focusin', ({ target }) => {
    if (target.matches('select, .outil')) retient(target);
  });
  element.addEventListener('keydown', (evenement) => {
    const liste = outils();
    const rang = liste.indexOf(evenement.target);
    if (rang < 0) return;
    const cible = { ArrowRight: rang + 1, ArrowLeft: rang - 1, Home: 0, End: liste.length - 1 }[evenement.key];
    if (cible === undefined) return;
    evenement.preventDefault();
    liste.at(cible % liste.length).focus();
  });
  // Un outil qui vient de se désactiver ne doit pas garder la seule étape de tabulation.
  return () => {
    const courant = element.querySelector('[tabindex="0"]');
    if (!courant || courant.disabled) retient(outils()[0]);
  };
}

export function monteLaBarre(editor, { choisitUneImage, ouvreLeLien, pleinEcran, limite }) {
  const barre = { suivis: [] };
  const outil = (options) => bouton(barre, options);
  const commande = (nom, ...arguments_) => () => editor.chain().focus()[nom](...arguments_).run();
  const peut = (nom, ...arguments_) => () => editor.can()[nom](...arguments_);

  const style = cree('select', { 'aria-label': 'Style du paragraphe', title: 'Style du paragraphe' },
    ...['Paragraphe', 'Titre 1', 'Titre 2', 'Titre 3'].map((nom, rang) => cree('option', { value: rang }, nom)));
  style.addEventListener('change', () => {
    const suite = editor.chain().focus();
    (style.value === '0' ? suite.setParagraph() : suite.setHeading({ level: Number(style.value) + 1 })).run();
  });
  barre.suivis.push(() => {
    style.value = editor.isActive('heading') ? editor.getAttributes('heading').level - 1 : 0;
  });

  const marque = (nom, dessin, raccourci, type) => outil({
    nom, dessin, raccourci, action: commande('toggleMark', type), etat: () => editor.isActive(type),
  });
  const aligne = (nom, dessin, valeur) => outil({
    nom, dessin, action: commande('aligne', valeur),
    etat: () => (valeur ? editor.isActive({ alignement: valeur })
      : !['centre', 'droite', 'justifie'].some((a) => editor.isActive({ alignement: a }))),
  });

  const haut = cree('div', { class: 'barre', role: 'toolbar', 'aria-label': 'Mise en forme', 'aria-controls': 'texte-editeur' },
    groupe('Historique',
      outil({ nom: 'Annuler', dessin: 'annuler', raccourci: 'Ctrl+Z', action: commande('undo'), possible: peut('undo') }),
      outil({ nom: 'Rétablir', dessin: 'retablir', raccourci: 'Ctrl+Y', action: commande('redo'), possible: peut('redo') })),
    groupe('Style', style),
    groupe('Caractères',
      marque('Gras', 'gras', 'Ctrl+B', 'bold'), marque('Italique', 'italique', 'Ctrl+I', 'italic'),
      marque('Souligné', 'souligne', 'Ctrl+U', 'underline'), marque('Barré', 'barre', 'Ctrl+Maj+S', 'strike'),
      palette(barre, editor, { nom: 'Couleur du texte', dessin: 'couleur', marque: 'couleur', prefixe: 'couleur',
        valeurs: COULEURS, aucune: 'Couleur normale' }),
      palette(barre, editor, { nom: 'Surlignage', dessin: 'surlignage', marque: 'surlignage', prefixe: 'fond',
        valeurs: FONDS, aucune: 'Sans surlignage' })),
    groupe('Alignement',
      aligne('Aligner à gauche', 'gauche', null), aligne('Centrer', 'centre', 'centre'),
      aligne('Aligner à droite', 'droite', 'droite'), aligne('Justifier', 'justifie', 'justifie')),
    groupe('Listes',
      outil({ nom: 'Liste à puces', dessin: 'puces', raccourci: 'Ctrl+Maj+8', action: commande('toggleBulletList'),
        etat: () => editor.isActive('bulletList') }),
      outil({ nom: 'Liste numérotée', dessin: 'numeros', raccourci: 'Ctrl+Maj+7', action: commande('toggleOrderedList'),
        etat: () => editor.isActive('orderedList') }),
      outil({ nom: 'Diminuer le retrait', dessin: 'moins', action: commande('decale', -1), possible: peut('decale', -1) }),
      outil({ nom: 'Augmenter le retrait', dessin: 'plus', action: commande('decale', 1), possible: peut('decale', 1) })),
    groupe('Insertion',
      outil({ nom: 'Citation', dessin: 'citation', action: commande('toggleBlockquote'), etat: () => editor.isActive('blockquote') }),
      outil({ nom: 'Lien', dessin: 'lien', raccourci: 'Ctrl+K', action: ouvreLeLien, etat: () => editor.isActive('link') }),
      outil({ nom: 'Image', dessin: 'image', action: choisitUneImage }),
      outil({ nom: 'Tableau', dessin: 'tableau', action: commande('insertTable', { rows: 3, cols: 3, withHeaderRow: true }),
        possible: () => !editor.isActive('table') && !editor.isActive('imageArticle') }),
      outil({ nom: 'Ligne de séparation', dessin: 'filet', action: commande('setHorizontalRule'),
        possible: peut('setHorizontalRule') })),
    groupe('Affichage',
      outil({ nom: 'Plein écran', dessin: 'ecran', action: pleinEcran.bascule, etat: pleinEcran.actif })));

  // --- la barre du bas ---------------------------------------------------------

  const change = (attributs) => () => {
    const image = imageCourante(editor.state);
    editor.chain().focus().command(({ tr }) => {
      Object.entries(attributs).forEach(([nom, valeur]) => tr.setNodeAttribute(image.pos, nom, valeur));
      return true;
    }).setNodeSelection(image.pos).run();
  };
  const reglage = (nom, texte, attribut, valeur) => outil({
    nom, texte, action: change({ [attribut]: valeur }),
    etat: () => imageCourante(editor.state)?.node.attrs[attribut] === valeur,
  });
  const alt = cree('input', { type: 'text', id: 'image-alt', maxlength: '200', autocomplete: 'off',
    placeholder: 'Ce que montre l’image' });
  alt.addEventListener('input', () => {
    const image = imageCourante(editor.state);
    if (image) editor.view.dispatch(editor.state.tr.setNodeAttribute(image.pos, 'alt', alt.value));
  });
  // Entrée enverrait le formulaire : ici, elle revient au texte.
  alt.addEventListener('keydown', (evenement) => {
    if (evenement.key !== 'Enter') return;
    evenement.preventDefault();
    editor.commands.focus();
  });
  const pourImage = cree('div', { class: 'contexte', role: 'group', 'aria-label': 'Image' },
    cree('div', { class: 'contexte__champ' },
      cree('label', { for: 'image-alt' }, 'Texte de remplacement'), alt),
    groupe('Taille', reglage('Petite image', 'Petite', 'taille', 'petite'),
      reglage('Image moyenne', 'Moyenne', 'taille', 'moyenne'), reglage('Pleine largeur', 'Pleine largeur', 'taille', 'pleine')),
    groupe('Position', reglage('Image à gauche', 'Gauche', 'position', 'gauche'),
      reglage('Image au centre', 'Centre', 'position', 'centre'), reglage('Image à droite', 'Droite', 'position', 'droite')),
    outil({ nom: 'Enlever l’image', texte: 'Enlever', action: () => {
      const { pos } = imageCourante(editor.state);
      editor.chain().focus().setNodeSelection(pos).deleteSelection().run();
    } }));

  const table = (nom, texte, commande_) => outil({ nom, texte, action: commande(commande_), possible: peut(commande_) });
  const pourTableau = cree('div', { class: 'contexte', role: 'group', 'aria-label': 'Tableau' },
    groupe('Lignes', table('Ajouter une ligne au-dessus', 'Ligne au-dessus', 'addRowBefore'),
      table('Ajouter une ligne au-dessous', 'Ligne au-dessous', 'addRowAfter'),
      table('Supprimer la ligne', 'Supprimer la ligne', 'deleteRow')),
    groupe('Colonnes', table('Ajouter une colonne à gauche', 'Colonne à gauche', 'addColumnBefore'),
      table('Ajouter une colonne à droite', 'Colonne à droite', 'addColumnAfter'),
      table('Supprimer la colonne', 'Supprimer la colonne', 'deleteColumn')),
    groupe('Tableau', table('Première ligne en en-tête', 'En-tête', 'toggleHeaderRow'),
      table('Fusionner ou séparer les cellules', 'Fusionner / séparer', 'mergeOrSplit'),
      table('Supprimer le tableau', 'Supprimer le tableau', 'deleteTable')));

  const compteur = cree('p', { class: 'compteur' });
  const message = cree('p', { class: 'message', role: 'status' });
  const bas = cree('div', { class: 'editeur__bas' }, pourImage, pourTableau,
    cree('div', { class: 'editeur__etat' }, message, compteur));

  const nombre = new Intl.NumberFormat('fr-FR');
  barre.suivis.push(() => {
    const image = imageCourante(editor.state);
    pourImage.hidden = !image;
    pourTableau.hidden = Boolean(image) || !editor.isActive('table');
    if (image && document.activeElement !== alt) alt.value = image.node.attrs.alt;
    alt.setAttribute('aria-invalid', String(Boolean(image) && !alt.value.trim()));

    const texte = editor.state.doc.textBetween(0, editor.state.doc.content.size, ' ', ' ');
    const mots = texte.split(/\s+/).filter((mot) => /[\p{L}\p{N}]/u.test(mot)).length;
    const caracteres = editor.state.doc.textContent.length;
    compteur.textContent = `${nombre.format(mots)} mot${mots > 1 ? 's' : ''}`
      + (caracteres > limite * 0.9 ? ` · ${nombre.format(caracteres)} caractères sur ${nombre.format(limite)}` : '');
    compteur.classList.toggle('compteur--trop', caracteres > limite);
  });

  const replace = navigationAuxFleches(haut);
  const rafraichis = () => {
    barre.suivis.forEach((suivi) => suivi(editor));
    replace();
  };
  editor.on('transaction', rafraichis);
  rafraichis();
  return { haut, bas, rafraichis, dis: (texte) => { message.textContent = texte; } };
}
