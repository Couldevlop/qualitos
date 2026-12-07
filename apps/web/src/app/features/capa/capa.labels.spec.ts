import {
  CAPA_SOURCES, capaCriticityLabel, capaSourceLabel, capaSourceRefLabel, capaSourceRegister
} from './capa.labels';

describe('capa.labels', () => {
  it('traduit la criticité au lieu d\'afficher le code de l\'API', () => {
    expect(capaCriticityLabel('LOW')).toBe('Faible');
    expect(capaCriticityLabel('MEDIUM')).toBe('Moyenne');
    expect(capaCriticityLabel('HIGH')).toBe('Élevée');
    expect(capaCriticityLabel('CRITICAL')).toBe('Critique');
  });

  it('rend la valeur brute si la criticité est inconnue, un tiret si elle manque', () => {
    expect(capaCriticityLabel('EXTREME')).toBe('EXTREME');
    expect(capaCriticityLabel(null)).toBe('—');
  });

  it('traduit la source, y compris celles des automates', () => {
    expect(capaSourceLabel('NON_CONFORMITY')).toBe('Non-conformité interne');
    expect(capaSourceLabel('RISK')).toBe('Risque');
  });

  // « Non-conformité » tout court ne disait pas si l'écart venait de l'intérieur
  // ou d'un client. Le code de l'énumération, lui, ne change pas : un dossier
  // déjà ouvert le porte, et le renommer casserait son rattachement.
  it("nomme la non-conformité « interne » sans toucher au code de l'énumération", () => {
    const source = CAPA_SOURCES.find(s => s.value === 'NON_CONFORMITY');
    expect(source?.label).toBe('Non-conformité interne');
    expect(source?.value).toBe('NON_CONFORMITY');
  });

  // §6.1 traite le risque AVANT qu'il se réalise : obliger à passer par la
  // fiche du registre privait d'un chemin légitime.
  it('propose « Risque » à la création libre', () => {
    expect(CAPA_SOURCES.find(s => s.value === 'RISK')?.manual).toBeTrue();
  });

  /**
   * Trois sources ne s'ouvrent pas a la main. Deux viennent d'un automate
   * (carte de controle, detection d'anomalie). La troisieme -- l'ecart externe
   * -- se pose a l'escalade depuis la fiche de l'ecart, seule a savoir si
   * l'ecart vient du dehors : la proposer a la creation libre laisserait
   * declarer « externe » un dossier rattache a un constat interne.
   */
  it("n'ouvre pas à la main les sources qu'un autre écran pose", () => {
    const automates = CAPA_SOURCES.filter(s => !s.manual).map(s => s.value);
    // « Détection interne » les rejoint : elle n'adosse le dossier à aucun
    // registre, de sorte qu'un dossier ouvert sous cette source en citant un
    // écart restait orphelin de lui. Son libellé reste, pour les dossiers
    // déjà ouverts qui la portent.
    // « Objectif qualité » les rejoint : le dossier se rattache à l'objectif
    // dont l'indicateur a décroché, et c'est la revue « Objectifs vs KPI
    // réels » qui sait lequel — aucun registre n'existe pour en choisir la
    // référence à la main (ADR 0143).
    // « Projet DMAIC » les rejoint : la fiche de résolution du projet pose la
    // source ET sa référence — le titre du projet — en ouvrant le dossier
    // depuis une action. La proposer à la création libre ferait retaper ce
    // titre à la main, et rattacherait le dossier à un projet mal nommé
    // (ADR 0151).
    expect(automates).toEqual(
      ['EXTERNAL_NON_CONFORMITY', 'INTERNAL', 'SPC_ALERT', 'ANOMALY',
       'QUALITY_OBJECTIVE', 'DMAIC_PROJECT']);
  });

  it('nomme « externe » la source d’un écart signalé du dehors', () => {
    const source = CAPA_SOURCES.find(s => s.value === 'EXTERNAL_NON_CONFORMITY');
    expect(source?.label).toContain('externe');
    // Aucun registre : la reference est posee par l'escalade, pas choisie ici.
    expect(source?.register).toBeUndefined();
  });

  it('dit à quel registre se choisit la référence de chaque source', () => {
    expect(capaSourceRegister('NON_CONFORMITY')).toBe('nc-internal');
    expect(capaSourceRegister('AUDIT')).toBe('audit');
    expect(capaSourceRegister('RISK')).toBe('risk');
  });

  /**
   * Une plainte client se constate comme un ecart EXTERNE, et c'est cet ecart
   * que le dossier cite : le registre de la source « reclamation client » est
   * donc celui des ecarts externes, pas celui des reclamations.
   *
   * <p>La reference choisie etait celle d'une reclamation (REC-...) : le
   * dossier n'apparaissait sur aucune fiche d'ecart, ne retenait aucune
   * cloture et manquait au 8D.
   */
  it("renvoie la reclamation client au registre des ecarts externes", () => {
    expect(capaSourceRegister('COMPLAINT')).toBe('nc-external');
  });

  // Une détection interne ne désigne aucun objet : le texte libre est la seule
  // réponse honnête, et imposer un choix forcerait à mentir.
  it('ne réclame aucun registre pour les sources qui ne désignent rien', () => {
    expect(capaSourceRegister('INTERNAL')).toBeUndefined();
    expect(capaSourceRegister('IOT_ALERT')).toBeUndefined();
    expect(capaSourceRegister('OTHER')).toBeUndefined();
    expect(capaSourceRegister(null)).toBeUndefined();
  });
  // ---------- la reference d'un dossier ne d'un objectif qualite ----------

  /**
   * LA PERIODE EST UNE FENETRE, PAS UN MOIS. Celle d'un objectif trimestriel
   * dont le dernier releve est de decembre court d'octobre a decembre : la
   * reference n'en portait que le debut, et l'ecran annoncait « periode de
   * octobre 2026 » a qui venait de saisir decembre.
   *
   * <p>La fin est EXCLUSIVE — une fenetre d'octobre a decembre se termine au
   * 1er janvier —, et le mois suit la langue qu'on passe, non celle du
   * navigateur : on lisait « period of octobre 2026 », phrase anglaise et mois
   * francais.
   */
  describe("la reference d'un objectif qualite", () => {
    const ref = (periode: string) => `objective:ec9170fd-d016-42f4-a5f1-7c0730126be5:CRITICAL:${periode}`;

    it('ecrit la fenetre entiere, et non son seul premier mois', () => {
      expect(capaSourceRefLabel(ref('2026-10-01T00:00:00Z..2027-01-01T00:00:00Z'), 'fr'))
        .toContain('octobre');
      expect(capaSourceRefLabel(ref('2026-10-01T00:00:00Z..2027-01-01T00:00:00Z'), 'fr'))
        .toContain('décembre');
    });

    it("n'etend pas le trimestre au mois suivant : la fin ne compte pas", () => {
      expect(capaSourceRefLabel(ref('2026-10-01T00:00:00Z..2027-01-01T00:00:00Z'), 'fr'))
        .not.toContain('janvier');
    });

    it('ecrit un seul mois quand la fenetre en couvre un seul', () => {
      const lu = capaSourceRefLabel(ref('2026-12-01T00:00:00Z..2027-01-01T00:00:00Z'), 'fr');
      expect(lu).toContain('décembre 2026');
      expect(lu).not.toContain('–');
    });

    it("garde son mois seul sur une reference d'avant la fenetre", () => {
      expect(capaSourceRefLabel(ref('2026-12-01T00:00:00Z'), 'fr')).toContain('décembre 2026');
    });

    it("suit la langue qu'on lui passe, et non celle du navigateur", () => {
      expect(capaSourceRefLabel(ref('2026-12-01T00:00:00Z'), 'en-US')).toContain('December');
    });

    it("dit le niveau atteint, et le dit seul quand aucune periode n'est mesuree", () => {
      expect(capaSourceRefLabel('objective:abc:CRITICAL', 'fr')).toBe('niveau critique');
      expect(capaSourceRefLabel('objective:abc:WARNING', 'fr')).toBe('niveau alerte');
    });

    it('laisse passer telle quelle une reference deja lisible', () => {
      expect(capaSourceRefLabel('Int-NC-2026-0007', 'fr')).toBe('Int-NC-2026-0007');
      expect(capaSourceRefLabel(undefined, 'fr')).toBe('');
    });
  });
});
