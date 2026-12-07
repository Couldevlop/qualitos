# -*- coding: utf-8 -*-
"""Table i18n - mesure par récidive déclarée (onglet « Mesure par récidive »).

id: (fr, en, es, ar, ja, zh)
"""

TRANSLATIONS = {
    'capa.recurrence.declared-section': (
        'Récidives déclarées',
        'Declared recurrences',
        'Recurrencias declaradas',
        'التكرارات المعلنة',
        '宣言された再発',
        '已申明的复发',
    ),
    'capa.recurrence.declared-intro': (
        "Une récidive née AVANT la clôture ne met pas la CAPA en cause : la pièce "
        "existait déjà, avec son défaut. Née APRÈS, elle établit que la CAPA n'a pas "
        "tenu. C'est le jour de FABRICATION du produit qui tranche, saisi au moment de "
        "déclarer la récidive.",
        'A recurrence born BEFORE closure does not call the CAPA into question: the part '
        'already existed, with its defect. Born AFTER, it establishes that the CAPA did '
        'not hold. The MANUFACTURING date of the product decides, recorded when the '
        'recurrence is declared.',
        'Una recurrencia nacida ANTES del cierre no cuestiona la CAPA: la pieza ya '
        'existía, con su defecto. Nacida DESPUÉS, establece que la CAPA no se sostuvo. '
        'Decide la fecha de FABRICACIÓN del producto.',
        'التكرار الذي نشأ قبل الإغلاق لا يشكّك في الإجراء التصحيحي؛ أما الذي نشأ بعده '
        'فيثبت أنه لم يصمد. تاريخ التصنيع هو الفاصل.',
        '閉鎖前に生じた再発はCAPAを問いません。部品は欠陥とともに既に存在していました。'
        '閉鎖後に生じた再発はCAPAが維持されなかったことを示します。判断するのは製造日です。',
        '在关闭之前产生的复发不构成对CAPA的质疑：零件连同缺陷已经存在。'
        '在关闭之后产生的复发则表明CAPA未能奏效。由产品的制造日期决定。',
    ),
    'capa.recurrence.loading': (
        'Lecture des récidives…',
        'Loading recurrences…',
        'Cargando recurrencias…',
        'جارٍ تحميل التكرارات…',
        '再発を読み込み中…',
        '正在读取复发…',
    ),
    'capa.recurrence.empty': (
        "Aucune CAPA n'a encore été déclarée efficace : il n'y a rien à démentir.",
        'No CAPA has been declared effective yet: there is nothing to contradict.',
        'Ninguna CAPA se ha declarado eficaz todavía: no hay nada que desmentir.',
        'لم يُعلن أي إجراء تصحيحي فعّالًا بعد؛ لا شيء يمكن نقضه.',
        '有効と宣言されたCAPAはまだありません。覆すものがありません。',
        '尚无CAPA被宣告为有效：没有可被否定的内容。',
    ),
    'capa.recurrence.col-closed': (
        'Clôturée le', 'Closed on', 'Cerrada el',
        'أُغلقت في', '閉鎖日', '关闭日期',
    ),
    'capa.recurrence.not-closed': (
        'Pas encore clôturée', 'Not closed yet', 'Aún no cerrada',
        'لم تُغلق بعد', 'まだ閉鎖されていません', '尚未关闭',
    ),
    'capa.recurrence.col-count': (
        'Récidives', 'Recurrences', 'Recurrencias',
        'التكرارات', '再発', '复发',
    ),
    'capa.recurrence.col-timing': (
        'Née avant / après la clôture',
        'Recur. before / after CAPA closure',
        'Recurrencia antes / después del cierre',
        'التكرار قبل / بعد الإغلاق',
        '閉鎖前／閉鎖後の再発',
        '关闭前／关闭后的复发',
    ),
    'capa.recurrence.before-closure': (
        '☒ avant', '☒ before', '☒ antes',
        '☒ قبل', '☒ 閉鎖前', '☒ 关闭前',
    ),
    'capa.recurrence.after-closure': (
        '☒ après', '☒ after', '☒ después',
        '☒ بعد', '☒ 閉鎖後', '☒ 关闭后',
    ),
    'capa.recurrence.no-timing': (
        '—', '—', '—', '—', '—', '—',
    ),
    'capa.recurrence.col-capa': (
        'CAPA', 'CAPA', 'CAPA',
        'الإجراء التصحيحي', 'CAPA', 'CAPA',
    ),
    'capa.recurrence.col-source-nc': (
        "Écart d'origine", 'Linked Ext NC', 'Desviación de origen',
        'الحالة الأصلية', '元の不適合', '源不符项',
    ),
    'capa.recurrence.no-source-nc': (
        "Née d'un audit ou d'un risque",
        'Born of an audit or a risk',
        'Nacida de una auditoría o de un riesgo',
        'نشأت من تدقيق أو من خطر',
        '監査またはリスクから生じたもの',
        '源自审核或风险',
    ),
    'capa.recurrence.col-recurrent-ncs': (
        'Écarts récidivants', 'Recurrent NCs', 'Desviaciones recurrentes',
        'الحالات المتكررة', '再発した不適合', '复发的不符项',
    ),
    'capa.recurrence.manufactured': (
        'fabriqué le', 'manufactured on', 'fabricado el',
        'صُنع في', '製造日', '制造于',
    ),
    'capa.recurrence.no-manufactured': (
        '· sans date de fabrication',
        '· no manufacturing date',
        '· sin fecha de fabricación',
        '· بدون تاريخ تصنيع',
        '· 製造日なし',
        '· 无制造日期',
    ),
    'capa.recurrence.declared-count': (
        'déclarées :', 'declared:', 'declaradas:',
        'المعلنة:', '宣言：', '已申明：',
    ),
    'capa.recurrence.none': (
        'Aucune', 'None', 'Ninguna',
        'لا شيء', 'なし', '无',
    ),
    'capa.recurrence.col-confirm': (
        "Confirmer l'efficacité", 'Confirm effectiveness', 'Confirmar la eficacia',
        'تأكيد الفعالية', '有効性の確認', '确认有效性',
    ),
    'capa.recurrence.yes': (
        'Oui', 'Yes', 'Sí', 'نعم', 'はい', '是',
    ),
    'capa.recurrence.no': (
        'Non', 'No', 'No', 'لا', 'いいえ', '否',
    ),
    'capa.recurrence.becomes-ineffective': (
        "Répondre « non » rend l'évaluation « inefficace ».",
        'Answering "no" makes the evaluation "ineffective".',
        'Responder «no» hace que la evaluación sea «ineficaz».',
        'الإجابة بـ«لا» تجعل التقييم «غير فعّال».',
        '「いいえ」と答えると評価は「無効」になります。',
        '回答“否”会使评估成为“无效”。',
    ),
    'capa.recurrence.not-recordable': (
        "Le verdict ne s'enregistre que sur un dossier résolu ou clos.",
        'The verdict can only be recorded on a resolved or closed case.',
        'El veredicto solo se registra en un caso resuelto o cerrado.',
        'لا يُسجَّل الحكم إلا على ملف محلول أو مغلق.',
        '判定は解決済みまたは閉鎖済みの案件にのみ記録できます。',
        '只能在已解决或已关闭的案件上记录裁定。',
    ),
    'capa.recurrence.confirmed': (
        'Efficacité enregistrée.',
        'Effectiveness recorded.',
        'Eficacia registrada.',
        'تم تسجيل الفعالية.',
        '有効性を記録しました。',
        '已记录有效性。',
    ),
    'capa.recurrence.confirm-failed': (
        'Cette réponse a été refusée.',
        'This answer was refused.',
        'Esta respuesta fue rechazada.',
        'تم رفض هذه الإجابة.',
        'この回答は拒否されました。',
        '此回答已被拒绝。',
    ),
    'capa.recurrence.load-failed': (
        'Impossible de charger la mesure par récidive.',
        'The recurrence measurement could not be loaded.',
        'No se pudo cargar la medición por recurrencia.',
        'تعذّر تحميل القياس بالتكرار.',
        '再発による測定を読み込めませんでした。',
        '无法加载复发度量。',
    ),
}
