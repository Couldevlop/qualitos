# -*- coding: utf-8 -*-
"""Table i18n - ce qui s'oppose a l'avancement d'un ecart, dit AVANT le clic.

Le refus existait et il etait juste : on ne resout pas un ecart dont les
actions courent encore, on ne le clot pas avant le verdict d'efficacite de son
dossier. Mais il n'arrivait qu'apres le clic, sous la forme d'un 409 portant
une phrase anglaise construite par le service -- et le bouton eteint ne disait
rien de ce qu'il fallait faire. Chaque phrase nomme donc LE GESTE qui debloque.

id: (fr, en, es, ar, ja, zh)
"""

TRANSLATIONS = {
    # --- le titre du bloc, selon l'etape ------------------------------------
    'nc.detail.blockers-resolve': (
        "Cet écart ne peut pas encore être résolu",
        'This non-conformity cannot be resolved yet',
        'Esta no conformidad aún no puede resolverse',
        'لا يمكن حل عدم المطابقة هذا بعد',
        'この不適合はまだ解決できません',
        '该不合格项尚不能解决'),
    'nc.detail.blockers-close': (
        "Cet écart ne peut pas encore être clôturé",
        'This non-conformity cannot be closed yet',
        'Esta no conformidad aún no puede cerrarse',
        'لا يمكن إغلاق عدم المطابقة هذا بعد',
        'この不適合はまだ閉じられません',
        '该不合格项尚不能关闭'),

    # --- resoudre : des actions restent a mener -----------------------------
    'nc.blocker.actions-one': (
        "1 action est encore ouverte : terminez-la avant de résoudre cet écart.",
        '1 action is still open, please close it before resolving the NC.',
        '1 acción sigue abierta: ciérrela antes de resolver esta no conformidad.',
        'لا يزال إجراء واحد مفتوحًا: أغلقه قبل حل عدم المطابقة هذا.',
        '処置が 1 件未完了です。この不適合を解決する前に完了してください。',
        '仍有 1 项措施未完成：解决该不合格项前请先完成它。'),
    'nc.blocker.actions-many': (
        "{$count} actions sont encore ouvertes : terminez-les avant de résoudre cet écart.",
        '{$count} actions are still open, please close them before resolving the NC.',
        '{$count} acciones siguen abiertas: ciérrelas antes de resolver esta no conformidad.',
        'لا تزال {$count} من الإجراءات مفتوحة: أغلقها قبل حل عدم المطابقة هذا.',
        '処置が {$count} 件未完了です。この不適合を解決する前に完了してください。',
        '仍有 {$count} 项措施未完成：解决该不合格项前请先完成它们。'),

    # --- clore : des actions ne sont pas closes ------------------------------
    # La VERIFICATION N'Y FIGURE PLUS (ADR 0147). Elle se mesure un a deux mois
    # apres le geste ; l'annoncer ici demandait d'attendre tout ce temps pour
    # clore un ecart dont le traitement etait fini.
    # ET LE GESTE EST CELUI QUI DEBLOQUE. « Cloturez-la » envoyait dans le mur :
    # une action dont le geste est fait ne se cloture pas tant que l'ecart court
    # encore, et le clic repondait « 1 non-conformite liee est encore ouverte ».
    # C'est la RESOLUTION de l'ecart qui les cloture (ADR 0147).
    'nc.blocker.cases-one': (
        "1 action n'est pas encore clôturée. Résolvez cet écart : une action dont le geste est fait se clôture alors d'elle-même.",
        "1 action is not closed yet. Resolve this non-conformity: an action whose work is done then closes by itself.",
        '1 acción aún no está cerrada. Resuelva esta no conformidad: una acción ya ejecutada se cierra entonces por sí sola.',
        'هناك إجراء واحد لم يُغلق بعد. عالج عدم المطابقة هذا: الإجراء المنجَز يُغلق حينئذ تلقائيًا.',
        '処置が 1 件、まだクローズされていません。この不適合を解決してください。実施済みの処置はその時点で自動的にクローズされます。',
        '有 1 项措施尚未关闭。请先解决该不合格项：已执行完的措施届时会自行关闭。'),
    'nc.blocker.cases-many': (
        "{$count} actions ne sont pas encore clôturées. Résolvez cet écart : une action dont le geste est fait se clôture alors d'elle-même.",
        "{$count} actions are not closed yet. Resolve this non-conformity: an action whose work is done then closes by itself.",
        '{$count} acciones aún no están cerradas. Resuelva esta no conformidad: una acción ya ejecutada se cierra entonces por sí sola.',
        'هناك {$count} من الإجراءات لم تُغلق بعد. عالج عدم المطابقة هذا: الإجراء المنجَز يُغلق حينئذ تلقائيًا.',
        '処置が {$count} 件、まだクローズされていません。この不適合を解決してください。実施済みの処置はその時点で自動的にクローズされます。',
        '有 {$count} 项措施尚未关闭。请先解决该不合格项：已执行完的措施届时会自行关闭。'),

    # --- code inconnu : serveur plus recent que l'ecran ---------------------
    'nc.blocker.unknown': (
        "Un prérequis n'est pas satisfait sur cet écart.",
        'A prerequisite is not met on this non-conformity.',
        'No se cumple un requisito previo en esta no conformidad.',
        'هناك شرط مسبق غير مستوفى على عدم المطابقة هذا.',
        'この不適合では前提条件が満たされていません。',
        '该不合格项的某项前提条件未满足。'),
}
