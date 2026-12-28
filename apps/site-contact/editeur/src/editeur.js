/* L'éditeur visuel des articles. Il se pose sur le formulaire que le serveur a rendu : le champ
   de texte reste celui qu'on envoie, l'éditeur y recopie le HTML au moment de l'envoi. Jeton,
   version et refus restent donc l'affaire du serveur, qui assainit tout ce qu'il reçoit. */

import { Editor } from '@tiptap/core';
import { monteLaBarre } from './barre.js';
import { adresseAdmise, extensions } from './extensions.js';
import { prepareLeCollage } from './word.js';

const IDENTIFIANT = /\/([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})$/;
const TYPES = ['image/png', 'image/jpeg'];

const cadre = document.getElementById('editeur');
const formulaire = document.getElementById('redaction');
const champ = document.getElementById('texte');
const { racine } = cadre.dataset;
const IMAGES_MAX = Number(cadre.dataset.images);
const OCTETS_MAX = Number(cadre.dataset.octets);
let article = cadre.dataset.article;

// --- les images ------------------------------------------------------------------

const images = {
  /** L'adresse d'affichage d'une image de l'article, ou null si `src` désigne autre chose. */
  adresse(src) {
    let url;
    try {
      url = new URL(src, location.href);
    } catch {
      return null;
    }
    const trouve = IDENTIFIANT.exec(url.pathname);
    if (url.origin !== location.origin || !trouve) return null;
    return `${racine}/${article}/images/${trouve[1]}`;
  },
};

function compteLesImages(doc) {
  let nombre = 0;
  doc.descendants((node) => { nombre += node.type.name === 'imageArticle' ? 1 : 0; });
  return nombre;
}

/** Un article neuf n'a pas encore d'identifiant : l'image l'enregistre comme brouillon. */
async function creeLeBrouillon() {
  champ.value = editor.getHTML();
  const reponse = await fetch(formulaire.action, {
    method: 'POST', headers: { Accept: 'application/json' }, body: new URLSearchParams(new FormData(formulaire)),
  });
  if (reponse.status !== 201) {
    throw new Error(reponse.status === 422
      ? 'L’image demande d’abord d’enregistrer le brouillon, et la saisie est refusée : cliquez sur Enregistrer pour voir pourquoi.'
      : 'Le brouillon n’a pas pu être enregistré. Cliquez sur Enregistrer pour voir pourquoi.');
  }
  const cree = await reponse.json();
  article = cree.article;
  formulaire.action = `${racine}/${article}`;
  document.getElementById('apercu').formAction = `${formulaire.action}/apercu`;
  const version = Object.assign(document.createElement('input'), { type: 'hidden', name: 'version', value: cree.version });
  formulaire.prepend(version);
  history.replaceState(null, '', formulaire.action);
}

async function envoieUneImage(fichier) {
  if (!article) await creeLeBrouillon();
  const corps = new FormData();
  corps.append('csrf', formulaire.elements.csrf.value);
  corps.append('fichier', fichier);
  const reponse = await fetch(`${racine}/${article}/images`, { method: 'POST', body: corps });
  const contenu = await reponse.json().catch(() => ({}));
  if (!reponse.ok) throw new Error(contenu.message || `L’image n’a pas pu être envoyée (erreur ${reponse.status}).`);
  return contenu.adresse;
}

/** Envoie les images l'une après l'autre et les place à `position`, même si le texte change entre-temps. */
async function ajouteDesImages(fichiers, position = editor.state.selection.to) {
  let ou = position;
  const suis = ({ transaction }) => { ou = transaction.mapping.map(ou); };
  editor.on('transaction', suis);
  try {
    for (const fichier of fichiers) {
      if (!TYPES.includes(fichier.type)) throw new Error(`« ${fichier.name} » n’est pas une image PNG ou JPEG.`);
      if (fichier.size > OCTETS_MAX) throw new Error(`« ${fichier.name} » dépasse ${OCTETS_MAX / 1048576} Mio.`);
      if (compteLesImages(editor.state.doc) >= IMAGES_MAX) throw new Error(`Un article contient au plus ${IMAGES_MAX} images.`);
      barre.dis(`Envoi de « ${fichier.name} »…`);
      const src = await envoieUneImage(fichier);
      editor.chain().insertContentAt(ou, { type: 'imageArticle', attrs: { src } }).run();
      // On désigne l'image posée : ses réglages s'ouvrent, à commencer par son texte de remplacement.
      let posee = null;
      editor.state.doc.descendants((node, pos) => { if (node.attrs.src === src) posee = pos; });
      editor.chain().focus().setNodeSelection(posee).scrollIntoView().run();
      ou = posee + editor.state.doc.nodeAt(posee).nodeSize;
      barre.dis('Image ajoutée. Décrivez ce qu’elle montre dans « Texte de remplacement ».');
    }
  } catch (erreur) {
    barre.dis(erreur instanceof TypeError ? 'L’envoi a échoué : vérifiez la connexion, puis recommencez.' : erreur.message);
  } finally {
    editor.off('transaction', suis);
  }
}

const fichiersImages = (donnees) => [...(donnees?.files ?? [])].filter((f) => f.type.startsWith('image/'));

// --- le lien ---------------------------------------------------------------------

const boiteDuLien = document.createElement('dialog');
boiteDuLien.className = 'boite';
boiteDuLien.setAttribute('aria-labelledby', 'lien-titre');
boiteDuLien.innerHTML = `<form method="dialog"><h2 id="lien-titre">Lien</h2>
  <label for="lien-adresse">Adresse</label>
  <input id="lien-adresse" autocomplete="off" aria-describedby="lien-aide lien-erreur">
  <p class="aide" id="lien-aide">https://… ou un chemin de ce site, comme /devis.html</p>
  <p class="erreur" id="lien-erreur" role="alert"></p>
  <div class="boite__actions"><button value="valider">Valider</button>
  <button type="button" class="secondaire" id="lien-retirer">Retirer le lien</button>
  <button type="button" class="secondaire" id="lien-annuler">Annuler</button></div></form>`;
document.body.append(boiteDuLien);
const adresseDuLien = boiteDuLien.querySelector('#lien-adresse');
const erreurDuLien = boiteDuLien.querySelector('#lien-erreur');

function ouvreLeLien() {
  adresseDuLien.value = editor.getAttributes('link').href ?? '';
  erreurDuLien.textContent = '';
  boiteDuLien.querySelector('#lien-retirer').hidden = !editor.isActive('link');
  boiteDuLien.showModal();
  adresseDuLien.select();
}
function fermeLeLien() {
  boiteDuLien.close();
  editor.commands.focus();
}
boiteDuLien.querySelector('form').addEventListener('submit', (evenement) => {
  evenement.preventDefault();
  let href = adresseDuLien.value.trim();
  if (/^[\w-]+(\.[\w-]+)+([/?#]|$)/.test(href)) href = `https://${href}`;
  if (!adresseAdmise(href)) {
    erreurDuLien.textContent = 'L’adresse doit commencer par https:// ou par / pour une page du site.';
    adresseDuLien.focus();
    return;
  }
  const { empty } = editor.state.selection;
  const suite = editor.chain().focus();
  if (empty && !editor.isActive('link')) {
    suite.insertContent({ type: 'text', text: href, marks: [{ type: 'link', attrs: { href } }] }).run();
  } else {
    suite.extendMarkRange('link').setLink({ href }).run();
  }
  fermeLeLien();
});
boiteDuLien.querySelector('#lien-retirer').addEventListener('click', () => {
  editor.chain().extendMarkRange('link').unsetLink().run();
  fermeLeLien();
});
boiteDuLien.querySelector('#lien-annuler').addEventListener('click', fermeLeLien);

// --- plein écran -----------------------------------------------------------------

const pleinEcran = {
  actif: () => cadre.classList.contains('editeur--plein'),
  bascule() {
    const actif = cadre.classList.toggle('editeur--plein');
    document.documentElement.classList.toggle('sans-defilement', actif);
    // Ce qui est caché derrière ne doit pas recevoir le clavier.
    for (let element = cadre; element !== document.body; element = element.parentElement) {
      for (const voisin of element.parentElement.children) {
        if (voisin !== element && voisin !== boiteDuLien) voisin.inert = actif;
      }
    }
    barre.rafraichis();
  },
};

// --- l'éditeur -------------------------------------------------------------------

const feuille = document.createElement('div');
feuille.className = 'editeur__feuille';

const editor = new Editor({
  element: feuille,
  extensions: extensions(images),
  content: champ.value,
  injectCSS: false,
  editorProps: {
    attributes: {
      class: 'article__texte', id: 'texte-editeur', role: 'textbox', 'aria-multiline': 'true',
      'aria-labelledby': 'texte-titre', spellcheck: 'true',
    },
    handleClickOn(_vue, _position, node, positionDuNode, evenement) {
      if (node.type.name !== 'imageArticle' || evenement.target.localName !== 'img') return false;
      return editor.commands.setNodeSelection(positionDuNode);
    },
    handlePaste(_vue, evenement) {
      const donnees = evenement.clipboardData;
      const fichiers = fichiersImages(donnees);
      const page = new DOMParser().parseFromString(donnees.getData('text/html'), 'text/html');
      // Word et Excel joignent une image de ce qu'ils copient : s'il y a du texte, c'est lui qu'on veut.
      if (!fichiers.length || page.body.textContent.trim()) return false;
      ajouteDesImages(fichiers);
      return true;
    },
    handleDrop(vue, evenement, _tranche, deplace) {
      const fichiers = fichiersImages(evenement.dataTransfer);
      if (deplace || !fichiers.length) return false;
      evenement.preventDefault();
      ajouteDesImages(fichiers, vue.posAtCoords({ left: evenement.clientX, top: evenement.clientY })?.pos);
      return true;
    },
    transformPastedHTML(html) {
      const { html: propre, ecartees } = prepareLeCollage(html, (src) => images.adresse(src) !== null);
      if (ecartees) {
        barre.dis(`${ecartees} image${ecartees > 1 ? 's' : ''} du document collé à ajouter avec le bouton Image.`);
      }
      return propre;
    },
  },
});

const choix = Object.assign(document.createElement('input'), {
  type: 'file', accept: TYPES.join(','), multiple: true, hidden: true,
});
choix.addEventListener('change', () => {
  const fichiers = [...choix.files];
  choix.value = '';
  ajouteDesImages(fichiers);
});

const barre = monteLaBarre(editor, {
  ouvreLeLien, pleinEcran, choisitUneImage: () => choix.click(), limite: Number(cadre.dataset.caracteres),
});

const entete = document.createElement('div');
entete.className = 'editeur__haut';
entete.append(cadre.querySelector('.editeur__actions'), barre.haut);
cadre.prepend(entete, feuille, barre.bas);
cadre.append(choix);
cadre.classList.add('editeur--actif');
// Le libellé « Texte » désigne un champ désormais caché : cliqué, il mène à l'éditeur.
document.getElementById('texte-titre').addEventListener('click', () => editor.commands.focus());

document.addEventListener('keydown', (evenement) => {
  if (evenement.key === 'Escape' && pleinEcran.actif() && !boiteDuLien.open) pleinEcran.bascule();
  if (!(evenement.ctrlKey || evenement.metaKey) || evenement.altKey || evenement.shiftKey) return;
  const touche = evenement.key.toLowerCase();
  if (touche === 's') formulaire.requestSubmit(document.getElementById('enregistrer'));
  else if (touche === 'k' && cadre.contains(document.activeElement)) ouvreLeLien();
  else return;
  evenement.preventDefault();
});

// --- ne rien perdre ----------------------------------------------------------------

/* À l'envoi, la saisie est gardée dans l'onglet. Si la réponse n'est jamais venue du service
   (pare-feu, coupure, redémarrage), la page de l'article propose de la reprendre. */
const cle = (identifiant) => `qualitos.article.${identifiant || 'nouveau'}`;
const versionDeLaPage = () => formulaire.elements.version?.value ?? '';
let modifie = false;
let envoi = false;

function garde() {
  try {
    sessionStorage.setItem(cle(article), JSON.stringify({ version: versionDeLaPage(), texte: champ.value }));
  } catch { /* stockage refusé ou plein : l'envoi se fait quand même */ }
}

function proposeLaReprise() {
  let gardee = null;
  try {
    gardee = JSON.parse(sessionStorage.getItem(cle(article)));
    // Arrivé sur un article enregistré, le brouillon neuf qui l'a créé n'a plus rien à rendre.
    if (article) sessionStorage.removeItem(cle(''));
  } catch { /* rien à reprendre */ }
  if (!gardee || gardee.version !== versionDeLaPage() || gardee.texte === champ.value) return;
  const bandeau = document.createElement('div');
  bandeau.className = 'reprise';
  bandeau.setAttribute('role', 'alert');
  bandeau.innerHTML = '<p>Votre dernière saisie n’a pas été enregistrée.</p><button type="button">La reprendre</button>'
    + '<button type="button" class="secondaire">L’oublier</button>';
  const [reprendre, oublier] = bandeau.querySelectorAll('button');
  reprendre.addEventListener('click', () => {
    editor.chain().focus().setContent(gardee.texte, { emitUpdate: true }).run();
    bandeau.remove();
  });
  oublier.addEventListener('click', () => {
    sessionStorage.removeItem(cle(article));
    bandeau.remove();
    editor.commands.focus();
  });
  cadre.before(bandeau);
}
// La forme de référence est celle que l'éditeur écrit : la comparaison ne voit que de vraies différences.
champ.value = editor.getHTML();
proposeLaReprise();

editor.on('update', () => { modifie = true; });
formulaire.addEventListener('input', () => { modifie = true; });
formulaire.addEventListener('submit', ({ submitter }) => {
  champ.value = editor.getHTML();
  if (submitter?.id === 'apercu') return;
  garde();
  envoi = true;
});
window.addEventListener('beforeunload', (evenement) => {
  if (modifie && !envoi) evenement.preventDefault();
});
// Revenu en arrière après un envoi : la page est de nouveau en cours de saisie.
window.addEventListener('pageshow', () => { envoi = false; });

// Une image sans description empêche la publication : on y mène au lieu de laisser le serveur refuser.
formulaire.addEventListener('submit', (evenement) => {
  if (evenement.submitter?.value !== 'publier') return;
  let muette = null;
  editor.state.doc.descendants((node, pos) => {
    if (muette === null && node.type.name === 'imageArticle' && !node.attrs.alt.trim()) muette = pos;
  });
  if (muette === null) return;
  evenement.preventDefault();
  envoi = false;
  editor.chain().setNodeSelection(muette).scrollIntoView().run();
  barre.dis('Avant de publier, décrivez cette image dans « Texte de remplacement ».');
  document.getElementById('image-alt').focus();
});
