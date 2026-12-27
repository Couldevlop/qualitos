# -*- coding: utf-8 -*-
"""Table i18n - panneau d'une etape PDCA selon sa phase (SS3.1, ADR 0178).

Libelles repris de la maquette docs/PDCA. id: (fr, en, es, ar, ja, zh).
"""

TRANSLATIONS = {
    'pdca.panel.assignee': ('Responsable', 'Person in charge', 'Responsable', 'المسؤول', '担当者', '负责人'),
    'pdca.panel.assignee-placeholder': ('À choisir', 'To be chosen', 'Por elegir', 'يُحدَّد لاحقاً', '選択してください', '待选择'),
    'pdca.panel.main-cause': ('Cause principale', 'Main cause', 'Causa principal', 'السبب الرئيسي', '主な原因', '主要原因'),
    'pdca.panel.comments': ('Commentaires', 'Comments', 'Comentarios', 'التعليقات', 'コメント', '备注'),
    'pdca.panel.comments-placeholder': (
        'Ajouter un commentaire…', 'Add a comment…', 'Añadir un comentario…', 'إضافة تعليق…', 'コメントを追加…', '添加备注…'),
    'pdca.panel.action-taken': ('Action réalisée', 'Action taken', 'Acción realizada', 'الإجراء المنجز', '実施した処置', '已执行的措施'),
    'pdca.panel.implemented-on': (
        'Date de mise en place', 'Implementation date', 'Fecha de implantación', 'تاريخ التنفيذ', '実施日', '实施日期'),
    'pdca.panel.range': ('Départ → cible', 'Start → target', 'Inicio → objetivo', 'البداية ← الهدف', '開始値 → 目標値', '起始值 → 目标值'),
    'pdca.panel.baseline': ('Départ', 'Start', 'Inicio', 'البداية', '開始値', '起始值'),
    'pdca.panel.target': ('Cible', 'Target', 'Objetivo', 'الهدف', '目標値', '目标值'),
    'pdca.panel.unit': ('Unité', 'Unit', 'Unidad', 'الوحدة', '単位', '单位'),
    'pdca.panel.measured': ('Valeur mesurée', 'Measured value', 'Valor medido', 'القيمة المقيسة', '測定値', '测量值'),
    'pdca.panel.measured-placeholder': ('À saisir', 'To be entered', 'Por introducir', 'يُدخل لاحقاً', '入力してください', '待填写'),
    'pdca.panel.measured-placeholder-unit': (
        'À saisir ({$unit})', 'To be entered ({$unit})', 'Por introducir ({$unit})', 'يُدخل لاحقاً ({$unit})',
        '入力してください（{$unit}）', '待填写（{$unit}）'),
    'pdca.panel.measure-invalid': (
        'Un nombre est attendu, avec quatre décimales au plus.',
        'A number is expected, with at most four decimals.',
        'Se espera un número, con cuatro decimales como máximo.',
        'يُنتظر رقم بأربع منازل عشرية كحد أقصى.',
        '小数点以下4桁までの数値を入力してください。',
        '请输入数字，最多四位小数。'),
    'pdca.panel.result-reached': (
        'Résultat : atteint', 'Result: reached', 'Resultado: alcanzado', 'النتيجة: تحقق الهدف', '結果：達成', '结果：已达成'),
    'pdca.panel.result-not-reached': (
        'Résultat : non atteint', 'Result: not reached', 'Resultado: no alcanzado', 'النتيجة: لم يتحقق الهدف',
        '結果：未達成', '结果：未达成'),
    'pdca.panel.result-pending': (
        'Résultat : en attente de mesure', 'Result: awaiting measurement', 'Resultado: a la espera de medición',
        'النتيجة: في انتظار القياس', '結果：測定待ち', '结果：等待测量'),
    'pdca.panel.decision': ('Décision', 'Decision', 'Decisión', 'القرار', '決定', '决定'),
    'pdca.panel.decision-empty': (
        'Standardiser / Ajuster / Abandonner', 'Standardise / Adjust / Abandon', 'Estandarizar / Ajustar / Abandonar',
        'توحيد / تعديل / تخلٍّ', '標準化 / 調整 / 中止', '标准化 / 调整 / 放弃'),
    'pdca.panel.decision-standardize': ('Standardiser', 'Standardise', 'Estandarizar', 'توحيد', '標準化', '标准化'),
    'pdca.panel.decision-adjust': ('Ajuster', 'Adjust', 'Ajustar', 'تعديل', '調整', '调整'),
    'pdca.panel.decision-abandon': ('Abandonner', 'Abandon', 'Abandonar', 'تخلٍّ', '中止', '放弃'),
    'pdca.panel.follow-up': ('Suite à donner', 'Follow-up', 'Seguimiento', 'المتابعة', '今後の対応', '后续措施'),
    'pdca.panel.attach': ('Joindre documents', 'Attach documents', 'Adjuntar documentos', 'إرفاق مستندات', '文書を添付', '附加文件'),
    'pdca.panel.read-only': (
        'Cycle terminé ou annulé : cette étape se consulte, elle ne se modifie plus.',
        'Cycle completed or cancelled: this step can be read but no longer changed.',
        'Ciclo terminado o cancelado: esta etapa se consulta, ya no se modifica.',
        'الدورة منتهية أو ملغاة: يمكن الاطلاع على هذه الخطوة ولا يمكن تعديلها.',
        'サイクルは完了または中止されています。このステップは閲覧のみ可能です。',
        '循环已完成或已取消：此步骤只能查看，不能再修改。'),
    'pdca.panel.invalid': (
        "Une valeur saisie n'est pas valide : corrigez-la avant d'enregistrer.",
        'A value entered is not valid: correct it before saving.',
        'Un valor introducido no es válido: corríjalo antes de guardar.',
        'إحدى القيم المدخلة غير صالحة: صحّحها قبل الحفظ.',
        '入力値に誤りがあります。修正してから保存してください。',
        '输入的某个值无效：请更正后再保存。'),
    'pdca.panel.saved': ('Étape enregistrée.', 'Step saved.', 'Etapa guardada.', 'تم حفظ الخطوة.', 'ステップを保存しました。', '步骤已保存。'),
    'pdca.panel.save-error': (
        "Échec de l'enregistrement.", 'Could not save.', 'No se pudo guardar.', 'تعذّر الحفظ.', '保存できませんでした。', '保存失败。'),
    'pdca.panel.save-kept': (
        '{$reason} Votre saisie est conservée.', '{$reason} Your input has been kept.', '{$reason} Se conserva lo introducido.',
        '{$reason} تم الاحتفاظ بما أدخلته.', '{$reason} 入力内容は保持されています。', '{$reason} 您的输入已保留。'),
    'pdca.panel.leave-title': (
        'Abandonner la saisie en cours ?', 'Discard the current input?', '¿Descartar lo introducido?',
        'هل تريد التخلي عن الإدخال الحالي؟', '入力中の内容を破棄しますか？', '放弃当前输入？'),
    'pdca.panel.leave-message': (
        'Les modifications de cette étape ne sont pas enregistrées. Elles seront perdues.',
        'The changes to this step have not been saved. They will be lost.',
        'Los cambios de esta etapa no se han guardado. Se perderán.',
        'لم تُحفظ تعديلات هذه الخطوة. ستُفقد.',
        'このステップの変更は保存されていません。変更は失われます。',
        '此步骤的修改尚未保存，将会丢失。'),
    'pdca.panel.leave-confirm': (
        'Abandonner la saisie', 'Discard input', 'Descartar', 'التخلي عن الإدخال', '入力を破棄', '放弃输入'),
    'pdca.panel.leave-cancel': (
        'Continuer la saisie', 'Keep editing', 'Seguir editando', 'متابعة الإدخال', '入力を続ける', '继续输入'),
}
