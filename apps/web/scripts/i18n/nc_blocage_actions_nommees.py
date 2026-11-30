# -*- coding: utf-8 -*-
"""Table i18n - le motif de blocage nomme les actions qu'il compte.

Le bandeau disait « 1 action est encore ouverte » sans dire laquelle : il
fallait descendre au D5 pour la trouver, et comparer les lignes une a une des
qu'il y en avait plusieurs. Les intitules y sont desormais, cites, dans la
limite de trois -- au-dela le bandeau cesse d'etre lisible et les suivantes se
comptent (« et 2 autres »). Ce reste dit AUSSI le cas ou des dossiers sont hors
de la portee du lecteur : leurs titres ne descendent pas jusqu'a l'ecran, mais
le decompte, lui, les garde (ADR 0081).

Les anciens identifiants (`nc.blocker.actions-one` / `-many`) restent : ils
servent au cas ou il n'y a rien a nommer du tout.

id: (fr, en, es, ar, ja, zh)
"""

TRANSLATIONS = {
    # --- le motif, quand il peut nommer -------------------------------------
    'nc.blocker.actions-one-named': (
        "1 action est encore ouverte : {$names}. Terminez-la avant de résoudre cet écart.",
        '1 action is still open: {$names}. Complete it before resolving this non-conformity.',
        '1 acción sigue abierta: {$names}. Termínela antes de resolver esta no conformidad.',
        'لا يزال إجراء واحد مفتوحًا: {$names}. أكمله قبل حل حالة عدم المطابقة هذه.',
        '未完了のアクションが1件あります：{$names}。この不適合を解決する前に完了してください。',
        '仍有 1 项措施未完成：{$names}。请先完成后再解决该不合格项。'),
    'nc.blocker.actions-many-named': (
        "{$count} actions sont encore ouvertes : {$names}. Terminez-les avant de résoudre cet écart.",
        '{$count} actions are still open: {$names}. Complete them before resolving this non-conformity.',
        '{$count} acciones siguen abiertas: {$names}. Termínelas antes de resolver esta no conformidad.',
        'لا تزال {$count} إجراءات مفتوحة: {$names}. أكملها قبل حل حالة عدم المطابقة هذه.',
        '未完了のアクションが{$count}件あります：{$names}。この不適合を解決する前に完了してください。',
        '仍有 {$count} 项措施未完成：{$names}。请先完成后再解决该不合格项。'),

    # --- de quoi citer et enumerer ------------------------------------------
    'nc.blocker.action-quoted': (
        "« {$title} »",
        '"{$title}"',
        '«{$title}»',
        '«{$title}»',
        '「{$title}」',
        '“{$title}”'),
    'nc.blocker.actions-other-one': (
        '1 autre',
        '1 other',
        '1 más',
        'إجراء آخر',
        '他1件',
        '另 1 项'),
    'nc.blocker.actions-others': (
        '{$count} autres',
        '{$count} others',
        '{$count} más',
        '{$count} أخرى',
        '他{$count}件',
        '另 {$count} 项'),
    'nc.blocker.list-and': (
        '{$head} et {$last}',
        '{$head} and {$last}',
        '{$head} y {$last}',
        '{$head} و{$last}',
        '{$head}、{$last}',
        '{$head}和{$last}'),
}
