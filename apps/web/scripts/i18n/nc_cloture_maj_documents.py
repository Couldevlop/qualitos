# -*- coding: utf-8 -*-
"""Table i18n - la cloture demande si le document impacte a bien ete mis a jour.

On pouvait clore un ecart en declarant un impact sur le PFMEA ou le plan de
surveillance sans que ni l'un ni l'autre ait bouge : le verrou ne tenait que
sur une proposition de revision EN ATTENTE, et repondre « oui » n'en cree
aucune. A chaque « oui » repond desormais une seconde question, et c'est
« non » qui retient la cloture.
id: (fr, en, es, ar, ja, zh)."""

TRANSLATIONS = {
    'nc.close.pfmea-updated-legend': (
        'Le PFMEA a-t-il été mis à jour ?',
        'Has the PFMEA been updated?',
        '¿Se ha actualizado el AMFE?',
        'هل تم تحديث تحليل أنماط الإخفاق وآثارها؟',
        'PFMEA は更新されましたか？',
        'PFMEA 是否已更新？'),
    'nc.close.control-plan-updated-legend': (
        'Le plan de surveillance a-t-il été mis à jour ?',
        'Has the control plan been updated?',
        '¿Se ha actualizado el plan de control?',
        'هل تم تحديث خطة المراقبة؟',
        'コントロールプランは更新されましたか？',
        '控制计划是否已更新？'),
    'nc.close.requires-update': (
        "La mise à jour du document désigné devient exigible : l'écart ne se clôra"
        " pas tant qu'elle n'aura pas été faite, puis déclarée ici.",
        'Updating the named document becomes mandatory: the non-conformity will not'
        ' close until it has been done, then declared here.',
        'La actualización del documento indicado pasa a ser obligatoria: la desviación'
        ' no se cerrará mientras no se haya hecho y declarado aquí.',
        'يصبح تحديث المستند المذكور إلزاميًا: لن يُغلق عدم المطابقة قبل إنجازه ثم الإقرار به هنا.',
        '指定された文書の更新が必須になります。更新し、ここで申告するまで不適合は閉じられません。',
        '指定文件的更新成为强制项：在完成更新并在此声明之前，不符合项不会关闭。'),
    'nc.blocker.pfmea-update': (
        "Cet écart a été déclaré impactant le PFMEA du produit, sans que celui-ci ait"
        " été mis à jour. Mettez le PFMEA à jour, puis déclarez-le à la clôture — ou"
        " corrigez la réponse si le PFMEA n'était pas en cause.",
        'This non-conformity was declared as affecting the product PFMEA, which has not'
        ' been updated. Update the PFMEA, then declare it at closure — or correct the'
        ' answer if the PFMEA was not involved.',
        'Esta desviación se declaró con impacto en el AMFE del producto, sin que este se'
        ' haya actualizado. Actualice el AMFE y declárelo al cierre, o corrija la'
        ' respuesta si el AMFE no estaba implicado.',
        'أُعلن أن عدم المطابقة هذا يؤثر على تحليل أنماط الإخفاق للمنتج دون تحديثه. حدِّث التحليل ثم'
        ' أقرّ بذلك عند الإغلاق، أو صحِّح الإجابة إن لم يكن معنيًا.',
        'この不適合は製品 PFMEA に影響すると申告されましたが、PFMEA は更新されていません。'
        'PFMEA を更新し、クローズ時に申告してください。該当しない場合は回答を訂正してください。',
        '此不符合项被声明影响产品 PFMEA，但 PFMEA 尚未更新。请更新 PFMEA 并在关闭时声明；'
        '若 PFMEA 并不涉及，请更正答案。'),
    'nc.blocker.control-plan-update': (
        "Cet écart a été déclaré impactant le plan de surveillance, sans que celui-ci ait"
        " été mis à jour. Mettez le plan à jour, puis déclarez-le à la clôture — ou"
        " corrigez la réponse si le plan n'était pas en cause.",
        'This non-conformity was declared as affecting the control plan, which has not'
        ' been updated. Update the plan, then declare it at closure — or correct the'
        ' answer if the plan was not involved.',
        'Esta desviación se declaró con impacto en el plan de control, sin que este se'
        ' haya actualizado. Actualice el plan y declárelo al cierre, o corrija la'
        ' respuesta si el plan no estaba implicado.',
        'أُعلن أن عدم المطابقة هذا يؤثر على خطة المراقبة دون تحديثها. حدِّث الخطة ثم أقرّ بذلك عند'
        ' الإغلاق، أو صحِّح الإجابة إن لم تكن معنية.',
        'この不適合はコントロールプランに影響すると申告されましたが、更新されていません。'
        'プランを更新し、クローズ時に申告してください。該当しない場合は回答を訂正してください。',
        '此不符合项被声明影响控制计划，但控制计划尚未更新。请更新控制计划并在关闭时声明；'
        '若控制计划并不涉及，请更正答案。'),
}
