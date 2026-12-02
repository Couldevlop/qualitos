# -*- coding: utf-8 -*-
"""Table i18n - plan de surveillance : creer une operation depuis la ligne.

On batit souvent le plan avant la gamme. L'operation manquante obligeait a
abandonner la saisie, a aller la creer dans l'onglet Gamme, puis a tout
reprendre ; sur un produit sans gamme, la liste n'offrait que « Aucune ».
L'operation creee ici est une operation de la GAMME, pas un libelle local :
c'est le mot commun qui fait se recouper le PFMEA et le plan.
id: (fr, en, es, ar, ja, zh)."""

TRANSLATIONS = {
    'controlplan.operation-create': (
        'Créer une opération', 'Create an operation', 'Crear una operación',
        'إنشاء عملية', '工程を作成', '创建工序'),
    'controlplan.operation-create-tooltip': (
        "Créer une opération et l'ajouter à la gamme du produit",
        "Create an operation and add it to the product's routing",
        'Crear una operación y añadirla a la gama del producto',
        'إنشاء عملية وإضافتها إلى مسار تصنيع المنتج',
        '工程を作成し、製品の工程表に追加します',
        '创建工序并将其添加到产品工艺路线'),
}
