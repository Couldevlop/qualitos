import { buildFishboneLayout, FishboneBranchInput } from './ishikawa-fishbone.layout';

/**
 * L'arête se calcule à partir du nombre RÉEL de branches — 6M, 7M ou 8M — et
 * du nombre de causes portées par chacune. Ce qui se vérifie ici, c'est
 * qu'aucun « six » n'est resté figé dans le tracé, et que la figure garde sa
 * lisibilité quand la configuration change.
 */
describe('buildFishboneLayout', () => {

  const cause = (n: number, depth = 1) =>
    ({ id: `c-${n}`, label: `Cause ${n}`, depth });

  const branch = (n: number, causes = 0, depth = 1): FishboneBranchInput => ({
    key: `b-${n}`,
    label: `Branche ${n}`,
    causes: Array.from({ length: causes }, (_, i) => cause(n * 10 + i, depth))
  });

  const branchesOf = (n: number, causes = 2) =>
    Array.from({ length: n }, (_, i) => branch(i + 1, causes));

  const ltr = { rtl: false };

  it('ne dessine rien sans aucune catégorie', () => {
    const layout = buildFishboneLayout('Rebuts en hausse', [], ltr);

    expect(layout.bones).toEqual([]);
    expect(layout.width).toBe(0);
    expect(layout.height).toBe(0);
  });

  // --- le nombre de catégories est configurable ---------------------------------

  it('trace une branche par catégorie, en 6M comme en 7M et 8M', () => {
    expect(buildFishboneLayout('P', branchesOf(6), ltr).bones.length).toBe(6);
    expect(buildFishboneLayout('P', branchesOf(7), ltr).bones.length).toBe(7);
    expect(buildFishboneLayout('P', branchesOf(8), ltr).bones.length).toBe(8);
  });

  it('alterne les branches au-dessus et au-dessous de l\'épine', () => {
    const layout = buildFishboneLayout('P', branchesOf(7), ltr);

    expect(layout.bones.map(b => b.side))
      .toEqual(['top', 'bottom', 'top', 'bottom', 'top', 'bottom', 'top']);
    layout.bones.forEach(b => {
      if (b.side === 'top') {
        expect(b.y2).toBeLessThan(layout.spineY);
      } else {
        expect(b.y2).toBeGreaterThan(layout.spineY);
      }
    });
  });

  it('allonge l\'épine quand une colonne de plus est nécessaire', () => {
    const six = buildFishboneLayout('P', branchesOf(6), ltr);
    const sept = buildFishboneLayout('P', branchesOf(7), ltr);
    const huit = buildFishboneLayout('P', branchesOf(8), ltr);

    // Une colonne accueille deux branches : 6 tiennent en 3 colonnes, 7 et 8 en 4.
    expect(sept.width).toBeGreaterThan(six.width);
    expect(huit.width).toBe(sept.width);
  });

  it('place chaque paire de branches dans sa propre colonne', () => {
    const layout = buildFishboneLayout('P', branchesOf(6), ltr);
    const hauts = layout.bones.filter(b => b.side === 'top').map(b => b.x1);

    for (let i = 1; i < hauts.length; i++) {
      expect(hauts[i]).toBeGreaterThan(hauts[i - 1]);
    }
    // La branche du haut et celle du bas d'une même colonne partagent l'abscisse.
    expect(layout.bones[1].x1).toBe(layout.bones[0].x1);
  });

  // --- causes ---------------------------------------------------------------------

  it('accroche un trait par cause de premier niveau', () => {
    const layout = buildFishboneLayout('P', [branch(1, 4), branch(2, 1)], ltr);

    expect(layout.bones[0].causes.length).toBe(4);
    expect(layout.bones[1].causes.length).toBe(1);
  });

  it('allonge la branche à mesure qu\'elle porte des causes', () => {
    const courte = buildFishboneLayout('P', [branch(1, 1)], ltr).bones[0];
    const longue = buildFishboneLayout('P', [branch(1, 6)], ltr).bones[0];

    expect(Math.abs(longue.y2 - longue.y1)).toBeGreaterThan(Math.abs(courte.y2 - courte.y1));
  });

  it('signale une branche encore vide sans la faire disparaître', () => {
    const layout = buildFishboneLayout('P', [branch(1, 0), branch(2, 2)], ltr);

    // Une famille non explorée est une information : voir la branche vide,
    // c'est voir le trou dans l'analyse.
    expect(layout.bones[0].empty).toBeTrue();
    expect(layout.bones[0].causes).toEqual([]);
    expect(layout.bones[1].empty).toBeFalse();
  });

  it('répartit les causes entre l\'épine et la pointe, bornes exclues', () => {
    const bone = buildFishboneLayout('P', [branch(1, 3)], ltr).bones[0];

    bone.causes.forEach(c => {
      expect(c.tickY).toBeLessThan(bone.y1);      // au-dessus de l'épine
      expect(c.tickY).toBeGreaterThan(bone.y2);   // en deçà de la pointe
    });
    // Elles se suivent le long de l'oblique, sans se superposer.
    expect(bone.causes[1].tickY).toBeLessThan(bone.causes[0].tickY);
  });

  it('écrit une sous-cause en retrait de sa parente, et plafonne le retrait', () => {
    const bone = buildFishboneLayout('P', [{
      key: 'b', label: 'Machines',
      causes: [
        { id: 'r', label: 'Outil usé', depth: 1 },
        { id: 's1', label: 'Affûtage sauté', depth: 2 },
        { id: 's2', label: 'Gamme pas suivie', depth: 3 },
        { id: 's3', label: 'Formation absente', depth: 4 },
        { id: 's4', label: 'Budget refusé', depth: 5 },
        { id: 's5', label: 'Arbitrage reporté', depth: 6 }
      ]
    }], ltr).bones[0];

    // Chaque cause porte son rang, et toutes sont DESSINEES : c'est ce qui les
    // rend focalisables, donc ce qui permet d'y accrocher un sous-pourquoi.
    expect(bone.causes.map(c => c.depth)).toEqual([1, 2, 3, 4, 5, 6]);

    // Le retrait se lit sur l'ecart entre le trait d'attache et sa pointe.
    const retrait = (i: number) => bone.causes[i].tickX2 - bone.causes[i].tickX1;
    expect(retrait(1)).toBeGreaterThan(retrait(0));
    expect(retrait(2)).toBeGreaterThan(retrait(1));
    expect(retrait(3)).toBeGreaterThan(retrait(2));

    // ... puis il PLAFONNE : une chaine de 5 Pourquoi descend a six niveaux, et
    // un retrait proportionnel ne laisserait plus rien a lire au bout.
    // `toBeCloseTo` et non `toBe` : le retrait se mesure sur une abscisse
    // interpolee le long de l'oblique, et (px + k) - px ne rend pas k au bit
    // pres en flottant.
    expect(retrait(4)).toBeCloseTo(retrait(3), 6);
    expect(retrait(5)).toBeCloseTo(retrait(3), 6);
  });

  it('retire le retrait du budget du libellé, pour qu’une cause profonde ne déborde pas', () => {
    const long = 'Un libellé de cause bien trop long pour tenir sur son trait';
    const [surface, profonde] = buildFishboneLayout('P', [{
      key: 'b', label: 'Machines',
      causes: [{ id: 'r', label: long, depth: 1 }, { id: 's', label: long, depth: 4 }]
    }], ltr).bones[0].causes;

    // La cause profonde part plus a droite : elle doit donc etre tronquee PLUS
    // COURT. Decaler le texte sans reduire le budget la ferait sortir de sa
    // colonne d'exactement le retrait.
    expect(profonde.label.length).toBeLessThan(surface.label.length);
    expect(profonde.fullLabel).toBe(long);
  });

  /**
   * AUCUN LIBELLE NE SORT DE LA FIGURE, ni a plat ni en miroir.
   *
   * <p>C'est la seule objection qui survit a l'ancien choix de ne pas tracer
   * les sous-causes : « les libelles se recouvrent ». On la mesure donc, sur
   * le cas le plus dur — 8M, une chaine de 5 Pourquoi a six niveaux, et des
   * scores qui prennent sur la meme largeur que le libelle.
   *
   * <p>La largeur d'un caractere est surestimee a 8 px la ou le trace compte 7 :
   * une police proportionnelle rend la mesure approximative, et un banc qui
   * prendrait la meme valeur que le code ne prouverait rien d'autre que
   * l'egalite de deux constantes.
   */
  it('garde chaque libellé dans la figure, chaîne profonde et 8M comprises', () => {
    const CHAR_LARGE = 8;
    const chaine = [
      { id: 'r', label: 'Outil usé au-delà de la tolérance', depth: 1, score: 0.9 },
      { id: 's1', label: 'Affûtage sauté deux fois', depth: 2, score: 0.7 },
      { id: 's2', label: 'Gamme de maintenance pas suivie', depth: 3, score: 0.5 },
      { id: 's3', label: 'Formation du régleur absente', depth: 4, score: 0.3 },
      { id: 's4', label: 'Budget formation refusé', depth: 5, score: 0.2 },
      { id: 's5', label: 'Arbitrage reporté deux trimestres', depth: 6, score: 0.1 }
    ];
    // 8M : huit familles, donc quatre colonnes — la derniere jouxte la tete.
    const huit: FishboneBranchInput[] = Array.from({ length: 8 }, (_, i) => ({
      key: `b-${i}`, label: `Famille ${i}`, causes: chaine
    }));

    for (const rtl of [false, true]) {
      const layout = buildFishboneLayout('Carters fissurés en sortie de presse', huit, { rtl });
      for (const bone of layout.bones) {
        for (const c of bone.causes) {
          const largeur = (c.label.length + (c.score ? c.score.length + 1 : 0)) * CHAR_LARGE;
          // La contrainte qui mord n'est PAS le bord de la figure — il reste
          // large — mais l'ENCART DE TETE : c'est lui que la derniere colonne
          // passe dessous quand un libelle deborde, et le dessin devient alors
          // illisible la ou il compte le plus.
          const bordTete = rtl ? layout.head.x + layout.head.width : layout.head.x;
          if (rtl) {
            expect(c.textX - largeur)
              .withContext(`RTL — « ${c.label} » passe sous l’encart de tête`)
              .toBeGreaterThanOrEqual(bordTete);
          } else {
            expect(c.textX + largeur)
              .withContext(`LTR — « ${c.label} » passe sous l’encart de tête`)
              .toBeLessThanOrEqual(bordTete);
          }
        }
        // Deux causes voisines restent separees d'au moins une hauteur de ligne :
        // c'est ce qui empeche deux libelles de se recouvrir.
        for (let i = 1; i < bone.causes.length; i++) {
          expect(Math.abs(bone.causes[i].tickY - bone.causes[i - 1].tickY))
            .withContext('deux causes voisines ne se recouvrent pas')
            .toBeGreaterThanOrEqual(13);
        }
      }
    }
  });

  it('tronque un libellé de cause trop long plutôt que de le laisser déborder', () => {
    const bone = buildFishboneLayout('P', [{
      key: 'b', label: 'Une catégorie au nom interminable',
      causes: [{ id: 'c', label: 'Un libellé de cause bien trop long pour tenir sur son trait', depth: 1 }]
    }], ltr).bones[0];

    expect(bone.causes[0].label.endsWith('…')).toBeTrue();
    expect(bone.label.endsWith('…')).toBeTrue();
  });

  // --- tête ------------------------------------------------------------------------

  it('porte l\'énoncé du problème dans la tête, replié sur plusieurs lignes', () => {
    const layout = buildFishboneLayout(
      'Taux de rebut en hausse continue sur la ligne 3 depuis mars', branchesOf(6), ltr);

    expect(layout.head.lines.length).toBeGreaterThan(1);
    expect(layout.head.lines[0].text.length).toBeGreaterThan(0);
    // La tête est centrée sur l'épine : c'est là que tout converge.
    expect(layout.head.y).toBeLessThan(layout.spineY);
    expect(layout.head.y + layout.head.height).toBeGreaterThan(layout.spineY);
  });

  it('garde une tête dessinable même sans énoncé', () => {
    const layout = buildFishboneLayout('', branchesOf(6), ltr);

    expect(layout.head.lines).toEqual([]);
    expect(layout.head.height).toBeGreaterThan(0);
  });

  it('pose la tête au bout de l\'épine, à droite', () => {
    const layout = buildFishboneLayout('P', branchesOf(6), ltr);

    expect(layout.spineX2).toBeGreaterThan(layout.spineX1);
    expect(layout.head.x).toBe(layout.spineX2);
    expect(layout.head.anchor).toBe('start');
  });

  // --- boîte -------------------------------------------------------------------------

  it('contient tout le dessin dans la boîte annoncée', () => {
    const layout = buildFishboneLayout('Un problème', branchesOf(8, 5), ltr);

    expect(layout.head.x + layout.head.width).toBeLessThanOrEqual(layout.width);
    layout.bones.forEach(b => {
      expect(b.y2).toBeGreaterThan(0);
      expect(b.y2).toBeLessThan(layout.height);
      expect(b.labelBoxY).toBeGreaterThanOrEqual(0);
      expect(b.labelBoxY + b.labelBoxHeight).toBeLessThanOrEqual(layout.height);
    });
  });

  it('centre l\'épine sur le débordement réel du haut et du bas', () => {
    // Branche 1 (haut) chargée, branche 2 (bas) légère : l'épine descend.
    const layout = buildFishboneLayout('P', [branch(1, 8), branch(2, 1)], ltr);

    const hautExtent = layout.spineY - layout.bones[0].y2;
    const basExtent = layout.bones[1].y2 - layout.spineY;
    expect(hautExtent).toBeGreaterThan(basExtent);
  });

  // --- sens de lecture ------------------------------------------------------------------

  it('bascule la tête à gauche et les obliques vers la droite en RTL', () => {
    const layout = buildFishboneLayout('Un problème', branchesOf(6), { rtl: true });

    // L'effet est le point d'arrivée de la lecture : en arabe il est à gauche.
    expect(layout.spineX2).toBeLessThan(layout.spineX1);
    expect(layout.head.x).toBeLessThan(layout.spineX1);
    expect(layout.head.anchor).toBe('end');
    layout.bones.forEach(b => {
      expect(b.x2).toBeGreaterThan(b.x1);
      b.causes.forEach(c => {
        expect(c.anchor).toBe('end');
        // Miroir complet : le trait d'attache part vers la tête, donc vers la
        // gauche, et le libellé s'écrit dans le même sens.
        expect(c.tickX2).toBeLessThan(c.tickX1);
      });
    });
  });

  it('garde la même boîte et les mêmes ordonnées dans les deux sens', () => {
    const gauche = buildFishboneLayout('Un problème', branchesOf(7, 3), { rtl: false });
    const droite = buildFishboneLayout('Un problème', branchesOf(7, 3), { rtl: true });

    expect(droite.width).toBe(gauche.width);
    expect(droite.height).toBe(gauche.height);
    expect(droite.spineY).toBe(gauche.spineY);
    expect(droite.bones.map(b => b.y2)).toEqual(gauche.bones.map(b => b.y2));
  });

  it('maintient tout le dessin dans la boîte, y compris miroité', () => {
    const layout = buildFishboneLayout('Un problème', branchesOf(8, 4), { rtl: true });

    expect(layout.head.x).toBeGreaterThanOrEqual(0);
    layout.bones.forEach(b => {
      expect(b.labelBoxX).toBeGreaterThanOrEqual(0);
      expect(b.labelBoxX + b.labelBoxWidth).toBeLessThanOrEqual(layout.width);
    });
  });
});
