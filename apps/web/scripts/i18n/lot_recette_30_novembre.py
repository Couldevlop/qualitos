# -*- coding: utf-8 -*-
"""Le lot de recette du 30 novembre : la colonne KPI, et le PFMEA qui se révise.

LA COLONNE « RÉEL » DEVIENT « KPI ». Elle montrait la valeur de la dernière
PÉRIODE de l'objectif — pour un objectif trimestriel, la moyenne de ses trois
mois. Un pilote qui venait de saisir la mesure de décembre y cherchait son
chiffre et lisait une moyenne d'octobre à décembre, sans que rien ne le dise.
La colonne nomme donc ce qu'elle montre, et l'infobulle dit sur quel mois le
relevé porte ainsi que la moyenne qui, elle, fonde le statut.

LE PFMEA SE ROUVRE ET SE REMET EN VIGUEUR depuis la fiche produit, comme le
plan de surveillance : la clôture d'un écart pose la même question des deux
côtés, et seul le plan de surveillance offrait de quoi y répondre.

Les XLF sont GÉNÉRÉS depuis ces tables : ne jamais éditer `src/locale/*.xlf` à
la main, la CI rejoue la génération et refuse toute divergence.

Ordre des langues : fr, en, es, ar, ja, zh.
"""

TRANSLATIONS = {
    # ------------------------------------------- la colonne et son infobulle
    'objectives.column.kpi': ('KPI', 'KPI', 'KPI', 'المؤشر', 'KPI', 'KPI'),
    'objectives.kpi-title-none': (
        "Aucun relevé sur la période observée.",
        'No measurement in the observed period.',
        'Ninguna medición en el período observado.',
        'لا يوجد أي قياس في الفترة المرصودة.',
        '対象期間に測定値がありません。',
        '所观察期间内没有测量值。'),
    'objectives.kpi-title-month': (
        "Relevé de {$month}.",
        'Measurement for {$month}.',
        'Medición de {$month}.',
        'قياس {$month}.',
        '{$month} の測定値です。',
        '{$month} 的测量值。'),
    'objectives.kpi-title-month-and-period': (
        "Relevé de {$month}. Le statut et l'écart portent sur la période de l'objectif, "
        "dont la moyenne est {$average}.",
        'Measurement for {$month}. The status and the deviation are based on the '
        "objective's period, whose average is {$average}.",
        'Medición de {$month}. El estado y la desviación se basan en el período del '
        'objetivo, cuya media es {$average}.',
        'قياس {$month}. تستند الحالة والفارق إلى فترة الهدف، التي يبلغ متوسطها {$average}.',
        '{$month} の測定値です。状態と乖離は目標の期間に基づき、その平均は {$average} です。',
        '{$month} 的测量值。状态与偏差以目标周期为准，该周期的平均值为 {$average}。'),

    # ------------------------------- le PFMEA se révise depuis la fiche produit
    'pfmea.open-revision': (
        'Ouvrir une révision', 'Open a revision', 'Abrir una revisión',
        'فتح مراجعة', '改訂を開く', '开启修订'),
    'pfmea.revision-failed': (
        "Ouverture de révision impossible.", 'Could not open a revision.',
        'No se ha podido abrir la revisión.', 'تعذّر فتح مراجعة.',
        '改訂を開けませんでした。', '无法开启修订。'),
    'pfmea.approve': ('Approuver', 'Approve', 'Aprobar', 'اعتماد', '承認', '批准'),
    'pfmea.approve-failed': (
        'Approbation impossible.', 'Could not approve.', 'No se ha podido aprobar.',
        'تعذّر الاعتماد.', '承認できませんでした。', '无法批准。'),
}
