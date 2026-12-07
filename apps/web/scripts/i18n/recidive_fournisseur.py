# -*- coding: utf-8 -*-
"""Table i18n - classement et récidive d'un écart fournisseur.

id: (fr, en, es, ar, ja, zh)
"""

TRANSLATIONS = {
    'suppliers.nc.category': (
        'Catégorie',
        'Category',
        'Categoría',
        'الفئة',
        '分類',
        '类别',
    ),
    'suppliers.nc.category-required': (
        'Choisissez une catégorie.',
        'Choose a category.',
        'Elija una categoría.',
        'اختر فئة.',
        '分類を選んでください。',
        '请选择类别。',
    ),
    'suppliers.nc.nature': (
        'Nature du constat',
        'Nature of the finding',
        'Naturaleza del hallazgo',
        'طبيعة الملاحظة',
        '所見の性質',
        '发现项的性质',
    ),
    'suppliers.nc.nature-required': (
        'Choisissez la nature du constat.',
        'Choose the nature of the finding.',
        'Elija la naturaleza del hallazgo.',
        'اختر طبيعة الملاحظة.',
        '所見の性質を選んでください。',
        '请选择发现项的性质。',
    ),
    'suppliers.nc.nature-pick-category': (
        "Choisissez d'abord la catégorie.",
        'Choose the category first.',
        'Elija primero la categoría.',
        'اختر الفئة أولًا.',
        'まず分類を選んでください。',
        '请先选择类别。',
    ),
    'suppliers.nc.nature-empty': (
        "Aucune nature au catalogue : prévenez l'administrateur du compte.",
        'No nature in the catalogue: tell the account administrator.',
        'Ninguna naturaleza en el catálogo: avise al administrador de la cuenta.',
        'لا توجد طبيعة في الكتالوج؛ أبلغ مسؤول الحساب.',
        'カタログに性質がありません。アカウント管理者に連絡してください。',
        '目录中没有性质项：请通知账户管理员。',
    ),
    'suppliers.nc.recurrence-section': (
        'Écarts antérieurs similaires chez ce fournisseur',
        'Similar previous NCs for this supplier',
        'Desviaciones anteriores similares de este proveedor',
        'الحالات السابقة المشابهة لدى هذا المورّد',
        'このサプライヤーにおける類似の過去の不適合',
        '该供应商的类似历史不符项',
    ),
    'suppliers.nc.recurrence-hint': (
        "Ces écarts portent la même catégorie, la même nature et la même référence de "
        "pièce, chez ce fournisseur. Cochez ceux que vous reconnaissez comme le même "
        "problème — la gravité n'entre pas dans le rapprochement : un défaut mineur qui "
        "revient en majeur reste le même défaut.",
        'These NCs share the same category, nature and part number, for this supplier. '
        'Tick the ones you recognise as the same problem — severity is ignored for '
        'matching: a minor defect that comes back as major is still the same defect.',
        'Estas desviaciones comparten categoría, naturaleza y referencia de pieza, en este '
        'proveedor. Marque las que reconozca como el mismo problema: la gravedad no '
        'interviene en la correlación.',
        'تشترك هذه الحالات في الفئة والطبيعة ورقم القطعة لدى هذا المورّد. حدّد ما تعتبره '
        'المشكلة نفسها؛ الخطورة لا تدخل في المطابقة.',
        'これらの不適合は、このサプライヤーにおいて同じ分類・性質・部品番号を持ちます。'
        '同じ問題だと認めるものにチェックを入れてください。重大度は照合に含まれません。',
        '这些不符项在该供应商处具有相同的类别、性质和零件号。请勾选您认为属于同一问题的项；'
        '严重度不参与匹配。',
    ),
}
