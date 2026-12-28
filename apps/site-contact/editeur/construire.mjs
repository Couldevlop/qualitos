/* Construit l'éditeur dans app/articles/statique (dossier non versionné), ou dans le dossier donné
   en argument. Le Dockerfile fait de même : aucun fichier construit n'entre dans le dépôt. */

import { readdir, readFile, rm, writeFile } from 'node:fs/promises';
import { build } from 'esbuild';

const sortie = process.argv[2] ?? '../app/articles/statique';
await rm(sortie, { recursive: true, force: true });

const { metafile } = await build({
  entryPoints: ['src/editeur.js', 'src/editeur.css', 'src/polices.css'],
  outdir: sortie,
  bundle: true,
  minify: true,
  format: 'esm',
  target: ['es2022'],
  loader: { '.woff2': 'file' },
  assetNames: '[name]-[hash]',
  legalComments: 'none',
  metafile: true,
});

// Les licences des bibliothèques livrées partent avec elles.
const paquets = new Set(Object.keys(metafile.inputs)
  .map((chemin) => /^node_modules\/((?:@[^/]+\/)?[^/]+)/.exec(chemin)?.[1]).filter(Boolean));
let licences = '';
for (const paquet of [...paquets].sort()) {
  const dossier = `node_modules/${paquet}`;
  const { version, license } = JSON.parse(await readFile(`${dossier}/package.json`, 'utf8'));
  const fichier = (await readdir(dossier)).find((nom) => /^licen[cs]e/i.test(nom));
  licences += `${paquet} ${version} (${license})\n\n${fichier ? await readFile(`${dossier}/${fichier}`, 'utf8') : ''}\n\n`;
}
await writeFile(`${sortie}/LICENCES.txt`, licences);
console.log(`éditeur construit : ${paquets.size} bibliothèques, ${Object.keys(metafile.outputs).length} fichiers`);
