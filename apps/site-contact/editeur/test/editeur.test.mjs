/* L'éditeur sans navigateur : ce qu'il écrit, ce qu'il refuse, ce qu'il fait d'un collage. */

import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';
import { JSDOM } from 'jsdom';

const { window } = new JSDOM('<!doctype html><html><body></body></html>', { url: 'https://site.test/' });
for (const nom of ['window', 'document', 'DOMParser', 'Node', 'Element', 'HTMLElement', 'MutationObserver', 'getComputedStyle']) {
  globalThis[nom] = nom === 'window' ? window : window[nom];
}

const { Editor } = await import('@tiptap/core');
const { adresseAdmise, extensions, imageCourante } = await import('../src/extensions.js');
const { prepareLeCollage } = await import('../src/word.js');

const images = { adresse: (src) => (src.startsWith('/articles/fichiers/') ? src : null) };
const editeur = (content = '') => new Editor({ extensions: extensions(images), content, injectCSS: false });
const rendu = (html) => editeur(html).getHTML();
const colle = (html) => prepareLeCollage(html, (src) => images.adresse(src) !== null);
const FIGURE = '<figure class="taille-petite position-gauche"><img src="/articles/fichiers/a" alt="Un schéma"><figcaption>Légende</figcaption></figure>';

test('ce que l’éditeur écrit se relit à l’identique', () => {
  for (const html of [
    '<h2 class="aligne-centre">Un</h2><h3 class="retrait-2">Deux</h3><h4>Trois</h4>',
    '<p class="aligne-justifie retrait-1"><strong>g</strong><em>i</em><u>s</u><s>b</s><br>suite</p>',
    '<p><span class="couleur-orange">c</span><mark class="fond-bleu">f</mark></p>',
    '<ul><li><p>un</p><ol start="3"><li><p>deux</p></li></ol></li></ul>',
    '<blockquote><p>cité</p></blockquote><hr>',
    '<p><a href="https://exemple.fr/a?b=1&amp;c=2">lien</a> <a href="/devis.html">ici</a></p>',
    FIGURE,
    '<table><tbody><tr><th colspan="2"><p>A</p></th></tr><tr><td><p>1</p></td><td><p>2</p></td></tr></tbody></table>',
  ]) assert.equal(rendu(html).replace(/<p><\/p>$/, ''), html);
});

test('ni style, ni script, ni classe inconnue, ni image étrangère', () => {
  const html = rendu('<p style="color:red" class="publier retrait-9" onclick="x">a<script>x</script></p>'
    + '<span class="couleur-verte">b</span><img src="https://ailleurs.fr/i.png"><figure><img src="x"></figure><svg></svg>');
  assert.equal(html, '<p>a</p><p>b</p>');
});

test('un lien est en https ou reste sur le site', () => {
  for (const bon of ['https://a.fr', '/devis.html']) assert.ok(adresseAdmise(bon), bon);
  for (const mauvais of ['javascript:alert(1)', 'http://a.fr', '//a.fr', '/\\a.fr', 'https://a b', 'https://', 'java\tscript:x', '']) {
    assert.ok(!adresseAdmise(mauvais), mauvais);
  }
  assert.equal(rendu('<p><a href="javascript:alert(1)">x</a></p>'), '<p>x</p>');
});

test('le retrait décale un paragraphe, sans dépasser ses bornes', () => {
  const e = editeur('<p>a</p>');
  for (let i = 0; i < 5; i += 1) e.commands.decale(1);
  assert.equal(e.getHTML(), '<p class="retrait-3">a</p>');
  assert.equal(e.can().decale(1), false);
  for (let i = 0; i < 3; i += 1) e.commands.decale(-1);
  assert.equal(e.getHTML(), '<p>a</p>');
});

test('le retrait change le niveau dans une liste', () => {
  const e = editeur('<ul><li><p>un</p></li><li><p>deux</p></li></ul>');
  e.commands.setTextSelection(9);
  e.commands.decale(1);
  assert.match(e.getHTML(), /<li><p>un<\/p><ul><li><p>deux/);
  e.commands.decale(-1);
  assert.doesNotMatch(e.getHTML(), /<ul>.*<ul>/);
});

test('l’image courante se trouve depuis sa sélection et depuis sa légende', () => {
  const e = editeur(`${FIGURE}<p>fin</p>`);
  e.commands.setNodeSelection(0);
  assert.equal(imageCourante(e.state).pos, 0);
  e.commands.setTextSelection(3);
  assert.equal(imageCourante(e.state).node.attrs.alt, 'Un schéma');
  e.commands.setTextSelection(e.state.doc.content.size - 1);
  assert.equal(imageCourante(e.state), null);
});

test('un document enregistré par Word garde titres, gras, listes et tableau, et rien d’autre', async () => {
  const { html } = colle(await readFile(new URL('./word.html', import.meta.url), 'utf8'));
  assert.equal(rendu(html),
    '<h2>Traiter une recurrence</h2><h2>Pourquoi une cause revient</h2>'
    + '<p>Un ecart <strong>deja traite</strong> peut <em>revenir</em><u> sans prevenir</u>.</p><h3>Les signes</h3>'
    + '<ul><li><p>Meme poste</p><ul><li><p>Meme equipe</p></li><li><p>Meme horaire</p></li></ul></li><li><p>Meme produit</p></li></ul>'
    + '<p>Puis dans l\'ordre :</p><ol><li><p>Relire l\'historique</p></li><li><p>Comparer les causes</p></li></ol>'
    + '<table><tbody><tr><td><p>Date</p></td><td><p>Poste</p></td><td><p>Cause</p></td></tr>'
    + '<tr><td><p>12 mars</p></td><td><p>Presse 4</p></td><td><p>Joint use</p></td></tr></tbody></table><p>Fin du document.</p>');
});

test('une liste Word reprise à 4 garde son numéro, et deux listes voisines restent deux', () => {
  const p = (liste, puce, texte) => `<p class=MsoListParagraph style='mso-list:${liste} level1 lfo1'>`
    + `<span style='mso-list:Ignore'>${puce}<span>&nbsp;</span></span>${texte}</p>`;
  assert.equal(rendu(colle(p('l0', '4.', 'a') + p('l0', '5.', 'b') + p('l1', '·', 'c')).html),
    '<ol start="4"><li><p>a</p></li><li><p>b</p></li></ol><ul><li><p>c</p></li></ul>');
});

test('les styles de Google Docs et des pages web deviennent des balises et des classes', () => {
  const { html } = colle('<b style="font-weight:normal;"><h1>T</h1><p style="text-align: center"><span style="font-weight:400">n</span>'
    + '<span style="font-weight:700;font-style:italic">f</span><span style="text-decoration:line-through">b</span></p></b>');
  assert.ok(!html.includes('style='));
  assert.equal(rendu(html), '<h2>T</h2><p class="aligne-centre">n<strong><em>f</em></strong><s>b</s></p>');
});

test('les images d’ailleurs sont comptées et retirées, celles de l’article restent', () => {
  const { html, ecartees } = colle('<p>a</p><img src="file:///c:/x.png"><img src="data:image/png;base64,x"><img src="/articles/fichiers/a" alt="b">');
  assert.equal(ecartees, 2);
  assert.match(rendu(html), /src="\/articles\/fichiers\/a"/);
});

test('un collage venu de l’éditeur passe tel quel', () => {
  const html = '<h2 data-pm-slice="1 1 []">Titre</h2>';
  assert.deepEqual(colle(html), { html, ecartees: 0 });
});
