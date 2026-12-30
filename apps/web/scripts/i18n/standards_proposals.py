# -*- coding: utf-8 -*-
"""Table i18n — exigences proposées au dépôt d'une preuve (ADR 0181).

id: (fr, en, es, ar, ja, zh). Une ressemblance de texte, jamais un verdict : les libellés le disent.
"""

TRANSLATIONS = {
    'standards.proposals.loading': (
        'Recherche des exigences les plus proches de ce document…',
        'Looking for the requirements closest to this document…',
        'Buscando los requisitos más próximos a este documento…',
        'جارٍ البحث عن المتطلبات الأقرب إلى هذا المستند…',
        'この文書に最も近い要求事項を検索しています…',
        '正在查找与此文件最接近的要求…',
    ),
    'standards.proposals.failed': (
        "La recherche des exigences proches n'a pas abouti : choisissez l'exigence dans la liste.",
        'The search for close requirements did not complete: choose the requirement from the list.',
        'La búsqueda de requisitos próximos no se completó: elija el requisito en la lista.',
        'لم يكتمل البحث عن المتطلبات القريبة: اختر المتطلب من القائمة.',
        '近い要求事項の検索が完了しませんでした。一覧から要求事項を選択してください。',
        '未能完成相近要求的查找：请从列表中选择要求。',
    ),
    'standards.proposals.unreadable': (
        "Le texte de ce document n'a pas pu être lu : choisissez l'exigence dans la liste.",
        'The text of this document could not be read: choose the requirement from the list.',
        'No se pudo leer el texto de este documento: elija el requisito en la lista.',
        'تعذرت قراءة نص هذا المستند: اختر المتطلب من القائمة.',
        'この文書のテキストを読み取れませんでした。一覧から要求事項を選択してください。',
        '无法读取此文件的文本：请从列表中选择要求。',
    ),
    'standards.proposals.title': (
        'Exigences les plus proches de ce document',
        'Requirements closest to this document',
        'Requisitos más próximos a este documento',
        'المتطلبات الأقرب إلى هذا المستند',
        'この文書に最も近い要求事項',
        '与此文件最接近的要求',
    ),
    'standards.proposals.cited': (
        'Clause citée dans le document',
        'Clause cited in the document',
        'Cláusula citada en el documento',
        'بند مذكور في المستند',
        '文書内で引用されている箇条',
        '文件中引用的条款',
    ),
    'standards.detail.file-already-linked': (
        "Ce fichier est déjà lié à cette exigence : rien n'a été ajouté.",
        'This file is already linked to this requirement: nothing was added.',
        'Este archivo ya está vinculado a este requisito: no se ha añadido nada.',
        'هذا الملف مرتبط بالفعل بهذا المتطلب: لم تتم إضافة أي شيء.',
        'このファイルはすでにこの要求事項に紐付けられています。何も追加されていません。',
        '此文件已关联到该要求：未添加任何内容。',
    ),
    'standards.proposals.basis': (
        "D'après son titre, « {$INTERPOLATION} », et ses premières lignes. C'est une ressemblance de texte, pas un verdict : vérifiez avant de lier, ou choisissez une autre exigence dans la liste.",
        'Based on its title, “{$INTERPOLATION}”, and its first lines. This is a text similarity, not a verdict: check before linking, or choose another requirement from the list.',
        'Según su título, «{$INTERPOLATION}», y sus primeras líneas. Es una similitud de texto, no un veredicto: compruébelo antes de vincular, o elija otro requisito en la lista.',
        'استنادًا إلى عنوانه «{$INTERPOLATION}» وأسطره الأولى. هذا تشابه في النص وليس حكمًا: تحقق قبل الربط، أو اختر متطلبًا آخر من القائمة.',
        'タイトル「{$INTERPOLATION}」と冒頭の文に基づきます。これは文章の類似であり、判定ではありません。紐付ける前に確認するか、一覧から別の要求事項を選択してください。',
        '依据其标题“{$INTERPOLATION}”和开头几行。这只是文本相似，并非判定：关联前请核对，或从列表中选择其他要求。',
    ),
}
