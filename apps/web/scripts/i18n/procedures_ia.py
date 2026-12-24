# -*- coding: utf-8 -*-
"""Table i18n - Analyses IA › Nouveau processus (procédure rédigée par l'IA). id: (fr, en, es, ar, ja, zh)."""

TRANSLATIONS = {
    # ---------- navigation et page d'accueil ----------
    'nav.nouvelle-procedure': ('Nouveau processus', 'New process', 'Nuevo proceso', 'عملية جديدة', '新しいプロセス', '新流程'),
    'procia.home.title': ('Nouveau processus', 'New process', 'Nuevo proceso', 'عملية جديدة', '新しいプロセス', '新流程'),
    'procia.home.generate': (
        'Générer un nouveau processus', 'Generate a new process', 'Generar un nuevo proceso', 'إنشاء عملية جديدة',
        '新しいプロセスを生成', '生成新流程'),
    'procia.home.list-title': ('Procédures en cours', 'Procedures in progress', 'Procedimientos en curso', 'الإجراءات الجارية', '進行中の手順書', '进行中的程序'),
    'procia.home.loading': ('Chargement…', 'Loading…', 'Cargando…', 'جارٍ التحميل…', '読み込み中…', '加载中…'),
    'procia.home.empty': (
        'Aucune procédure pour le moment.', 'No procedure yet.', 'Ningún procedimiento por ahora.', 'لا يوجد أي إجراء حاليًا.',
        'まだ手順書はありません。', '暂无程序。'),
    'procia.home.col-title': ('Titre', 'Title', 'Título', 'العنوان', 'タイトル', '标题'),
    'procia.home.col-action': ('Action', 'Action', 'Acción', 'إجراء', '操作', '操作'),
    'procia.home.open': ('Ouvrir', 'Open', 'Abrir', 'فتح', '開く', '打开'),
    'procia.home.load-failed': (
        'La liste des procédures n’a pas pu être chargée.', 'The list of procedures could not be loaded.',
        'No se pudo cargar la lista de procedimientos.', 'تعذّر تحميل قائمة الإجراءات.',
        '手順書の一覧を読み込めませんでした。', '无法加载程序列表。'),

    # ---------- fenêtre ----------
    'procia.window.title': ('Nouvelle procédure', 'New procedure', 'Nuevo procedimiento', 'إجراء جديد', '新しい手順書', '新程序'),
    'procia.window.subtitle': (
        'Choisissez vos critères : l’IA rédige le document, vous validez puis faites signer.',
        'Choose your criteria: the AI drafts the document, you validate it and have it signed.',
        'Elija sus criterios: la IA redacta el documento, usted lo valida y lo hace firmar.',
        'اختر معاييرك: يحرّر الذكاء الاصطناعي المستند، ثم تعتمده وتطلب توقيعه.',
        '条件を選択してください。AI が文書を作成し、あなたが確認して署名を依頼します。',
        '选择您的条件：AI 起草文档，您确认后安排签署。'),
    'procia.window.close': ('Fermer', 'Close', 'Cerrar', 'إغلاق', '閉じる', '关闭'),
    'procia.window.not-found': ('Procédure introuvable.', 'Procedure not found.', 'Procedimiento no encontrado.', 'الإجراء غير موجود.', '手順書が見つかりません。', '未找到该程序。'),
    'procia.mode.ai': ('IA', 'AI', 'IA', 'ذكاء اصطناعي', 'AI', 'AI'),
    'procia.mode.local': ('Modèle local', 'Local template', 'Modelo local', 'نموذج محلي', 'ローカルテンプレート', '本地模板'),

    # ---------- formulaire ----------
    'procia.form.organisation': ('Organisation', 'Organisation', 'Organización', 'المؤسسة', '組織', '组织'),
    'procia.form.organisation-ph': ('Nom de votre entreprise', 'Name of your company', 'Nombre de su empresa', 'اسم شركتك', '会社名', '贵公司名称'),
    'procia.form.redacteur': ('Créateur (rédacteur)', 'Creator (author)', 'Creador (redactor)', 'المنشئ (المحرّر)', '作成者（起草者）', '创建者（起草人）'),
    'procia.form.pilot': ('Fonction du pilote', 'Process owner role', 'Función del piloto', 'وظيفة قائد العملية', 'プロセスオーナーの役職', '流程负责人职能'),
    'procia.form.category': ('Catégorie', 'Category', 'Categoría', 'الفئة', 'カテゴリー', '类别'),
    'procia.form.category-choose': (
        '— Choisir une catégorie —', '— Choose a category —', '— Elegir una categoría —', '— اختر فئة —',
        '— カテゴリーを選択 —', '— 选择类别 —'),
    'procia.form.subcategory': ('Sous-catégorie', 'Subcategory', 'Subcategoría', 'الفئة الفرعية', 'サブカテゴリー', '子类别'),
    'procia.form.sub-choose': (
        '— Choisir une sous-catégorie —', '— Choose a subcategory —', '— Elegir una subcategoría —', '— اختر فئة فرعية —',
        '— サブカテゴリーを選択 —', '— 选择子类别 —'),
    'procia.form.sub-first': (
        '— Choisissez d’abord une catégorie —', '— Choose a category first —', '— Elija primero una categoría —',
        '— اختر فئة أولاً —', '— 先にカテゴリーを選択してください —', '— 请先选择类别 —'),
    'procia.form.type': ('Type', 'Type', 'Tipo', 'النوع', '種類', '类型'),
    'procia.form.detail': ('Détail', 'Detail', 'Detalle', 'مستوى التفصيل', '詳細度', '详细程度'),
    'procia.form.sector': ('Secteur', 'Sector', 'Sector', 'القطاع', '業種', '行业'),
    'procia.form.referentials': ('Référentiels', 'Standards', 'Referenciales', 'المرجعيات', '規格', '标准'),
    'procia.form.context': ('Contexte (facultatif)', 'Context (optional)', 'Contexto (opcional)', 'السياق (اختياري)', '背景（任意）', '背景（可选）'),
    'procia.form.context-ph': (
        'Ex. : 2 lignes d’assemblage, 3 équipes, réclamations clients en hausse…',
        'E.g.: 2 assembly lines, 3 shifts, rising customer complaints…',
        'Ej.: 2 líneas de montaje, 3 equipos, reclamaciones de clientes en aumento…',
        'مثال: خطا تجميع، 3 فرق، تزايد شكاوى العملاء…',
        '例：組立ライン 2 本、3 交替、顧客クレームの増加…',
        '例如：2 条装配线、3 个班组、客户投诉上升…'),
    'procia.form.generate': (
        'Générer la procédure avec l’IA', 'Generate the procedure with AI', 'Generar el procedimiento con la IA',
        'إنشاء الإجراء بالذكاء الاصطناعي', 'AI で手順書を生成', '用 AI 生成程序'),
    'procia.form.hint-required': (
        'Catégorie et sous-catégorie sont obligatoires.', 'Category and subcategory are required.',
        'La categoría y la subcategoría son obligatorias.', 'الفئة والفئة الفرعية إلزاميتان.',
        'カテゴリーとサブカテゴリーは必須です。', '类别和子类别为必填项。'),
    'procia.form.hint-draft': (
        'L’IA propose, vous décidez : le résultat est un brouillon.', 'The AI proposes, you decide: the result is a draft.',
        'La IA propone, usted decide: el resultado es un borrador.', 'الذكاء الاصطناعي يقترح وأنت تقرّر: النتيجة مسودة.',
        'AI が提案し、あなたが決定します。結果は下書きです。', 'AI 提议，您决定：结果为草稿。'),
    'procia.form.options-failed': (
        'Les listes de critères n’ont pas pu être chargées.', 'The criteria lists could not be loaded.',
        'No se pudieron cargar las listas de criterios.', 'تعذّر تحميل قوائم المعايير.',
        '条件の一覧を読み込めませんでした。', '无法加载条件列表。'),

    # ---------- génération ----------
    'procia.empty.title': (
        'Votre procédure apparaîtra ici', 'Your procedure will appear here', 'Su procedimiento aparecerá aquí',
        'سيظهر إجراؤك هنا', '手順書はここに表示されます', '您的程序将显示在此处'),
    'procia.empty.line1': (
        'Un document complet : texte, tableaux, logigramme, organigramme, diagramme tortue.',
        'A complete document: text, tables, flowchart, organisation chart, turtle diagram.',
        'Un documento completo: texto, tablas, diagrama de flujo, organigrama, diagrama de tortuga.',
        'مستند كامل: نص، جداول، مخطط انسيابي، هيكل تنظيمي، مخطط السلحفاة.',
        '完全な文書：本文、表、フローチャート、組織図、タートル図。',
        '完整文档：正文、表格、流程图、组织图、乌龟图。'),
    'procia.empty.line2': (
        'Puis validation, modification, export Word ou PDF, signatures.',
        'Then validation, editing, Word or PDF export, signatures.',
        'Luego validación, modificación, exportación Word o PDF, firmas.',
        'ثم الاعتماد والتعديل والتصدير بصيغة Word أو PDF والتوقيعات.',
        'その後、確認、修正、Word または PDF への書き出し、署名。',
        '随后是确认、修改、导出 Word 或 PDF、签署。'),
    'procia.load.ai': (
        'L’IA rédige votre procédure…', 'The AI is drafting your procedure…', 'La IA está redactando su procedimiento…',
        'يحرّر الذكاء الاصطناعي إجراءك…', 'AI が手順書を作成しています…', 'AI 正在起草您的程序…'),
    'procia.load.local': ('Préparation du modèle…', 'Preparing the template…', 'Preparando el modelo…', 'جارٍ تجهيز النموذج…', 'テンプレートを準備しています…', '正在准备模板…'),
    'procia.load.opening': (
        'Chargement de la procédure…', 'Loading the procedure…', 'Cargando el procedimiento…', 'جارٍ تحميل الإجراء…',
        '手順書を読み込んでいます…', '正在加载程序…'),
    'procia.load.cancel': ('Annuler', 'Cancel', 'Cancelar', 'إلغاء', 'キャンセル', '取消'),
    'procia.error.unknown': ('Erreur inconnue.', 'Unknown error.', 'Error desconocido.', 'خطأ غير معروف.', '不明なエラーです。', '未知错误。'),
    'procia.error.cancelled': ('Génération annulée.', 'Generation cancelled.', 'Generación cancelada.', 'أُلغي الإنشاء.', '生成を取り消しました。', '已取消生成。'),
    'procia.error.use-local': (
        'Utiliser le modèle local à la place', 'Use the local template instead', 'Usar el modelo local en su lugar',
        'استخدام النموذج المحلي بدلاً من ذلك', '代わりにローカルテンプレートを使用', '改用本地模板'),
    'procia.error.local-french': (
        'Le modèle local n’existe qu’en français.', 'The local template exists in French only.',
        'El modelo local solo existe en francés.', 'النموذج المحلي متوفر بالفرنسية فقط.',
        'ローカルテンプレートはフランス語版のみです。', '本地模板仅有法语版本。'),

    # ---------- aperçu ----------
    'procia.solo.text': (
        'Aperçu du document seul. Pour un PDF à imprimer : bouton « Export PDF » de l’édition.',
        'Preview of the document alone. For a printable PDF: the “Export PDF” button in editing mode.',
        'Vista previa del documento solo. Para un PDF imprimible: botón «Exportar PDF» de la edición.',
        'معاينة المستند وحده. للحصول على ملف PDF قابل للطباعة: زر «تصدير PDF» في وضع التحرير.',
        '文書のみのプレビューです。印刷用 PDF は編集画面の「PDF 書き出し」ボタンから。',
        '仅预览文档。如需可打印的 PDF：使用编辑界面的“导出 PDF”按钮。'),
    'procia.solo.back': ('Retour à l’édition', 'Back to editing', 'Volver a la edición', 'العودة إلى التحرير', '編集に戻る', '返回编辑'),

    # ---------- barre d'actions ----------
    'procia.bar.validate': ('Valider le brouillon', 'Validate the draft', 'Validar el borrador', 'اعتماد المسودة', '下書きを確認', '确认草稿'),
    'procia.bar.to-signatures': ('Aller aux signatures ↓', 'Go to signatures ↓', 'Ir a las firmas ↓', 'الانتقال إلى التوقيعات ↓', '署名へ移動 ↓', '前往签署 ↓'),
    'procia.bar.request-change': (
        'Demander une modification', 'Request a change', 'Solicitar una modificación', 'طلب تعديل', '修正を依頼', '请求修改'),
    'procia.bar.add-section': ('+ Ajouter une section', '+ Add a section', '+ Añadir una sección', '+ إضافة قسم', '+ セクションを追加', '+ 添加章节'),
    'procia.bar.export-word': ('Export Word', 'Export Word', 'Exportar Word', 'تصدير Word', 'Word 書き出し', '导出 Word'),
    'procia.bar.export-pdf': ('Export PDF', 'Export PDF', 'Exportar PDF', 'تصدير PDF', 'PDF 書き出し', '导出 PDF'),
    'procia.bar.copy-word': ('Copier pour Word', 'Copy for Word', 'Copiar para Word', 'نسخ إلى Word', 'Word 用にコピー', '复制到 Word'),
    'procia.bar.preview': ('Aperçu / impression', 'Preview / print', 'Vista previa / impresión', 'معاينة / طباعة', 'プレビュー / 印刷', '预览 / 打印'),
    'procia.bar.copy-text': ('Copier le texte', 'Copy the text', 'Copiar el texto', 'نسخ النص', 'テキストをコピー', '复制文本'),
    'procia.bar.publish': (
        'Valider et créer le processus', 'Validate and create the process', 'Validar y crear el proceso',
        'اعتماد العملية وإنشاؤها', '確定してプロセスを作成', '确认并创建流程'),
    'procia.common.close': ('Fermer', 'Close', 'Cerrar', 'إغلاق', '閉じる', '关闭'),
    'procia.common.cancel': ('Annuler', 'Cancel', 'Cancelar', 'إلغاء', 'キャンセル', '取消'),
    'procia.common.undo': ('Annuler', 'Undo', 'Deshacer', 'تراجع', '元に戻す', '撤销'),
    'procia.common.retry': ('Réessayer', 'Retry', 'Reintentar', 'إعادة المحاولة', '再試行', '重试'),

    # ---------- panneaux ----------
    'procia.modif.placeholder': (
        'Décrivez ce qui doit changer (le créateur sera notifié par e-mail).',
        'Describe what needs to change (the creator will be notified by e-mail).',
        'Describa qué debe cambiar (se notificará al creador por correo electrónico).',
        'صِف ما يجب تغييره (سيُبلَّغ المنشئ بالبريد الإلكتروني).',
        '変更すべき点を記述してください（作成者にメールで通知されます）。',
        '描述需要修改的内容（将通过电子邮件通知创建者）。'),
    'procia.modif.aria': ('Demande de modification', 'Change request', 'Solicitud de modificación', 'طلب تعديل', '修正依頼', '修改请求'),
    'procia.modif.submit': ('Enregistrer la demande', 'Save the request', 'Registrar la solicitud', 'حفظ الطلب', '依頼を保存', '保存请求'),
    'procia.add.aria': ('Section à ajouter', 'Section to add', 'Sección a añadir', 'القسم المراد إضافته', '追加するセクション', '要添加的章节'),
    'procia.add.other': (
        'Autre section (je la décris)', 'Other section (I describe it)', 'Otra sección (la describo)', 'قسم آخر (سأصفه)',
        'その他のセクション（自分で記述）', '其他章节（由我描述）'),
    'procia.add.description': (
        'Décrivez la section souhaitée…', 'Describe the section you want…', 'Describa la sección deseada…', 'صِف القسم المطلوب…',
        '必要なセクションを記述してください…', '描述所需的章节…'),
    'procia.add.description-aria': ('Description de la section', 'Section description', 'Descripción de la sección', 'وصف القسم', 'セクションの説明', '章节说明'),
    'procia.add.ai': (
        'Générer la section avec l’IA', 'Generate the section with AI', 'Generar la sección con la IA', 'إنشاء القسم بالذكاء الاصطناعي',
        'AI でセクションを生成', '用 AI 生成章节'),
    'procia.add.empty': ('Ajouter une section vide', 'Add an empty section', 'Añadir una sección vacía', 'إضافة قسم فارغ', '空のセクションを追加', '添加空章节'),
    'procia.add.busy': ('L’IA rédige…', 'The AI is writing…', 'La IA está redactando…', 'يحرّر الذكاء الاصطناعي…', 'AI が作成中…', 'AI 正在撰写…'),
    'procia.add.default-name': ('Nouvelle section', 'New section', 'Nueva sección', 'قسم جديد', '新しいセクション', '新章节'),
    'procia.ai-edit.placeholder': (
        'Que faut-il changer ? Ex. : « reformule plus simplement », « ajoute une colonne Délai », « ajoute 2 risques », « ajoute une étape de validation client »…',
        'What should change? E.g.: “rephrase more simply”, “add a Lead time column”, “add 2 risks”, “add a customer validation step”…',
        '¿Qué hay que cambiar? Ej.: «reformula de forma más sencilla», «añade una columna Plazo», «añade 2 riesgos», «añade una etapa de validación del cliente»…',
        'ما الذي يجب تغييره؟ مثال: «أعد الصياغة بأسلوب أبسط»، «أضف عمود المهلة»، «أضف خطرين»، «أضف مرحلة اعتماد من العميل»…',
        '何を変更しますか？ 例：「もっと簡単に言い換える」「期限の列を追加」「リスクを 2 件追加」「顧客承認のステップを追加」…',
        '需要修改什么？例如：“表述更简洁”“增加期限列”“增加 2 个风险”“增加客户确认步骤”…'),
    'procia.ai-edit.aria': ('Instruction de modification', 'Editing instruction', 'Instrucción de modificación', 'تعليمات التعديل', '修正の指示', '修改指令'),
    'procia.ai-edit.apply': ('Appliquer avec l’IA', 'Apply with AI', 'Aplicar con la IA', 'التطبيق بالذكاء الاصطناعي', 'AI で適用', '用 AI 应用'),
    'procia.ai-edit.busy': ('L’IA modifie…', 'The AI is editing…', 'La IA está modificando…', 'يعدّل الذكاء الاصطناعي…', 'AI が修正中…', 'AI 正在修改…'),
    'procia.export.fallback-title': (
        'L’export {$kind} direct n’a pas abouti : {$why}.', 'The direct {$kind} export did not succeed: {$why}.',
        'La exportación {$kind} directa no se completó: {$why}.', 'لم ينجح التصدير المباشر بصيغة {$kind}: {$why}.',
        '{$kind} の直接書き出しは完了しませんでした：{$why}。', '直接导出 {$kind} 未成功：{$why}。'),
    'procia.export.fallback-text': (
        'Solutions équivalentes, disponibles dès le brouillon : « Copier pour Word » colle le document mis en forme dans Word, où vous pouvez le modifier ; « Aperçu / impression » affiche le document seul, que vous pouvez imprimer ou enregistrer en PDF depuis le navigateur.',
        'Equivalent solutions, available from the draft stage: “Copy for Word” pastes the formatted document into Word, where you can edit it; “Preview / print” shows the document alone, which you can print or save as PDF from the browser.',
        'Soluciones equivalentes, disponibles desde el borrador: «Copiar para Word» pega el documento con formato en Word, donde puede modificarlo; «Vista previa / impresión» muestra el documento solo, que puede imprimir o guardar en PDF desde el navegador.',
        'حلول مكافئة متاحة منذ مرحلة المسودة: «نسخ إلى Word» يلصق المستند المنسّق في Word حيث يمكنك تعديله؛ «معاينة / طباعة» يعرض المستند وحده، ويمكنك طباعته أو حفظه بصيغة PDF من المتصفح.',
        '下書きの段階から使える代替手段：「Word 用にコピー」は書式付きの文書を Word に貼り付け、そこで編集できます。「プレビュー / 印刷」は文書のみを表示し、ブラウザーから印刷または PDF 保存できます。',
        '自草稿阶段即可使用的等效方案：“复制到 Word”会将带格式的文档粘贴到 Word 中供您修改；“预览 / 打印”单独显示文档，您可从浏览器打印或另存为 PDF。'),

    # ---------- document ----------
    'procia.doc.local-note': (
        'Modèle local générique : l’IA n’est pas disponible dans cette vue. Cliquez dans un texte pour l’adapter à la main.',
        'Generic local template: the AI is not available in this view. Click in a text to adapt it by hand.',
        'Modelo local genérico: la IA no está disponible en esta vista. Haga clic en un texto para adaptarlo a mano.',
        'نموذج محلي عام: الذكاء الاصطناعي غير متاح في هذا العرض. انقر داخل نص لتكييفه يدويًا.',
        '汎用ローカルテンプレート：この画面では AI を利用できません。テキストをクリックして手動で調整してください。',
        '通用本地模板：此视图中 AI 不可用。点击文本即可手动调整。'),
    'procia.doc.meta': (
        'Version {$version} · {$status} · empreinte SHA-256 {$hash} · les textes du document sont modifiables en cliquant dessus',
        'Version {$version} · {$status} · SHA-256 fingerprint {$hash} · the texts of the document can be edited by clicking on them',
        'Versión {$version} · {$status} · huella SHA-256 {$hash} · los textos del documento se pueden modificar haciendo clic en ellos',
        'الإصدار {$version} · {$status} · بصمة SHA-256 {$hash} · يمكن تعديل نصوص المستند بالنقر عليها',
        'バージョン {$version} · {$status} · SHA-256 フィンガープリント {$hash} · 文書のテキストはクリックして編集できます',
        '版本 {$version} · {$status} · SHA-256 指纹 {$hash} · 点击文档文本即可修改'),
    'procia.doc.kind': ('PROCÉDURE', 'PROCEDURE', 'PROCEDIMIENTO', 'إجراء', '手順書', '程序'),
    'procia.doc.code': ('Code', 'Code', 'Código', 'الرمز', 'コード', '编号'),
    'procia.doc.col-version': ('Version', 'Version', 'Versión', 'الإصدار', 'バージョン', '版本'),
    'procia.doc.application': ('Application', 'Effective date', 'Aplicación', 'تاريخ التطبيق', '適用', '生效'),
    'procia.doc.status': ('Statut', 'Status', 'Estado', 'الحالة', 'ステータス', '状态'),
    'procia.doc.pilot': ('Pilote', 'Owner', 'Piloto', 'القائد', 'オーナー', '负责人'),
    'procia.doc.redacteur': ('Rédacteur', 'Author', 'Redactor', 'المحرّر', '起草者', '起草人'),
    'procia.doc.organisation': ('Organisation', 'Organisation', 'Organización', 'المؤسسة', '組織', '组织'),
    'procia.doc.ai-edit': ('Modifier avec l’IA', 'Edit with AI', 'Modificar con la IA', 'التعديل بالذكاء الاصطناعي', 'AI で修正', '用 AI 修改'),
    'procia.doc.ai-unavailable': (
        'IA indisponible dans cette vue : modifiez directement le texte', 'AI unavailable in this view: edit the text directly',
        'IA no disponible en esta vista: modifique directamente el texto', 'الذكاء الاصطناعي غير متاح في هذا العرض: عدّل النص مباشرة',
        'この画面では AI を利用できません：テキストを直接編集してください', '此视图中 AI 不可用：请直接修改文本'),
    'procia.doc.delete': ('Supprimer', 'Delete', 'Eliminar', 'حذف', '削除', '删除'),
    'procia.doc.trigger': ('Déclencheur : ', 'Trigger: ', 'Desencadenante: ', 'المُطلِق: ', 'トリガー：', '触发条件：'),
    'procia.doc.decision': (
        'Décision : en cas de réponse négative, retour à l’étape {$step}.', 'Decision: if the answer is no, go back to step {$step}.',
        'Decisión: en caso de respuesta negativa, volver a la etapa {$step}.', 'قرار: في حال الإجابة بالنفي، العودة إلى المرحلة {$step}.',
        '判断：回答が「いいえ」の場合、ステップ {$step} に戻ります。', '决策：如回答为否，返回步骤 {$step}。'),
    'procia.doc.criticality': ('Criticité', 'Criticality', 'Criticidad', 'درجة الخطورة', '重大度', '关键度'),
    'procia.doc.col-no': ('N°', 'No.', 'N.º', 'رقم', 'No.', '序号'),
    'procia.doc.col-activity': ('Activité', 'Activity', 'Actividad', 'النشاط', '活動', '活动'),
    'procia.doc.col-owner': ('Responsable', 'Owner', 'Responsable', 'المسؤول', '責任者', '负责人'),
    'procia.doc.col-input': ('Entrée', 'Input', 'Entrada', 'المُدخل', 'インプット', '输入'),
    'procia.doc.col-output': ('Sortie', 'Output', 'Salida', 'المُخرج', 'アウトプット', '输出'),
    'procia.doc.col-record': ('Enregistrement', 'Record', 'Registro', 'السجل', '記録', '记录'),
    'procia.doc.col-date': ('Date', 'Date', 'Fecha', 'التاريخ', '日付', '日期'),
    'procia.doc.col-nature': ('Nature de la modification', 'Nature of the change', 'Naturaleza de la modificación', 'طبيعة التعديل', '変更内容', '修改性质'),
    'procia.doc.col-author': ('Auteur', 'Author', 'Autor', 'الكاتب', '作成者', '作者'),
    'procia.doc.col-function': ('Fonction', 'Role', 'Función', 'الوظيفة', '役職', '职能'),
    'procia.doc.col-name': ('Nom', 'Name', 'Nombre', 'الاسم', '氏名', '姓名'),
    'procia.doc.col-state': ('État', 'State', 'Estado', 'الحالة', '状態', '状态'),
    'procia.doc.col-when': ('Date et empreinte', 'Date and fingerprint', 'Fecha y huella', 'التاريخ والبصمة', '日付とフィンガープリント', '日期和指纹'),
    'procia.doc.procedure-prefix': ('Procédure : ', 'Procedure: ', 'Procedimiento: ', 'إجراء: ', '手順書：', '程序：'),
    'procia.doc.hash-line': (
        'Empreinte SHA-256 du contenu : ', 'SHA-256 fingerprint of the content: ', 'Huella SHA-256 del contenido: ',
        'بصمة SHA-256 للمحتوى: ', '内容の SHA-256 フィンガープリント：', '内容的 SHA-256 指纹：'),
    'procia.doc.raster-failed': (
        'Rendu d’un schéma impossible.', 'A diagram could not be rendered.', 'No se pudo representar un diagrama.',
        'تعذّر عرض أحد المخططات.', '図を描画できませんでした。', '无法渲染图示。'),

    # ---------- statuts ----------
    'procia.status.brouillon': ('Brouillon', 'Draft', 'Borrador', 'مسودة', '下書き', '草稿'),
    'procia.status.modif': ('Modification demandée', 'Change requested', 'Modificación solicitada', 'طُلب تعديل', '修正依頼中', '已请求修改'),
    'procia.status.valide': (
        'Validé · prêt pour signature', 'Validated · ready for signature', 'Validado · listo para firma', 'معتمد · جاهز للتوقيع',
        '確認済み · 署名待ち', '已确认 · 待签署'),
    'procia.status.signature': ('En signature', 'Being signed', 'En firma', 'قيد التوقيع', '署名中', '签署中'),
    'procia.status.approuve': ('Approuvé', 'Approved', 'Aprobado', 'معتمد', '承認済み', '已批准'),

    # ---------- schémas ----------
    'procia.svg.trigger': ('Déclencheur', 'Trigger', 'Desencadenante', 'المُطلِق', 'トリガー', '触发条件'),
    'procia.svg.end': ('Fin du processus', 'End of process', 'Fin del proceso', 'نهاية العملية', 'プロセス終了', '流程结束'),
    'procia.svg.yes': ('Oui', 'Yes', 'Sí', 'نعم', 'はい', '是'),
    'procia.svg.no': ('Non', 'No', 'No', 'لا', 'いいえ', '否'),
    'procia.svg.pilot': ('Pilote du processus', 'Process owner', 'Piloto del proceso', 'قائد العملية', 'プロセスオーナー', '流程负责人'),
    'procia.svg.resources': ('Ressources (avec quoi ?)', 'Resources (with what?)', 'Recursos (¿con qué?)', 'الموارد (بماذا؟)', '資源（何で？）', '资源（用什么？）'),
    'procia.svg.methods': (
        'Méthodes et documents (comment ?)', 'Methods and documents (how?)', 'Métodos y documentos (¿cómo?)', 'الأساليب والمستندات (كيف؟)',
        '方法と文書（どのように？）', '方法和文件（如何？）'),
    'procia.svg.skills': ('Compétences (avec qui ?)', 'Skills (with whom?)', 'Competencias (¿con quién?)', 'الكفاءات (مع من؟)', '力量（誰と？）', '能力（与谁？）'),
    'procia.svg.inputs': ('Entrées', 'Inputs', 'Entradas', 'المُدخلات', 'インプット', '输入'),
    'procia.svg.outputs': ('Sorties', 'Outputs', 'Salidas', 'المُخرجات', 'アウトプット', '输出'),
    'procia.svg.process': ('PROCESSUS', 'PROCESS', 'PROCESO', 'العملية', 'プロセス', '流程'),
    'procia.svg.indicators': (
        'Indicateurs de pilotage (quoi mesurer ?)', 'Steering indicators (what to measure?)', 'Indicadores de pilotaje (¿qué medir?)',
        'مؤشرات القيادة (ماذا نقيس؟)', '管理指標（何を測るか？）', '管理指标（衡量什么？）'),

    # ---------- notes, sources, journal ----------
    'procia.notes.title': (
        'Notes de l’IA à l’attention du relecteur (non incluses dans le document)',
        'AI notes for the reviewer (not included in the document)',
        'Notas de la IA para el revisor (no incluidas en el documento)',
        'ملاحظات الذكاء الاصطناعي للمراجِع (غير مضمَّنة في المستند)',
        'レビュー担当者向けの AI のメモ（文書には含まれません）',
        'AI 给审阅者的备注（不包含在文档中）'),
    'procia.sources.title': ('Sources utilisées par l’IA', 'Sources used by the AI', 'Fuentes utilizadas por la IA', 'المصادر التي استخدمها الذكاء الاصطناعي', 'AI が使用した情報源', 'AI 使用的来源'),
    'procia.sources.ged': ('GED', 'DMS', 'GED', 'إدارة المستندات', '文書管理', '文档管理'),
    'procia.sources.norm': ('Norme', 'Standard', 'Norma', 'معيار', '規格', '标准'),
    'procia.sources.web': ('Web', 'Web', 'Web', 'الويب', 'Web', '网络'),
    'procia.journal.title': (
        'Journal d’audit ({$count})', 'Audit log ({$count})', 'Registro de auditoría ({$count})', 'سجل التدقيق ({$count})',
        '監査ログ（{$count}）', '审计日志（{$count}）'),

    # ---------- motifs du journal ----------
    'procia.motif.text': ('texte modifié', 'text edited', 'texto modificado', 'تم تعديل النص', 'テキストを修正', '文本已修改'),
    'procia.motif.deleted': (
        'section supprimée : {$title}', 'section deleted: {$title}', 'sección eliminada: {$title}', 'تم حذف القسم: {$title}',
        'セクションを削除：{$title}', '已删除章节：{$title}'),
    'procia.motif.restored': (
        'suppression annulée : {$title}', 'deletion undone: {$title}', 'eliminación deshecha: {$title}', 'تم التراجع عن الحذف: {$title}',
        '削除を取り消し：{$title}', '已撤销删除：{$title}'),

    # ---------- notifications ----------
    'procia.edit.save-failed': (
        'La modification n’a pas pu être enregistrée.', 'The change could not be saved.', 'No se pudo guardar la modificación.',
        'تعذّر حفظ التعديل.', '修正を保存できませんでした。', '无法保存修改。'),
    'procia.toast.deleted': (
        'Section « {$title} » supprimée.', 'Section “{$title}” deleted.', 'Sección «{$title}» eliminada.', 'تم حذف القسم «{$title}».',
        'セクション「{$title}」を削除しました。', '已删除章节“{$title}”。'),
    'procia.toast.section-edited': ('Section modifiée.', 'Section edited.', 'Sección modificada.', 'تم تعديل القسم.', 'セクションを修正しました。', '章节已修改。'),
    'procia.toast.section-added': (
        'Section « {$name} » ajoutée avant l’historique.', 'Section “{$name}” added before the history.',
        'Sección «{$name}» añadida antes del historial.', 'تمت إضافة القسم «{$name}» قبل السجل.',
        'セクション「{$name}」を履歴の前に追加しました。', '已在历史记录前添加章节“{$name}”。'),
    'procia.toast.validated': (
        'Brouillon validé. Vous pouvez demander les signatures.', 'Draft validated. You can request the signatures.',
        'Borrador validado. Puede solicitar las firmas.', 'تم اعتماد المسودة. يمكنك طلب التوقيعات.',
        '下書きを確認しました。署名を依頼できます。', '草稿已确认。您可以请求签署。'),
    'procia.toast.modif': (
        'Demande enregistrée, statut « Modification demandée ».', 'Request saved, status “Change requested”.',
        'Solicitud registrada, estado «Modificación solicitada».', 'تم حفظ الطلب، الحالة «طُلب تعديل».',
        '依頼を保存しました。ステータスは「修正依頼中」です。', '请求已保存，状态为“已请求修改”。'),
    'procia.toast.export-start': (
        'Préparation de l’export {$kind}…', 'Preparing the {$kind} export…', 'Preparando la exportación {$kind}…',
        'جارٍ تجهيز التصدير بصيغة {$kind}…', '{$kind} の書き出しを準備しています…', '正在准备导出 {$kind}…'),
    'procia.toast.export-ready': ('Export prêt : {$name}', 'Export ready: {$name}', 'Exportación lista: {$name}', 'التصدير جاهز: {$name}', '書き出し完了：{$name}', '导出完成：{$name}'),
    'procia.toast.export-failed': (
        'Export direct impossible : voir les solutions proposées.', 'Direct export impossible: see the proposed solutions.',
        'Exportación directa imposible: vea las soluciones propuestas.', 'التصدير المباشر غير ممكن: راجع الحلول المقترحة.',
        '直接書き出しできません：提案された方法をご覧ください。', '无法直接导出：请查看建议的方案。'),
    'procia.toast.text-copied': ('Texte du document copié.', 'Document text copied.', 'Texto del documento copiado.', 'تم نسخ نص المستند.', '文書のテキストをコピーしました。', '已复制文档文本。'),
    'procia.toast.copy-failed': ('Copie impossible dans cette vue.', 'Copy impossible in this view.', 'Copia imposible en esta vista.', 'النسخ غير ممكن في هذا العرض.', 'この画面ではコピーできません。', '此视图中无法复制。'),
    'procia.toast.preparing': ('Préparation du document…', 'Preparing the document…', 'Preparando el documento…', 'جارٍ تجهيز المستند…', '文書を準備しています…', '正在准备文档…'),
    'procia.toast.word-copied': (
        'Document copié : collez-le dans Word (Ctrl+V), tableaux et schémas inclus.',
        'Document copied: paste it into Word (Ctrl+V), tables and diagrams included.',
        'Documento copiado: péguelo en Word (Ctrl+V), tablas y diagramas incluidos.',
        'تم نسخ المستند: الصقه في Word (Ctrl+V)، مع الجداول والمخططات.',
        '文書をコピーしました：Word に貼り付けてください（Ctrl+V）。表と図も含まれます。',
        '文档已复制：粘贴到 Word（Ctrl+V），包含表格和图示。'),
    'procia.toast.word-failed': (
        'Copie impossible ({$why}). L’aperçu s’ouvre : sélectionnez tout (Ctrl+A) puis copiez.',
        'Copy impossible ({$why}). The preview opens: select all (Ctrl+A) then copy.',
        'Copia imposible ({$why}). Se abre la vista previa: seleccione todo (Ctrl+A) y copie.',
        'النسخ غير ممكن ({$why}). تُفتح المعاينة: حدّد الكل (Ctrl+A) ثم انسخ.',
        'コピーできません（{$why}）。プレビューが開きます：すべて選択（Ctrl+A）してからコピーしてください。',
        '无法复制（{$why}）。预览已打开：全选（Ctrl+A）后复制。'),
    'procia.copy.no-rich': (
        'presse-papiers riche indisponible', 'rich clipboard unavailable', 'portapapeles enriquecido no disponible',
        'الحافظة المنسّقة غير متاحة', 'リッチクリップボードを利用できません', '富文本剪贴板不可用'),
    'procia.toast.published': (
        'Document créé dans la GED : {$code}.', 'Document created in the DMS: {$code}.', 'Documento creado en la GED: {$code}.',
        'تم إنشاء المستند في نظام إدارة المستندات: {$code}.', '文書管理に文書を作成しました：{$code}。', '已在文档管理中创建文档：{$code}。'),

    # ---------- courriels ----------
    'procia.mail.modif-subject': (
        'Demande de modification : {$title}', 'Change request: {$title}', 'Solicitud de modificación: {$title}', 'طلب تعديل: {$title}',
        '修正依頼：{$title}', '修改请求：{$title}'),
    'procia.mail.modif-body': (
        'Bonjour {$name},\n\nUne modification est demandée sur « {$title} » (V{$version}) :\n\n{$message}',
        'Hello {$name},\n\nA change is requested on “{$title}” (V{$version}):\n\n{$message}',
        'Hola, {$name}:\n\nSe solicita una modificación en «{$title}» (V{$version}):\n\n{$message}',
        'مرحبًا {$name}،\n\nطُلب تعديل على «{$title}» (V{$version}):\n\n{$message}',
        '{$name} 様\n\n「{$title}」（V{$version}）に修正が依頼されています：\n\n{$message}',
        '{$name}，您好：\n\n“{$title}”（V{$version}）有一项修改请求：\n\n{$message}'),
    'procia.mail.sign-subject': (
        'Signature demandée : {$title}', 'Signature requested: {$title}', 'Firma solicitada: {$title}', 'مطلوب التوقيع: {$title}',
        '署名依頼：{$title}', '请求签署：{$title}'),
    'procia.mail.sign-body': (
        'Bonjour {$name},\n\nMerci de relire et signer la procédure « {$title} » ({$code}, V{$version}, empreinte {$hash}) en tant que {$function}.\n\nCordialement,\n{$author}',
        'Hello {$name},\n\nPlease review and sign the procedure “{$title}” ({$code}, V{$version}, fingerprint {$hash}) as {$function}.\n\nBest regards,\n{$author}',
        'Hola, {$name}:\n\nLe ruego que revise y firme el procedimiento «{$title}» ({$code}, V{$version}, huella {$hash}) como {$function}.\n\nAtentamente,\n{$author}',
        'مرحبًا {$name}،\n\nيُرجى مراجعة الإجراء «{$title}» ({$code}، V{$version}، البصمة {$hash}) وتوقيعه بصفتك {$function}.\n\nمع التحية،\n{$author}',
        '{$name} 様\n\n{$function} として手順書「{$title}」（{$code}、V{$version}、フィンガープリント {$hash}）をご確認のうえ、署名をお願いします。\n\nよろしくお願いいたします。\n{$author}',
        '{$name}，您好：\n\n请以 {$function} 身份审阅并签署程序“{$title}”（{$code}，V{$version}，指纹 {$hash}）。\n\n此致\n{$author}'),

    # ---------- signatures ----------
    'procia.sig.title': ('Signatures', 'Signatures', 'Firmas', 'التوقيعات', '署名', '签署'),
    'procia.sig.intro': (
        'Le pilote approuve obligatoirement ; les autres signataires sont optionnels (ou obligatoires si vous cochez la case). Toute modification du contenu invalide les signatures.',
        'The owner must approve; the other signatories are optional (or mandatory if you tick the box). Any change to the content invalidates the signatures.',
        'El piloto aprueba obligatoriamente; los demás firmantes son opcionales (u obligatorios si marca la casilla). Cualquier modificación del contenido invalida las firmas.',
        'يعتمد القائد إلزاميًا؛ أما الموقّعون الآخرون فاختياريون (أو إلزاميون إذا حدّدت الخانة). أي تعديل في المحتوى يُبطل التوقيعات.',
        'オーナーの承認は必須です。その他の署名者は任意です（チェックを入れると必須）。内容を変更すると署名は無効になります。',
        '负责人必须批准；其他签署人为可选（勾选后为必需）。对内容的任何修改都会使签署失效。'),
    'procia.sig.person': ('Signataire', 'Signatory', 'Firmante', 'الموقّع', '署名者', '签署人'),
    'procia.sig.pilot-function': ('Pilote · {$function}', 'Owner · {$function}', 'Piloto · {$function}', 'القائد · {$function}', 'オーナー · {$function}', '负责人 · {$function}'),
    'procia.sig.pilot-prefix': ('Pilote · ', 'Owner · ', 'Piloto · ', 'القائد · ', 'オーナー · ', '负责人 · '),
    'procia.sig.required-suffix': (' (obligatoire)', ' (mandatory)', ' (obligatorio)', ' (إلزامي)', '（必須）', '（必需）'),
    'procia.sig.optional-suffix': (' (optionnel)', ' (optional)', ' (opcional)', ' (اختياري)', '（任意）', '（可选）'),
    'procia.sig.mandatory': ('Obligatoire', 'Mandatory', 'Obligatorio', 'إلزامي', '必須', '必需'),
    'procia.sig.remove': ('Retirer', 'Remove', 'Quitar', 'إزالة', '外す', '移除'),
    'procia.sig.signed': ('Signé', 'Signed', 'Firmado', 'موقَّع', '署名済み', '已签署'),
    'procia.sig.requested': ('Signature demandée', 'Signature requested', 'Firma solicitada', 'مطلوب التوقيع', '署名依頼済み', '已请求签署'),
    'procia.sig.not-requested': ('Non demandée', 'Not requested', 'No solicitada', 'غير مطلوب', '未依頼', '未请求'),
    'procia.sig.signed-at': ('le {$date} · empreinte {$hash}', 'on {$date} · fingerprint {$hash}', 'el {$date} · huella {$hash}', 'في {$date} · البصمة {$hash}', '{$date} · フィンガープリント {$hash}', '于 {$date} · 指纹 {$hash}'),
    'procia.sig.send-mail': (
        'Envoyer la demande par e-mail', 'Send the request by e-mail', 'Enviar la solicitud por correo electrónico',
        'إرسال الطلب بالبريد الإلكتروني', '依頼をメールで送信', '通过电子邮件发送请求'),
    'procia.sig.sign': ('Signer', 'Sign', 'Firmar', 'توقيع', '署名する', '签署'),
    'procia.sig.type-name': (
        'Tapez votre nom complet pour signer', 'Type your full name to sign', 'Escriba su nombre completo para firmar',
        'اكتب اسمك الكامل للتوقيع', '署名するには氏名を入力してください', '输入您的全名以签署'),
    'procia.sig.certify': (
        'Je certifie avoir lu ce document et j’approuve son contenu (V{$version}, empreinte {$hash}).',
        'I certify that I have read this document and I approve its content (V{$version}, fingerprint {$hash}).',
        'Certifico haber leído este documento y apruebo su contenido (V{$version}, huella {$hash}).',
        'أشهد بأنني قرأت هذا المستند وأوافق على محتواه (V{$version}، البصمة {$hash}).',
        '本文書を読み、その内容を承認したことを証明します（V{$version}、フィンガープリント {$hash}）。',
        '我确认已阅读本文档并批准其内容（V{$version}，指纹 {$hash}）。'),
    'procia.sig.apply': ('Apposer ma signature', 'Apply my signature', 'Estampar mi firma', 'وضع توقيعي', '署名する', '签名'),
    'procia.sig.add': ('+ Ajouter un signataire', '+ Add a signatory', '+ Añadir un firmante', '+ إضافة موقّع', '+ 署名者を追加', '+ 添加签署人'),
    'procia.sig.request': ('Demander les signatures', 'Request the signatures', 'Solicitar las firmas', 'طلب التوقيعات', '署名を依頼', '请求签署'),
    'procia.sig.hint-validate': (
        'Validez d’abord le brouillon pour pouvoir demander les signatures.', 'Validate the draft first to be able to request the signatures.',
        'Valide primero el borrador para poder solicitar las firmas.', 'اعتمد المسودة أولاً لتتمكن من طلب التوقيعات.',
        '署名を依頼するには、まず下書きを確認してください。', '请先确认草稿，才能请求签署。'),
    'procia.sig.hint-person': (
        'Renseignez la personne de chaque signataire.', 'Choose the person for each signatory.', 'Indique la persona de cada firmante.',
        'حدّد الشخص لكل موقّع.', '各署名者の担当者を指定してください。', '请为每位签署人指定人员。'),
    'procia.sig.requested-toast': (
        'Demandes créées : envoyez-les par e-mail.', 'Requests created: send them by e-mail.', 'Solicitudes creadas: envíelas por correo electrónico.',
        'تم إنشاء الطلبات: أرسلها بالبريد الإلكتروني.', '依頼を作成しました：メールで送信してください。', '请求已创建：请通过电子邮件发送。'),
    'procia.sig.typed-mismatch': (
        'Saisissez exactement le nom indiqué et cochez la case.', 'Type exactly the name shown and tick the box.',
        'Escriba exactamente el nombre indicado y marque la casilla.', 'اكتب الاسم المعروض بالضبط وحدّد الخانة.',
        '表示された名前を正確に入力し、チェックを入れてください。', '请准确输入所示姓名并勾选方框。'),
    'procia.sig.approved': (
        'Procédure approuvée, version {$version}.', 'Procedure approved, version {$version}.', 'Procedimiento aprobado, versión {$version}.',
        'تم اعتماد الإجراء، الإصدار {$version}.', '手順書を承認しました（バージョン {$version}）。', '程序已批准，版本 {$version}。'),
    'procia.sig.step-up': (
        'La signature exige votre code à usage unique.', 'Signing requires your one-time code.', 'La firma requiere su código de un solo uso.',
        'يتطلّب التوقيع رمزك لمرة واحدة.', '署名にはワンタイムコードが必要です。', '签署需要您的一次性验证码。'),
    'procia.sig.save-failed': (
        'Les signataires n’ont pas pu être enregistrés.', 'The signatories could not be saved.', 'No se pudieron guardar los firmantes.',
        'تعذّر حفظ الموقّعين.', '署名者を保存できませんでした。', '无法保存签署人。'),
    'procia.sig.state-signed': ('Signé', 'Signed', 'Firmado', 'موقَّع', '署名済み', '已签署'),
    'procia.sig.state-pending': ('En attente', 'Pending', 'Pendiente', 'قيد الانتظار', '保留中', '待签署'),
    'procia.sig.state-none': ('Non demandé', 'Not requested', 'No solicitado', 'غير مطلوب', '未依頼', '未请求'),

    # ---------- versement à la GED ----------
    'procia.publish.intro': (
        'La procédure approuvée devient un document de la GED, classé sous le processus documentaire choisi.',
        'The approved procedure becomes a DMS document, filed under the chosen document process.',
        'El procedimiento aprobado se convierte en un documento de la GED, clasificado en el proceso documental elegido.',
        'يصبح الإجراء المعتمد مستندًا في نظام إدارة المستندات، مصنَّفًا ضمن العملية الوثائقية المختارة.',
        '承認された手順書は、選択した文書プロセスに分類された文書管理の文書になります。',
        '已批准的程序将成为文档管理中的文档，归入所选的文档流程。'),
    'procia.publish.loading': ('Chargement…', 'Loading…', 'Cargando…', 'جارٍ التحميل…', '読み込み中…', '加载中…'),
    'procia.publish.load-failed': (
        'Les processus documentaires n’ont pas pu être chargés.', 'The document processes could not be loaded.',
        'No se pudieron cargar los procesos documentales.', 'تعذّر تحميل العمليات الوثائقية.',
        '文書プロセスを読み込めませんでした。', '无法加载文档流程。'),
    'procia.publish.none': (
        'Aucun processus documentaire : créez-en un dans la GED.', 'No document process: create one in the DMS.',
        'Ningún proceso documental: cree uno en la GED.', 'لا توجد عملية وثائقية: أنشئ واحدة في نظام إدارة المستندات.',
        '文書プロセスがありません：文書管理で作成してください。', '没有文档流程：请在文档管理中创建。'),
    'procia.publish.process': ('Processus documentaire', 'Document process', 'Proceso documental', 'العملية الوثائقية', '文書プロセス', '文档流程'),
    'procia.publish.submit': ('Créer le document', 'Create the document', 'Crear el documento', 'إنشاء المستند', '文書を作成', '创建文档'),
    'procia.publish.link': ('Document GED : {$code}', 'DMS document: {$code}', 'Documento GED: {$code}', 'مستند إدارة المستندات: {$code}', '文書管理の文書：{$code}', '文档管理文档：{$code}'),
}
