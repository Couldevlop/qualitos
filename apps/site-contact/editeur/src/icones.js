/* Les pictogrammes de la barre : 20 × 20, un trait, la couleur du bouton. */

const DESSINS = {
  annuler: 'M7 4 3.5 7.5 7 11M3.5 7.5H12a4.5 4.5 0 0 1 0 9H8',
  retablir: 'M13 4l3.5 3.5L13 11M16.5 7.5H8a4.5 4.5 0 0 0 0 9h4',
  gras: 'M6 4h5a3 3 0 0 1 0 6H6zM6 10h6a3 3 0 0 1 0 6H6z',
  italique: 'M9 4h6M5 16h6M12 4 8 16',
  souligne: 'M6 3.5V9a4 4 0 0 0 8 0V3.5M5 17h10',
  barre: 'M14 6.5C13.5 4.800 12 4 10 4 7.700 4 6 5 6 7c0 1.500 1 2.300 2.500 3M3.500 10h13M12.500 11.500c1 .5 1.500 1.300 1.500 2.200 0 1.500-1.500 2.500-4 2.500-2.300 0-3.800-1-4.200-2.700',
  couleur: 'M6 12.500 10 3.500l4 9M7.300 9.500h5.400',
  surlignage: 'M12.500 3.500l4 4-6.500 6.500H7.500L6 12.500V10zM10.500 5.500l4 4',
  gauche: 'M3.500 5h13M3.500 8.500h8M3.500 12h13M3.500 15.500h8',
  centre: 'M3.500 5h13M6 8.500h8M3.500 12h13M6 15.500h8',
  droite: 'M3.500 5h13M8.500 8.500h8M3.500 12h13M8.500 15.500h8',
  justifie: 'M3.500 5h13M3.500 8.500h13M3.500 12h13M3.500 15.500h13',
  puces: 'M8 5h8.500M8 10h8.500M8 15h8.500M4 5h.01M4 10h.01M4 15h.01',
  numeros: 'M9 5h7.500M9 10h7.500M9 15h7.500M3.500 4 4.500 3.500V7M3.300 9.300c.8-.8 2.200-.5 2 .6-.1.700-1.900 1.600-1.900 2.100h2M3.300 14h2l-1 1.200c1.400 0 1.400 1.800 0 1.800-.5 0-.8-.1-1-.3',
  moins: 'M3.500 4.500h13M9.500 8.200h7M9.500 11.800h7M3.500 15.500h13M6.500 7.500 4 10l2.500 2.500',
  plus: 'M3.500 4.500h13M9.500 8.200h7M9.500 11.800h7M3.500 15.500h13M4 7.500 6.500 10 4 12.500',
  citation: 'M8 5.500C5.500 6.500 4 8.500 4 11.500v3h4.500V10H6M16 5.500c-2.500 1-4 3-4 6v3h4.500V10H14',
  lien: 'M8.500 11.500l3-3M9 6l1.500-1.500a3.500 3.500 0 0 1 5 5L14 11M11 14l-1.500 1.500a3.500 3.500 0 0 1-5-5L6 9',
  image: 'M3.500 4.500h13v11h-13zM3.500 13l3.500-3.500 3 3 2.500-2.500 4 4M12.500 7.500h.01',
  tableau: 'M3.500 4.500h13v11h-13zM3.500 8.200h13M3.500 11.900h13M10 4.500v11',
  filet: 'M3.500 10h13M7 5.500h6M7 14.500h6',
  ecran: 'M7.500 3.500h-4v4M12.500 3.500h4v4M7.500 16.500h-4v-4M12.500 16.500h4v-4',
};

// Une bande de couleur sous la lettre et sous le feutre, comme dans un traitement de texte.
const BANDES = { couleur: 'bande-couleur', surlignage: 'bande-fond' };

export function icone(nom) {
  const espace = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(espace, 'svg');
  svg.setAttribute('viewBox', '0 0 20 20');
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('focusable', 'false');
  const trait = document.createElementNS(espace, 'path');
  trait.setAttribute('d', DESSINS[nom]);
  svg.append(trait);
  if (BANDES[nom]) {
    const bande = document.createElementNS(espace, 'path');
    bande.setAttribute('d', 'M4 17h12');
    bande.setAttribute('class', BANDES[nom]);
    svg.append(bande);
  }
  return svg;
}
