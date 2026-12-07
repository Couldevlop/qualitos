# -*- coding: utf-8 -*-
"""Ce qu'un dossier né d'un objectif qualité dit de lui-même (ADR 0133, ADR 0148).

Deux choses s'y lisaient mal.

LA RÉFÉRENCE DE SOURCE était affichée brute : « objective:ec9170fd-d016-42f4-
a5f1-7c0730126be5:CRITICAL:2026-12-01T00:00:00Z ». C'est une clé de liaison,
pas une phrase. On n'en garde que ce qui se lit — le niveau atteint et la
période — et la clé reste intacte en base.

LE MOTIF QU'ON NE PEUT PAS LEVER n'était pas nommé : le serveur émet
`OBJECTIVE_RECOVERY_PENDING` depuis l'ADR 0133, l'écran ne le connaissait pas
et retombait sur « Un prérequis de clôture n'est pas satisfait ». Le seul
obstacle qui demande d'ATTENDRE plutôt que d'agir était aussi le seul muet.

Les XLF sont GÉNÉRÉS depuis ces tables : ne jamais éditer `src/locale/*.xlf` à
la main, la CI rejoue la génération et refuse toute divergence.

Ordre des langues : fr, en, es, ar, ja, zh.
"""

TRANSLATIONS = {
    # ------------------------------------------- la référence, rendue lisible
    'capa.source.objective-level-critical': (
        'niveau critique', 'critical level', 'nivel crítico',
        'مستوى حرج', '重大レベル', '严重级别'),
    'capa.source.objective-level-warning': (
        'niveau alerte', 'warning level', 'nivel de alerta',
        'مستوى تنبيه', '警告レベル', '预警级别'),
    # « période » sans préposition : la fenêtre peut s'écrire « octobre 2026 »
    # comme « octobre – décembre 2026 », et aucune élision française ne tient
    # devant les deux (« de octobre » est fautif, « d'octobre – décembre » l'est
    # tout autant).
    'capa.source.objective-ref': (
        '{$level}, période {$period}',
        '{$level}, period {$period}',
        '{$level}, período {$period}',
        '{$level}، فترة {$period}',
        '{$level}、対象期間 {$period}',
        '{$level}，{$period} 期间'),

    # --------------------------------- le motif qui demande d'attendre
    'capa.blocker.objective-recovery-one': (
        "Dossier né d'un objectif qualité : son efficacité est le retour du KPI sous la "
        "cible. Il reste 1 période à tenir.",
        'Case born of a quality objective: its effectiveness is the KPI returning to '
        'target. 1 period remains to be held.',
        'Caso nacido de un objetivo de calidad: su eficacia es el regreso del KPI al '
        'objetivo. Queda 1 período por mantener.',
        'ملف ناشئ عن هدف جودة: فعاليته هي عودة المؤشر إلى الهدف. تبقّت فترة واحدة.',
        '品質目標から生まれた案件です。有効性とは KPI が目標値に戻ることであり、あと 1 期間を維持する必要があります。',
        '源自质量目标的案件：其有效性是 KPI 回到目标值。还需维持 1 个周期。'),
    'capa.blocker.objective-recovery-many': (
        "Dossier né d'un objectif qualité : son efficacité est le retour du KPI sous la "
        "cible. Il reste {$count} périodes à tenir.",
        'Case born of a quality objective: its effectiveness is the KPI returning to '
        'target. {$count} periods remain to be held.',
        'Caso nacido de un objetivo de calidad: su eficacia es el regreso del KPI al '
        'objetivo. Quedan {$count} períodos por mantener.',
        'ملف ناشئ عن هدف جودة: فعاليته هي عودة المؤشر إلى الهدف. تبقّت {$count} فترات.',
        '品質目標から生まれた案件です。有効性とは KPI が目標値に戻ることであり、あと {$count} 期間を維持する必要があります。',
        '源自质量目标的案件：其有效性是 KPI 回到目标值。还需维持 {$count} 个周期。'),

    # ------------- pourquoi « Efficace » est éteint, dit AVANT le clic
    'capa.action-verification.objective-wait-one': (
        "Ce dossier est né d'un objectif qualité : son efficacité est le retour du KPI "
        "sous la cible, et il reste 1 période à tenir. « Efficace » ne pourra être rendu "
        "qu'ensuite ; un effet nul ou insuffisant, lui, se consigne dès maintenant.",
        "This case was born of a quality objective: its effectiveness is the KPI "
        "returning to target, and 1 period remains to be held. “Effective” can only be "
        "recorded afterwards; a null or insufficient effect can be recorded now.",
        'Este caso nació de un objetivo de calidad: su eficacia es el regreso del KPI al '
        'objetivo, y queda 1 período por mantener. «Eficaz» solo podrá emitirse después; '
        'un efecto nulo o insuficiente puede consignarse ya.',
        'نشأ هذا الملف عن هدف جودة: فعاليته هي عودة المؤشر إلى الهدف، وتبقّت فترة واحدة. '
        'لا يمكن إصدار «فعّال» إلا بعدها؛ أما الأثر المعدوم أو غير الكافي فيُسجَّل الآن.',
        'この案件は品質目標から生まれました。有効性とは KPI が目標値に戻ることであり、あと 1 期間を維持する必要があります。'
        '「有効」はその後にのみ判定できます。効果なし・不十分は、今すぐ記録できます。',
        '该案件源自质量目标：其有效性是 KPI 回到目标值，还需维持 1 个周期。'
        '“有效”只能在之后作出；而无效或不足的效果，现在即可记录。'),
    'capa.action-verification.objective-wait-many': (
        "Ce dossier est né d'un objectif qualité : son efficacité est le retour du KPI "
        "sous la cible, et il reste {$INTERPOLATION} périodes à tenir. « Efficace » ne "
        "pourra être rendu qu'ensuite ; un effet nul ou insuffisant, lui, se consigne dès "
        "maintenant.",
        "This case was born of a quality objective: its effectiveness is the KPI "
        "returning to target, and {$INTERPOLATION} periods remain to be held. "
        "“Effective” can only be recorded afterwards; a null or insufficient effect can "
        "be recorded now.",
        'Este caso nació de un objetivo de calidad: su eficacia es el regreso del KPI al '
        'objetivo, y quedan {$INTERPOLATION} períodos por mantener. «Eficaz» solo podrá '
        'emitirse después; un efecto nulo o insuficiente puede consignarse ya.',
        'نشأ هذا الملف عن هدف جودة: فعاليته هي عودة المؤشر إلى الهدف، وتبقّت '
        '{$INTERPOLATION} فترات. لا يمكن إصدار «فعّال» إلا بعدها؛ أما الأثر المعدوم أو غير '
        'الكافي فيُسجَّل الآن.',
        'この案件は品質目標から生まれました。有効性とは KPI が目標値に戻ることであり、あと {$INTERPOLATION} 期間を維持する'
        '必要があります。「有効」はその後にのみ判定できます。効果なし・不十分は、今すぐ記録できます。',
        '该案件源自质量目标：其有效性是 KPI 回到目标值，还需维持 {$INTERPOLATION} 个周期。'
        '“有效”只能在之后作出；而无效或不足的效果，现在即可记录。'),
}
