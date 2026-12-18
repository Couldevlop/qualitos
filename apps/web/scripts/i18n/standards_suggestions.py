# -*- coding: utf-8 -*-
"""Table i18n — suggestions de rattachement de preuves entre normes (ADR 0165).

id: (fr, en, es, ar, ja, zh).

« Suggéré » n'est pas « prouvé » : une suggestion ne compte dans la conformité
qu'une fois validée par une personne. Les libellés le disent sans détour.
"""

TRANSLATIONS = {
    'nav.standards-suggestions': ('Suggestions de preuves', 'Evidence suggestions', 'Sugerencias de evidencias', 'اقتراحات الأدلة', '証拠の提案', '证据建议'),

    'standards-suggestions.crumb': ('Suggestions de preuves', 'Evidence suggestions', 'Sugerencias de evidencias', 'اقتراحات الأدلة', '証拠の提案', '证据建议'),
    'standards-suggestions.title': ('Suggestions de rattachement de preuves', 'Evidence linking suggestions', 'Sugerencias de vinculación de evidencias', 'اقتراحات ربط الأدلة', '証拠の紐付け提案', '证据关联建议'),
    'standards-suggestions.subtitle': (
        "Des preuves déjà déposées pourraient couvrir des clauses équivalentes d'autres normes. L'IA propose, vous décidez.",
        'Evidence already filed could cover equivalent clauses of other standards. The AI suggests, you decide.',
        'Evidencias ya depositadas podrían cubrir cláusulas equivalentes de otras normas. La IA propone, usted decide.',
        'قد تغطي أدلة مودعة مسبقًا بنودًا مكافئة في معايير أخرى. الذكاء الاصطناعي يقترح، وأنت تقرر.',
        '登録済みの証拠が、他の規格の同等の条項を満たす可能性があります。AI が提案し、判断するのはあなたです。',
        '已提交的证据可能覆盖其他标准中的等效条款。AI 提出建议，由您决定。'),

    'standards-suggestions.filter.label': ('Norme cible', 'Target standard', 'Norma de destino', 'المعيار المستهدف', '対象規格', '目标标准'),
    'standards-suggestions.filter.all': ('Toutes les normes', 'All standards', 'Todas las normas', 'جميع المعايير', 'すべての規格', '所有标准'),

    'standards-suggestions.error.load': ("Les suggestions n'ont pas pu être chargées.", 'The suggestions could not be loaded.', 'No se han podido cargar las sugerencias.', 'تعذّر تحميل الاقتراحات.', '提案を読み込めませんでした。', '无法加载建议。'),
    'standards-suggestions.error.decide': ("La décision n'a pas pu être enregistrée.", 'The decision could not be saved.', 'No se ha podido registrar la decisión.', 'تعذّر تسجيل القرار.', '判断を保存できませんでした。', '无法保存该决定。'),

    'standards-suggestions.counter.pending': ('En attente de validation', 'Awaiting validation', 'Pendientes de validación', 'بانتظار المصادقة', '承認待ち', '待验证'),
    'standards-suggestions.counter.fits': ('Verdict « Convient »', 'Verdict "Fits"', 'Veredicto «Adecuado»', 'الحكم «مناسب»', '判定「適合」', '结论“适用”'),
    'standards-suggestions.counter.partial': ('Verdict « Partiel »', 'Verdict "Partial"', 'Veredicto «Parcial»', 'الحكم «جزئي»', '判定「部分的」', '结论“部分”'),

    'standards-suggestions.compliance.rule': (
        "Une suggestion n'entre pas dans le calcul de conformité tant qu'elle n'est pas validée.",
        'A suggestion is not counted in compliance until it is validated.',
        'Una sugerencia no se tiene en cuenta en el cálculo de conformidad hasta que se valida.',
        'لا يدخل الاقتراح في حساب المطابقة ما لم تتم المصادقة عليه.',
        '提案は承認されるまで適合率の計算に含まれません。',
        '建议在验证之前不计入合规计算。'),
    'standards-suggestions.compliance.proven': ('Prouvé {$INTERPOLATION} %', 'Proven {$INTERPOLATION}%', 'Demostrado {$INTERPOLATION} %', 'مُثبت {$INTERPOLATION}%', '証明済み {$INTERPOLATION}%', '已证明 {$INTERPOLATION}%'),
    'standards-suggestions.compliance.pending': (
        ' · suggéré en attente : +{$INTERPOLATION} points possibles',
        ' · pending suggestions: +{$INTERPOLATION} possible points',
        ' · sugerido pendiente: +{$INTERPOLATION} puntos posibles',
        ' · مقترح قيد الانتظار: +{$INTERPOLATION} نقاط ممكنة',
        ' · 保留中の提案：+{$INTERPOLATION} ポイントの可能性',
        ' · 待定建议：可能 +{$INTERPOLATION} 个百分点'),

    'standards-suggestions.list.title': ('Suggestions', 'Suggestions', 'Sugerencias', 'الاقتراحات', '提案', '建议'),
    'standards-suggestions.list.empty': ('Aucune suggestion dans cet onglet.', 'No suggestion in this tab.', 'No hay sugerencias en esta pestaña.', 'لا توجد اقتراحات في هذا التبويب.', 'このタブに提案はありません。', '此标签页中没有建议。'),
    'standards-suggestions.tab.pending': ('En attente ({$INTERPOLATION})', 'Pending ({$INTERPOLATION})', 'Pendientes ({$INTERPOLATION})', 'قيد الانتظار ({$INTERPOLATION})', '保留中（{$INTERPOLATION}）', '待处理（{$INTERPOLATION}）'),
    'standards-suggestions.tab.validated': ('Validées', 'Validated', 'Validadas', 'تمت المصادقة عليها', '承認済み', '已验证'),
    'standards-suggestions.tab.refused': ('Refusées', 'Refused', 'Rechazadas', 'مرفوضة', '却下済み', '已拒绝'),

    'standards-suggestions.too-weak.lead': ('Aucune suggestion pour :', 'No suggestion for:', 'Ninguna sugerencia para:', 'لا يوجد اقتراح لـ:', '提案なし：', '无建议：'),
    'standards-suggestions.too-weak.reason': (
        'Le lien du catalogue est seulement « Liée » : trop faible pour proposer une réutilisation.',
        'The catalogue link is only "Related": too weak to suggest reuse.',
        'El vínculo del catálogo es solo «Relacionada»: demasiado débil para proponer una reutilización.',
        'رابط الفهرس «مرتبط» فقط: أضعف من أن يُقترح إعادة الاستخدام.',
        'カタログのリンクは「関連」のみで、再利用を提案するには弱すぎます。',
        '目录链接仅为“相关”：不足以建议复用。'),

    'standards-suggestions.detail.eyebrow': ('Détail de la suggestion', 'Suggestion details', 'Detalle de la sugerencia', 'تفاصيل الاقتراح', '提案の詳細', '建议详情'),
    'standards-suggestions.detail.poses-on': ('pose sur', 'applied to', 'aplicada a', 'تُطبَّق على', '→ 適用先', '应用于'),
    'standards-suggestions.detail.link': ('Lien catalogue : {$INTERPOLATION}', 'Catalogue link: {$INTERPOLATION}', 'Vínculo del catálogo: {$INTERPOLATION}', 'رابط الفهرس: {$INTERPOLATION}', 'カタログのリンク：{$INTERPOLATION}', '目录链接：{$INTERPOLATION}'),
    'standards-suggestions.detail.confidence': ('Confiance {$INTERPOLATION} %', 'Confidence {$INTERPOLATION}%', 'Confianza {$INTERPOLATION} %', 'الثقة {$INTERPOLATION}%', '信頼度 {$INTERPOLATION}%', '置信度 {$INTERPOLATION}%'),
    'standards-suggestions.detail.verdict': ('Verdict : {$INTERPOLATION}', 'Verdict: {$INTERPOLATION}', 'Veredicto: {$INTERPOLATION}', 'الحكم: {$INTERPOLATION}', '判定：{$INTERPOLATION}', '结论：{$INTERPOLATION}'),
    'standards-suggestions.detail.why': ('Pourquoi', 'Why', 'Por qué', 'لماذا', '理由', '原因'),
    'standards-suggestions.detail.passage': ('Passage du document utilisé', 'Document passage used', 'Pasaje del documento utilizado', 'المقطع المستخدم من الوثيقة', '使用した文書の箇所', '所用文档段落'),
    'standards-suggestions.detail.passage-page': (' · page {$INTERPOLATION}', ' · page {$INTERPOLATION}', ' · página {$INTERPOLATION}', ' · الصفحة {$INTERPOLATION}', ' · {$INTERPOLATION} ページ', ' · 第 {$INTERPOLATION} 页'),
    'standards-suggestions.detail.truncated': (
        'Document long : seule sa première partie a été lue.',
        'Long document: only its first part was read.',
        'Documento largo: solo se ha leído su primera parte.',
        'وثيقة طويلة: لم يُقرأ سوى جزئها الأول.',
        '長い文書のため、冒頭部分のみを読み取りました。',
        '文档较长：仅读取了其前半部分。'),
    'standards-suggestions.detail.missing': ('Ce qui manque', "What's missing", 'Lo que falta', 'ما ينقص', '不足している点', '缺少的内容'),
    'standards-suggestions.detail.trace': (
        'Chaque décision est tracée : qui, quand, motif, version du document.',
        'Every decision is recorded: who, when, reason, document version.',
        'Cada decisión queda registrada: quién, cuándo, motivo, versión del documento.',
        'يُسجَّل كل قرار: مَن، ومتى، والسبب، وإصدار الوثيقة.',
        'すべての判断が記録されます：誰が、いつ、理由、文書の版。',
        '每项决定均有记录：谁、何时、原因、文档版本。'),

    'standards-suggestions.decision.accepted': ('Acceptée le {$INTERPOLATION}', 'Accepted on {$INTERPOLATION}', 'Aceptada el {$INTERPOLATION}', 'قُبلت في {$INTERPOLATION}', '{$INTERPOLATION} に承認', '于 {$INTERPOLATION} 接受'),
    'standards-suggestions.decision.partial': ('Acceptée comme partielle le {$INTERPOLATION}', 'Accepted as partial on {$INTERPOLATION}', 'Aceptada como parcial el {$INTERPOLATION}', 'قُبلت كجزئية في {$INTERPOLATION}', '{$INTERPOLATION} に部分的として承認', '于 {$INTERPOLATION} 作为部分接受'),
    'standards-suggestions.decision.refused': ('Refusée le {$INTERPOLATION} — {$INTERPOLATION_1}', 'Refused on {$INTERPOLATION} — {$INTERPOLATION_1}', 'Rechazada el {$INTERPOLATION} — {$INTERPOLATION_1}', 'رُفضت في {$INTERPOLATION} — {$INTERPOLATION_1}', '{$INTERPOLATION} に却下 — {$INTERPOLATION_1}', '于 {$INTERPOLATION} 拒绝 — {$INTERPOLATION_1}'),

    'standards-suggestions.action.accept': ('Accepter', 'Accept', 'Aceptar', 'قبول', '承認', '接受'),
    'standards-suggestions.action.accept-partial': ('Accepter comme partielle', 'Accept as partial', 'Aceptar como parcial', 'قبول كجزئية', '部分的として承認', '作为部分接受'),
    'standards-suggestions.action.refusal-label': ('Motif du refus', 'Reason for refusal', 'Motivo del rechazo', 'سبب الرفض', '却下の理由', '拒绝原因'),
    'standards-suggestions.action.refusal-placeholder': ('Motif du refus…', 'Reason for refusal…', 'Motivo del rechazo…', 'سبب الرفض…', '却下の理由…', '拒绝原因…'),
    'standards-suggestions.action.refuse': ('Refuser', 'Refuse', 'Rechazar', 'رفض', '却下', '拒绝'),
    'standards-suggestions.action.open-document': ('Ouvrir le document', 'Open the document', 'Abrir el documento', 'فتح الوثيقة', '文書を開く', '打开文档'),

    'standards-suggestions.done.accepted': ('Suggestion acceptée : la preuve est rattachée.', 'Suggestion accepted: the evidence is linked.', 'Sugerencia aceptada: la evidencia queda vinculada.', 'تم قبول الاقتراح: رُبط الدليل.', '提案を承認しました。証拠が紐付けられました。', '已接受建议：证据已关联。'),
    'standards-suggestions.done.partial': ('Suggestion acceptée comme partielle.', 'Suggestion accepted as partial.', 'Sugerencia aceptada como parcial.', 'تم قبول الاقتراح كجزئي.', '提案を部分的として承認しました。', '已作为部分接受建议。'),
    'standards-suggestions.done.refused': ('Suggestion refusée.', 'Suggestion refused.', 'Sugerencia rechazada.', 'تم رفض الاقتراح.', '提案を却下しました。', '已拒绝建议。'),

    'standards-suggestions.verdict.fits': ('Convient', 'Fits', 'Adecuado', 'مناسب', '適合', '适用'),
    'standards-suggestions.verdict.partial': ('Partiel', 'Partial', 'Parcial', 'جزئي', '部分的', '部分'),
    'standards-suggestions.link.equivalent': ('Équivalente', 'Equivalent', 'Equivalente', 'مكافئ', '同等', '等效'),
    'standards-suggestions.link.covers': ('Couvre', 'Covers', 'Cubre', 'يغطي', '包含', '覆盖'),
    'standards-suggestions.link.related': ('Liée', 'Related', 'Relacionada', 'مرتبط', '関連', '相关'),
    'standards-suggestions.refusal.insufficient': ('Contenu insuffisant', 'Insufficient content', 'Contenido insuficiente', 'محتوى غير كافٍ', '内容不足', '内容不足'),
    'standards-suggestions.refusal.out-of-scope': ('Hors périmètre', 'Out of scope', 'Fuera del alcance', 'خارج النطاق', '対象範囲外', '超出范围'),
    'standards-suggestions.refusal.other': ('Autre', 'Other', 'Otro', 'أخرى', 'その他', '其他'),

    'standards-suggestions.version.published': ('Version publiée', 'Published version', 'Versión publicada', 'إصدار منشور', '公開版', '已发布版本'),
    'standards-suggestions.version.approved': ('Version approuvée', 'Approved version', 'Versión aprobada', 'إصدار معتمد', '承認版', '已批准版本'),
    'standards-suggestions.version.in-review': ('Version en revue', 'Version under review', 'Versión en revisión', 'إصدار قيد المراجعة', 'レビュー中の版', '审阅中版本'),
    'standards-suggestions.version.obsolete': ('Version obsolète', 'Obsolete version', 'Versión obsoleta', 'إصدار متقادم', '廃止版', '已废止版本'),
    'standards-suggestions.version.draft': ('Version brouillon', 'Draft version', 'Versión borrador', 'إصدار مسودة', '下書き版', '草稿版本'),
    'standards-suggestions.version.signed-suffix': (', signée', ', signed', ', firmada', '، موقّع', '、署名済み', '，已签署'),

    'standards.detail.evidence-document-label': ('Document de la GED', 'Document from the DMS', 'Documento del gestor documental', 'وثيقة من نظام إدارة الوثائق', '文書管理の文書', '文档管理中的文档'),
    'standards.detail.evidence-document-none': ('Aucun', 'None', 'Ninguno', 'لا شيء', 'なし', '无'),
    'standards.detail.suggestions-proposed': (
        "Ce document pourrait couvrir d'autres normes : {$count} suggestion(s) à valider",
        'This document could cover other standards: {$count} suggestion(s) to validate',
        'Este documento podría cubrir otras normas: {$count} sugerencia(s) por validar',
        'قد تغطي هذه الوثيقة معايير أخرى: {$count} اقتراح(ات) بانتظار المصادقة',
        'この文書は他の規格も満たす可能性があります：承認待ちの提案 {$count} 件',
        '此文档可能覆盖其他标准：{$count} 条建议待验证'),
    'standards.detail.suggestions-open': ('Voir', 'View', 'Ver', 'عرض', '表示', '查看'),
    'standards.detail.suggestions-failed': (
        "La recherche de clauses équivalentes n'a pas abouti",
        'The search for equivalent clauses did not succeed',
        'La búsqueda de cláusulas equivalentes no ha dado resultado',
        'لم يُكتمل البحث عن البنود المكافئة',
        '同等条項の検索は完了しませんでした',
        '等效条款搜索未能完成'),
}
