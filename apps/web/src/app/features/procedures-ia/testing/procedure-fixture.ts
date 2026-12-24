import { ProcedureOptions, ProcedureSignatory, ProcedureView } from '../procedures-ia.types';

/** Jeux de données des tests de l'écran « Nouveau processus ». */

export function options(): ProcedureOptions {
  return {
    categories: [
      {
        code: 'QUA', label: 'Qualité', type: 'SUPPORT', prefix: 'QUA',
        subcategories: [{ code: 'QUA-1', label: 'Maîtrise des non-conformités' }, { code: 'QUA-AUTRE', label: 'Autre (à préciser dans le contexte)' }]
      },
      { code: 'PRO', label: 'Production', type: 'REALISATION', prefix: 'PRO', subcategories: [{ code: 'PRO-1', label: 'Fabrication' }] }
    ],
    pilotFunctions: [{ code: 'RQ', label: 'Responsable qualité' }, { code: 'DP', label: 'Directeur de production' }],
    signatoryFunctions: [{ code: 'RQ', label: 'Responsable qualité' }, { code: 'DP', label: 'Directeur de production' }],
    sectors: [{ code: 'ALL', label: 'Tous secteurs' }, { code: 'AUTO', label: 'Automobile' }],
    referentials: [{ code: 'ISO9001', label: 'ISO 9001' }, { code: 'ISO14001', label: 'ISO 14001' }],
    types: [{ code: 'PILOTAGE', label: 'Pilotage' }, { code: 'REALISATION', label: 'Réalisation' }, { code: 'SUPPORT', label: 'Support' }],
    details: [
      { code: 'SYNTHETIQUE', label: 'Synthétique', steps: '5 à 7 étapes' },
      { code: 'STANDARD', label: 'Standard', steps: '8 à 10 étapes' },
      { code: 'DETAILLE', label: 'Détaillé', steps: '11 à 14 étapes' }
    ],
    additionalSections: [{ code: 'GLOSSAIRE', label: 'Glossaire complémentaire' }, { code: 'PCA', label: 'Plan de continuité d’activité' }]
  };
}

export function signatory(over: Partial<ProcedureSignatory> = {}): ProcedureSignatory {
  return {
    id: 'sig-1', accountId: 'acc-pilot', displayName: 'Paule Pilote', email: 'paule@example.test',
    function: { code: 'RQ', label: 'Responsable qualité' }, pilot: true, required: true,
    status: 'DRAFT', signedAt: null, hash: null, ...over
  };
}

export function view(over: Partial<ProcedureView> = {}): ProcedureView {
  return {
    id: 'proc-1',
    code: 'PR-QUA-001',
    titre: 'Maîtrise des non-conformités',
    organisation: 'Acme',
    dateApplication: 'À définir',
    version: '0.1',
    status: 'BROUILLON',
    mode: 'AI',
    contentHash: 'abcdef0123456789abcdef0123456789',
    criteria: {
      redacteur: { accountId: 'acc-red', displayName: 'Rémi Rédacteur', email: 'remi@example.test' },
      pilotFunction: { code: 'RQ', label: 'Responsable qualité' },
      category: { code: 'QUA', label: 'Qualité' },
      subcategory: { code: 'QUA-1', label: 'Maîtrise des non-conformités' },
      type: { code: 'SUPPORT', label: 'Support' },
      detail: { code: 'STANDARD', label: 'Standard' },
      sector: { code: 'ALL', label: 'Tous secteurs' },
      referentials: [{ code: 'ISO9001', label: 'ISO 9001' }],
      context: 'Deux sites',
      language: 'fr'
    },
    sections: [
      { id: 'objet', titre: 'Objet', type: 'text', paras: ['Premier paragraphe.', 'Second paragraphe.'] },
      { id: 'references', titre: 'Références', type: 'list', items: ['ISO 9001'] },
      {
        id: 'risques', titre: 'Risques et opportunités', type: 'table',
        cols: ['Risque', 'Gravité (1-5)', 'Probabilité (1-5)', 'Maîtrise'],
        rows: [['Écart non détecté', '5', '3', 'Contrôle documenté'], ['Perte', '2', '2', 'Archivage']]
      },
      { id: 'org', titre: 'Organigramme fonctionnel du processus', type: 'org' },
      {
        id: 'tortue', titre: 'Diagramme tortue du processus', type: 'turtle',
        entrees: ['Demande'], sorties: ['Résultat conforme'], ressources: ['Équipe'], methodes: ['Procédure'], competences: ['Métier']
      },
      {
        id: 'etapes', titre: 'Description du processus', type: 'steps', declencheur: 'Écart constaté',
        steps: [
          { activite: 'Déclarer', responsable: 'Opérateur', type: 'action', non: 0, description: 'On déclare.', entree: 'Écart', sortie: 'Fiche', enregistrement: 'Fiche NC' },
          { activite: 'Est-ce conforme ?', responsable: 'Responsable qualité', type: 'decision', non: 1, description: 'On vérifie.', entree: 'Fiche', sortie: 'Décision', enregistrement: 'Rapport' }
        ]
      },
      { id: 'indicateurs', titre: 'Indicateurs de performance', type: 'table', cols: ['Indicateur', 'Formule', 'Cible indicative', 'Fréquence'], rows: [['Taux de NC', 'NC / total', '2 %', 'Mensuelle']] },
      { id: 'hist', titre: 'Historique des révisions', type: 'hist' },
      { id: 'sig', titre: 'Approbation', type: 'sig' }
    ],
    notes: ['Confirmer la durée de conservation.'],
    sources: [
      { kind: 'GED', title: 'PR-QUA-000', reference: 'PR-QUA-000', excerpt: 'Extrait GED' },
      { kind: 'WEB', title: 'Page publique', reference: 'https://example.test/page', excerpt: 'Extrait web' },
      { kind: 'WEB', title: 'Lien piégé', reference: 'javascript:alert(1)', excerpt: '' }
    ],
    revisions: [{ version: '0.1', date: '2026-12-18', nature: 'Création (brouillon généré par l’IA)', auteur: 'Rémi Rédacteur' }],
    signatories: [signatory()],
    journal: [{ at: '2026-12-18T10:00:00Z', actorName: 'Rémi Rédacteur', message: 'Brouillon généré par l’IA.' }],
    gedDocumentId: null,
    gedDocumentCode: null,
    lockVersion: 0,
    ...over
  };
}
