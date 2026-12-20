# -*- coding: utf-8 -*-
"""Table i18n — preuves dans l'espace d'une norme (ADR 0165, ADR 0171).

id: (fr, en, es, ar, ja, zh).

Dépôt d'un fichier depuis « Mes preuves », analyse IA en arrière-plan,
suggestions décidées sur place, prouvé et suggéré en attente dans les
indicateurs de la norme et la matrice du SMI. Une suggestion en attente ne
compte jamais dans le prouvé : les libellés le disent.
"""

TRANSLATIONS = {
    # Formulaire « Mes preuves »
    'standards.detail.evidence-source-label': ('Document', 'Document', 'Documento', 'الوثيقة', '文書', '文档'),
    'standards.detail.evidence-source-ged': ('Déjà dans la GED', 'Already in the DMS', 'Ya en el gestor documental', 'موجودة في نظام إدارة الوثائق', '文書管理に登録済み', '已在文档管理中'),
    'standards.detail.evidence-source-upload': ('Téléverser un fichier ou une image', 'Upload a file or an image', 'Subir un archivo o una imagen', 'رفع ملف أو صورة', 'ファイルまたは画像をアップロード', '上传文件或图片'),
    'standards.detail.upload-choose': ('Choisir un fichier', 'Choose a file', 'Elegir un archivo', 'اختيار ملف', 'ファイルを選択', '选择文件'),
    'standards.detail.upload-none': ('Aucun fichier choisi', 'No file chosen', 'Ningún archivo elegido', 'لم يُختر أي ملف', 'ファイルが選択されていません', '未选择文件'),
    'standards.detail.upload-choose-file': ('Choisissez un fichier à déposer', 'Choose a file to upload', 'Elija un archivo para depositar', 'اختر ملفًا لإيداعه', 'アップロードするファイルを選択してください', '请选择要上传的文件'),
    'standards.detail.upload-done': (
        'Fichier déposé dans la GED ({$code}) et lié comme preuve',
        'File filed in the DMS ({$code}) and linked as evidence',
        'Archivo depositado en el gestor documental ({$code}) y vinculado como evidencia',
        'أُودع الملف في نظام إدارة الوثائق ({$code}) ورُبط كدليل',
        'ファイルを文書管理に登録し（{$code}）、証拠として紐付けました',
        '文件已存入文档管理（{$code}）并关联为证据'),
    'standards.detail.upload-forbidden': (
        'Déposer un fichier dans la GED relève du pilotage qualité : demandez-le au manager qualité.',
        'Filing a document in the DMS is a quality management task: ask the quality manager.',
        'Depositar un archivo en el gestor documental corresponde a la dirección de calidad: pídaselo al responsable de calidad.',
        'إيداع ملف في نظام إدارة الوثائق من مهام إدارة الجودة: اطلب ذلك من مدير الجودة.',
        '文書管理への登録は品質管理の担当です。品質マネージャーに依頼してください。',
        '向文档管理存入文件属于质量管理职责：请联系质量经理。'),
    'standards.detail.upload-too-large': (
        'Ce fichier dépasse la taille admise par la GED.',
        'This file exceeds the size allowed by the DMS.',
        'Este archivo supera el tamaño admitido por el gestor documental.',
        'يتجاوز هذا الملف الحجم المسموح به في نظام إدارة الوثائق.',
        'このファイルは文書管理で許容されるサイズを超えています。',
        '此文件超出文档管理允许的大小。'),
    'standards.detail.upload-rejected': (
        'Fichier refusé par la GED : {$detail}',
        'File rejected by the DMS: {$detail}',
        'Archivo rechazado por el gestor documental: {$detail}',
        'رفض نظام إدارة الوثائق الملف: {$detail}',
        '文書管理がファイルを拒否しました：{$detail}',
        '文档管理拒绝了该文件：{$detail}'),
    'standards.detail.upload-error': ("Le fichier n'a pas pu être déposé.", 'The file could not be uploaded.', 'No se ha podido depositar el archivo.', 'تعذّر إيداع الملف.', 'ファイルをアップロードできませんでした。', '无法上传该文件。'),
    'standards.detail.analyze-with-ai': (
        "Analyser avec l'IA : chercher les clauses d'autres normes adoptées que ce document pourrait couvrir",
        'Analyse with AI: look for clauses of other adopted standards this document could cover',
        'Analizar con la IA: buscar las cláusulas de otras normas adoptadas que este documento podría cubrir',
        'التحليل بالذكاء الاصطناعي: البحث عن بنود معايير معتمدة أخرى قد تغطيها هذه الوثيقة',
        'AI で分析：この文書が満たし得る、採用済みの他規格の条項を探す',
        '用 AI 分析：查找此文档可能覆盖的其他已采用标准的条款'),
    'standards.detail.image-no-suggestion': (
        "Une image ne produit aucune suggestion : l'IA lit le texte d'un document, elle n'analyse pas les photos. Le fichier sera bien déposé et lié comme preuve.",
        'An image produces no suggestion: the AI reads the text of a document, it does not analyse photos. The file will still be filed and linked as evidence.',
        'Una imagen no produce ninguna sugerencia: la IA lee el texto de un documento, no analiza fotos. El archivo se depositará y vinculará como evidencia igualmente.',
        'لا تُنتج الصورة أي اقتراح: يقرأ الذكاء الاصطناعي نص الوثيقة ولا يحلل الصور. سيُودع الملف ويُربط كدليل مع ذلك.',
        '画像からは提案は生まれません。AI は文書のテキストを読み、写真は分析しません。ファイルは登録され、証拠として紐付けられます。',
        '图片不会产生任何建议：AI 读取文档的文本，不分析照片。文件仍会被存入并关联为证据。'),

    # Analyses IA
    'standards.detail.analyses-title': ('Analyses IA', 'AI analyses', 'Análisis de IA', 'تحليلات الذكاء الاصطناعي', 'AI 分析', 'AI 分析'),
    'standards.detail.analysis-not-started': ("L'analyse IA n'a pas pu être lancée.", 'The AI analysis could not be started.', 'No se ha podido iniciar el análisis de IA.', 'تعذّر بدء تحليل الذكاء الاصطناعي.', 'AI 分析を開始できませんでした。', '无法启动 AI 分析。'),
    'standards.detail.analysis-running': (
        'Analyse IA en cours : sur un long document, elle peut prendre quelques minutes.',
        'AI analysis in progress: on a long document it can take a few minutes.',
        'Análisis de IA en curso: en un documento largo puede tardar unos minutos.',
        'تحليل الذكاء الاصطناعي جارٍ: قد يستغرق بضع دقائق على وثيقة طويلة.',
        'AI 分析中です。長い文書では数分かかることがあります。',
        'AI 分析进行中：对于较长的文档，可能需要几分钟。'),
    'standards.detail.analysis-busy': (
        "Trop d'analyses sont déjà en cours : l'analyse n'a pas été lancée.",
        'Too many analyses are already running: the analysis was not started.',
        'Ya hay demasiados análisis en curso: el análisis no se ha iniciado.',
        'هناك تحليلات كثيرة جارية بالفعل: لم يُبدأ التحليل.',
        '実行中の分析が多すぎるため、分析は開始されませんでした。',
        '正在进行的分析过多：未启动本次分析。'),
    'standards.detail.analysis-expired': (
        "L'analyse a dépassé son délai et n'aboutira plus.",
        'The analysis exceeded its time limit and will not complete.',
        'El análisis ha superado su plazo y ya no concluirá.',
        'تجاوز التحليل مهلته ولن يكتمل.',
        '分析は制限時間を超えたため、完了しません。',
        '分析已超时，不会再完成。'),
    'standards.detail.analysis-failed': ("L'analyse IA n'a pas abouti.", 'The AI analysis did not complete.', 'El análisis de IA no ha concluido.', 'لم يكتمل تحليل الذكاء الاصطناعي.', 'AI 分析は完了しませんでした。', 'AI 分析未能完成。'),
    'standards.detail.analysis-proposed': (
        "Ce document pourrait couvrir d'autres normes : {$count} suggestion(s) à valider ci-dessous.",
        'This document could cover other standards: {$count} suggestion(s) to validate below.',
        'Este documento podría cubrir otras normas: {$count} sugerencia(s) por validar a continuación.',
        'قد تغطي هذه الوثيقة معايير أخرى: {$count} اقتراح(ات) للمصادقة أدناه.',
        'この文書は他の規格も満たす可能性があります：下記で承認する提案 {$count} 件。',
        '此文档可能覆盖其他标准：下方有 {$count} 条建议待验证。'),
    'standards.detail.analysis-no-candidate': (
        "Aucune autre norme adoptée n'a de clause équivalente à celle-ci dans le catalogue : rien à analyser.",
        'No other adopted standard has a clause equivalent to this one in the catalogue: nothing to analyse.',
        'Ninguna otra norma adoptada tiene una cláusula equivalente a esta en el catálogo: nada que analizar.',
        'لا يوجد في الفهرس معيار معتمد آخر ببند مكافئ لهذا البند: لا شيء للتحليل.',
        'カタログ上、採用済みの他規格にこの条項と同等の条項はありません。分析対象はありません。',
        '目录中没有其他已采用标准具有与此等效的条款：无需分析。'),
    'standards.detail.analysis-unreadable': (
        "Le texte de ce document n'a pas pu être lu : une image ou un scan ne produit aucune suggestion.",
        'The text of this document could not be read: an image or a scan produces no suggestion.',
        'No se ha podido leer el texto de este documento: una imagen o un escaneo no produce ninguna sugerencia.',
        'تعذّرت قراءة نص هذه الوثيقة: لا تُنتج الصورة أو المسح الضوئي أي اقتراح.',
        'この文書のテキストを読み取れませんでした。画像やスキャンからは提案は生まれません。',
        '无法读取此文档的文本：图片或扫描件不会产生任何建议。'),
    'standards.detail.analysis-nothing': (
        "L'IA n'a trouvé aucune clause d'une autre norme que ce document couvre.",
        'The AI found no clause of another standard that this document covers.',
        'La IA no ha encontrado ninguna cláusula de otra norma que este documento cubra.',
        'لم يجد الذكاء الاصطناعي أي بند من معيار آخر تغطيه هذه الوثيقة.',
        'AI は、この文書が満たす他規格の条項を見つけませんでした。',
        'AI 未找到此文档覆盖的其他标准条款。'),

    # Suggestions dans l'espace de la norme
    'standards.detail.pending-suggestions-title': ('Suggestions à valider', 'Suggestions to validate', 'Sugerencias por validar', 'اقتراحات للمصادقة', '承認待ちの提案', '待验证的建议'),
    'standards.detail.pending-suggestions-intro': (
        "Les documents liés à cette norme pourraient couvrir des clauses équivalentes d'autres normes adoptées. Rien ne compte dans la conformité avant votre décision.",
        'The documents linked to this standard could cover equivalent clauses of other adopted standards. Nothing counts towards compliance before your decision.',
        'Los documentos vinculados a esta norma podrían cubrir cláusulas equivalentes de otras normas adoptadas. Nada cuenta en la conformidad antes de su decisión.',
        'قد تغطي الوثائق المرتبطة بهذا المعيار بنودًا مكافئة في معايير معتمدة أخرى. لا يُحتسب شيء في المطابقة قبل قرارك.',
        'この規格に紐付く文書は、採用済みの他規格の同等条項を満たす可能性があります。あなたが判断するまで、適合性には一切算入されません。',
        '与此标准关联的文档可能覆盖其他已采用标准的等效条款。在您做出决定之前，任何内容都不计入合规。'),
    'standards.detail.badge-pending': (
        '{$count} suggestion(s) en attente de validation',
        '{$count} suggestion(s) awaiting validation',
        '{$count} sugerencia(s) pendiente(s) de validación',
        '{$count} اقتراح(ات) بانتظار المصادقة',
        '承認待ちの提案 {$count} 件',
        '{$count} 条建议待验证'),
    'standards.detail.badge-running': ('Analyse IA en cours', 'AI analysis in progress', 'Análisis de IA en curso', 'تحليل الذكاء الاصطناعي جارٍ', 'AI 分析中', 'AI 分析进行中'),

    # Indicateurs de la norme
    'standards.detail.kpi-proven-pending': (
        'Prouvé {$INTERPOLATION} % · suggéré en attente : +{$INTERPOLATION_1} points ({$INTERPOLATION_2} suggestion(s))',
        'Proven {$INTERPOLATION}% · suggested, pending: +{$INTERPOLATION_1} points ({$INTERPOLATION_2} suggestion(s))',
        'Demostrado {$INTERPOLATION} % · sugerido pendiente: +{$INTERPOLATION_1} puntos ({$INTERPOLATION_2} sugerencia(s))',
        'مُثبت {$INTERPOLATION}% · مقترح بانتظار المصادقة: +{$INTERPOLATION_1} نقطة ({$INTERPOLATION_2} اقتراح)',
        '証明済み {$INTERPOLATION}% · 提案（承認待ち）：+{$INTERPOLATION_1} ポイント（提案 {$INTERPOLATION_2} 件）',
        '已证明 {$INTERPOLATION}% · 建议待定：+{$INTERPOLATION_1} 分（{$INTERPOLATION_2} 条建议）'),
    'standards.detail.kpi-pending-formula': (
        "Le prouvé ne compte que les preuves liées et les suggestions acceptées. Une suggestion en attente ne compte jamais : elle s'affiche à part, avec les points qu'elle ajouterait si une personne la validait.",
        'Proven counts only linked evidence and accepted suggestions. A pending suggestion never counts: it is shown apart, with the points it would add if someone validated it.',
        'Lo demostrado solo cuenta las evidencias vinculadas y las sugerencias aceptadas. Una sugerencia pendiente nunca cuenta: se muestra aparte, con los puntos que añadiría si alguien la validara.',
        'لا يحتسب المُثبت إلا الأدلة المرتبطة والاقتراحات المقبولة. لا يُحتسب الاقتراح المعلّق أبدًا: يُعرض منفصلًا مع النقاط التي سيضيفها لو صادق عليه شخص.',
        '証明済みには、紐付けた証拠と承認された提案のみが算入されます。承認待ちの提案は決して算入されず、承認された場合に加わるポイントとともに別に表示されます。',
        '已证明只计入已关联的证据和已接受的建议。待定建议从不计入：它会单独显示，并注明若有人验证将增加的分数。'),

    # Matrice des exigences du SMI
    'smi.req.header-proven': ('Prouvé {$INTERPOLATION} %', 'Proven {$INTERPOLATION}%', 'Demostrado {$INTERPOLATION} %', 'مُثبت {$INTERPOLATION}%', '証明済み {$INTERPOLATION}%', '已证明 {$INTERPOLATION}%'),
    'smi.req.header-pending': (
        'Suggéré en attente : +{$INTERPOLATION} pts',
        'Suggested, pending: +{$INTERPOLATION} pts',
        'Sugerido pendiente: +{$INTERPOLATION} pts',
        'مقترح بانتظار المصادقة: +{$INTERPOLATION} نقطة',
        '提案（承認待ち）：+{$INTERPOLATION} pt',
        '建议待定：+{$INTERPOLATION} 分'),
    'smi.req.legend-pending': (
        "Une suggestion en attente de validation ne compte pas dans le prouvé ni dans les cases : elle s'affiche à part, en tête de colonne.",
        'A suggestion awaiting validation counts neither in proven nor in the cells: it is shown apart, at the top of the column.',
        'Una sugerencia pendiente de validación no cuenta en lo demostrado ni en las casillas: se muestra aparte, en la cabecera de la columna.',
        'لا يُحتسب الاقتراح المعلّق في المُثبت ولا في الخانات: يُعرض منفصلًا في رأس العمود.',
        '承認待ちの提案は、証明済みにもセルにも算入されず、列の見出しに別に表示されます。',
        '待验证的建议既不计入已证明，也不计入单元格：它单独显示在列首。'),
}
