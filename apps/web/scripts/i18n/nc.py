# -*- coding: utf-8 -*-
"""Table i18n - feature non-conformités (NC). id: (fr, en, es, ar, ja, zh)."""

TRANSLATIONS = {
    # Groupe de navigation « Non-conformite » : deux origines, deux entrees.
    'nav.non-conformite': ('Non-conformité', 'Nonconformity', 'No conformidad', 'عدم المطابقة', '不適合', '不合格'),
    'nav.nc-interne': ('NC interne', 'Internal NC', 'NC interna', 'عدم مطابقة داخلي', '内部不適合', '内部不合格'),
    'nav.nc-externe': ('NC externe (Réclamations)', 'External NC (Complaints)', 'NC externa (Reclamaciones)', 'عدم مطابقة خارجي (شكاوى)', '外部不適合（クレーム）', '外部不合格（投诉）'),
    'nc.list.title-internal': ('Non-conformités internes', 'Internal nonconformities', 'No conformidades internas', 'حالات عدم المطابقة الداخلية', '内部不適合', '内部不合格'),
    'nc.list.tile-total': ('Total', 'Total', 'Total', 'الإجمالي', '合計', '总数'),
    'nc.list.tile-open': ('Ouvertes', 'Open', 'Abiertas', 'مفتوحة', '未対応', '未处理'),
    'nc.list.tile-analysis': ('En analyse', 'Under analysis', 'En análisis', 'قيد التحليل', '分析中', '分析中'),
    'nc.list.tile-action': ('Action définie', 'Action defined', 'Acción definida', 'إجراء محدد', '対策決定', '已定措施'),
    'nc.list.tile-closed': ('Clôturées', 'Closed', 'Cerradas', 'مغلقة', '完了', '已关闭'),
    'nc.list.tile-cancelled': ('Annulées', 'Cancelled', 'Anuladas', 'ملغاة', '取消', '已取消'),
    'nc.list.title-external': ('Non-conformités externes (Réclamations)', 'External nonconformities (Complaints)', 'No conformidades externas (Reclamaciones)', 'حالات عدم المطابقة الخارجية (شكاوى)', '外部不適合（クレーム）', '外部不合格（投诉）'),
    'nc.list.subtitle-internal': (
        "Écarts détectés par l'organisation elle-même : autocontrôle, audit interne, revue.",
        'Gaps found by the organisation itself: self-inspection, internal audit, review.',
        'Desviaciones detectadas por la propia organización: autocontrol, auditoría interna, revisión.',
        'انحرافات اكتشفتها المؤسسة بنفسها: الرقابة الذاتية، التدقيق الداخلي، المراجعة.',
        '組織が自ら発見した逸脱：自主点検、内部監査、レビュー。',
        '组织自行发现的偏差：自检、内部审核、评审。'),
    'nc.list.subtitle-external': (
        "Écarts signalés du dehors : client, fournisseur, autorité, organisme certificateur.",
        'Gaps reported from outside: customer, supplier, authority, certification body.',
        'Desviaciones reportadas desde fuera: cliente, proveedor, autoridad, organismo certificador.',
        'انحرافات وردت من الخارج: العميل، المورّد، الجهة الرقابية، هيئة إصدار الشهادات.',
        '外部から報告された逸脱：顧客、サプライヤー、当局、認証機関。',
        '来自外部的偏差反馈：客户、供应商、监管机构、认证机构。'),
    # --- liste ---------------------------------------------------------------
    'nc.list.title': ('Non-conformités', 'Non-conformances', 'No conformidades', 'حالات عدم المطابقة', '不適合', '不合格项'),
    'nc.list.subtitle': ('Saisie terrain, analyse de cause racine, résolution et escalade CAPA — traçables de bout en bout.', 'Field capture, root-cause analysis, resolution and CAPA escalation — traceable end to end.', 'Captura en campo, análisis de causa raíz, resolución y escalado CAPA — trazables de extremo a extremo.', 'تسجيل ميداني، وتحليل السبب الجذري، والحل والتصعيد إلى CAPA — قابلة للتتبّع من البداية إلى النهاية.', '現場での記録、根本原因分析、解決、CAPAへのエスカレーション — 一貫してトレーサブル。', '现场录入、根本原因分析、解决与 CAPA 升级——全程可追溯。'),
    'nc.list.new-nc': ('Déclarer une NC', 'Report an NC', 'Declarar una NC', 'الإبلاغ عن عدم مطابقة', '不適合を報告', '上报不合格'),
    'nc.list.filter-severity': ('Filtrer par sévérité', 'Filter by severity', 'Filtrar por severidad', 'تصفية حسب الخطورة', '重大度で絞り込む', '按严重程度筛选'),
    'nc.list.filter-category': ('Filtrer par catégorie', 'Filter by category', 'Filtrar por categoría', 'تصفية حسب الفئة', 'カテゴリで絞り込む', '按类别筛选'),
    'nc.list.col-reference': ('Référence', 'Reference', 'Referencia', 'المرجع', '参照番号', '编号'),
    'nc.list.col-category': ('Catégorie', 'Category', 'Categoría', 'الفئة', 'カテゴリ', '类别'),
    'nc.list.col-severity': ('Sévérité', 'Severity', 'Severidad', 'الخطورة', '重大度', '严重程度'),
    'nc.list.col-detected': ('Détectée le', 'Detected on', 'Detectada el', 'تاريخ الاكتشاف', '検出日', '检测日期'),
    'nc.list.search-no-match': ('Aucun écart ne correspond à cette recherche.', 'No non-conformance matches this search.', 'Ninguna no conformidad coincide con esta búsqueda.', 'لا توجد حالة عدم مطابقة تطابق هذا البحث.', 'この検索に該当する不適合はありません。', '没有与此搜索匹配的不合格项。'),
    'nc.list.empty': ('Aucune non-conformité pour ce filtre.', 'No non-conformance for this filter.', 'Ninguna no conformidad para este filtro.', 'لا توجد حالات عدم مطابقة لهذا المرشّح.', 'このフィルターに該当する不適合はありません。', '此筛选条件下没有不合格项。'),
    'nc.list.pending-sync': ('En attente', 'Pending', 'Pendiente', 'قيد الانتظار', '保留中', '待处理'),
    'nc.list.pending-sync-tooltip': ('Sera synchronisée au retour du réseau', 'Will be synchronized once the network returns', 'Se sincronizará al volver la red', 'ستُزامَن عند عودة الشبكة', 'ネットワーク回復時に同期されます', '网络恢复后将同步'),
    'nc.list.paginator-aria': ('Pagination des non-conformités', 'Non-conformances pagination', 'Paginación de no conformidades', 'ترقيم صفحات حالات عدم المطابقة', '不適合のページネーション', '不合格项分页'),

    # --- création ------------------------------------------------------------
    'nc.create.title': ('Déclarer une non-conformité', 'Report a non-conformance', 'Declarar una no conformidad', 'الإبلاغ عن عدم مطابقة', '不適合を報告', '上报不合格项'),
    'nc.create.hint': ("Saisissez l'essentiel sur le terrain : la NC pourra être analysée et résolue ensuite. Hors-ligne, elle est mise en attente et synchronisée au retour du réseau.", 'Capture the essentials in the field: the NC can be analyzed and resolved later. Offline, it is queued and synchronized once the network returns.', 'Captura lo esencial en el campo: la NC podrá analizarse y resolverse después. Sin conexión, se pone en cola y se sincroniza al volver la red.', 'سجّل الأساسيات ميدانيًا: يمكن تحليل عدم المطابقة وحلّها لاحقًا. دون اتصال، تُدرَج في قائمة الانتظار وتُزامَن عند عودة الشبكة.', '現場で要点を記録します。不適合は後で分析・解決できます。オフライン時はキューに入り、ネットワーク回復時に同期されます。', '在现场录入要点：不合格项可稍后分析和解决。离线时将进入队列，网络恢复后同步。'),
    'nc.create.category': ('Catégorie', 'Category', 'Categoría', 'الفئة', 'カテゴリ', '类别'),
    'nc.create.severity': ('Sévérité', 'Severity', 'Severidad', 'الخطورة', '重大度', '严重程度'),
    'nc.create.title-placeholder': ('Ex. : Étiquetage lot manquant — ligne 1', 'E.g.: Missing batch label — line 1', 'Ej.: Falta etiqueta de lote — línea 1', 'مثال: ملصق الدفعة مفقود — الخط 1', '例：ロットラベル欠落 — ライン1', '例：批次标签缺失 — 1号线'),
    'nc.create.title-required': ('Le titre est requis.', 'The title is required.', 'El título es obligatorio.', 'العنوان مطلوب.', 'タイトルは必須です。', '标题为必填项。'),
    'nc.create.zone-placeholder': ('Ex. : Atelier conditionnement A', 'E.g.: Packaging workshop A', 'Ej.: Taller de envasado A', 'مثال: ورشة التعبئة A', '例：包装工程A', '例：包装车间 A'),
    'nc.create.description-placeholder': ('Constat, contexte, impact observé…', 'Observation, context, observed impact…', 'Observación, contexto, impacto observado…', 'الملاحظة، السياق، الأثر المُلاحَظ…', '所見、状況、確認された影響…', '观察、背景、所见影响……'),

    # La description est devenue OBLIGATOIRE : un titre seul ne dit ni ce qui a
    # été constaté, ni où, ni ce que ça a produit — et l'analyse de cause racine
    # part alors de rien.
    'nc.create.description-required': (
        "Décrivez le constat : sans description, l'écart n'est pas instruisible.",
        'Describe what was observed: without a description, the gap cannot be investigated.',
        'Describa la observación: sin descripción, la desviación no puede instruirse.',
        'صِف الملاحظة: بدون وصف، لا يمكن التحقيق في الانحراف.',
        '所見を記載してください。説明がないと逸脱を調査できません。',
        '请描述所见情况：没有描述，该偏差无法调查。'),
    'nc.create.use-location': ('Utiliser ma position', 'Use my location', 'Usar mi ubicación', 'استخدام موقعي', '現在地を使用', '使用我的位置'),
    'nc.create.clear-location': ('Retirer', 'Remove', 'Quitar', 'إزالة', '削除', '移除'),
    'nc.create.geo-label': ('Position :', 'Location:', 'Ubicación:', 'الموقع:', '位置：', '位置：'),
    'nc.create.geo-unsupported': ("La géolocalisation n'est pas disponible sur cet appareil.", 'Geolocation is not available on this device.', 'La geolocalización no está disponible en este dispositivo.', 'تحديد الموقع الجغرافي غير متاح على هذا الجهاز.', 'この端末では位置情報を利用できません。', '此设备不支持地理定位。'),
    'nc.create.geo-error': ('Impossible de récupérer la position.', 'Unable to retrieve the location.', 'No se pudo obtener la ubicación.', 'تعذّر الحصول على الموقع.', '位置を取得できませんでした。', '无法获取位置。'),
    'nc.create.photos-hint': ('Photos du constat — JPEG, PNG, WebP ou HEIC, 10 Mo et dix photos au maximum. Elles sont envoyées une fois la NC déclarée.', 'Photos of the observation — JPEG, PNG, WebP or HEIC, up to 10 MB and ten photos. They are sent once the NC is reported.', 'Fotos de la constatación — JPEG, PNG, WebP o HEIC, máximo 10 MB y diez fotos. Se envían una vez declarada la NC.', 'صور المعاينة — JPEG أو PNG أو WebP أو HEIC، بحد أقصى 10 ميغابايت وعشر صور. تُرسل بعد الإبلاغ عن عدم المطابقة.', '観察の写真 — JPEG、PNG、WebP、HEIC、最大10 MB・10枚まで。NCの報告後に送信されます。', '现场照片 — JPEG、PNG、WebP 或 HEIC，最多 10 MB、十张。不合格项上报后发送。'),
    'nc.create.section-observation': ('Le constat', 'The observation', 'La constatación', 'المُعاينة', '確認事項', '观察事实'),
    'nc.create.section-qualification': ('Qualification', 'Classification', 'Calificación', 'التصنيف', '分類', '定性'),
    'nc.create.section-where': ('Où, et sur quoi', 'Where, and on what', 'Dónde, y sobre qué', 'اين، وعلى ماذا', '場所と対象', '地点与对象'),
    'nc.create.section-attachments': ('Pièces', 'Attachments', 'Adjuntos', 'المرفقات', '添付', '附件'),
    'nc.create.description-hint': ('Ce qui a été constaté, où, et ce que ça a produit.', 'What was observed, where, and what it caused.', 'Lo constatado, dónde, y lo que produjo.', 'ما لوحظ، وأين، وما نتج عنه.', '何を、どこで確認し、何が起きたか。', '观察到什么、在哪里、造成了什么。'),
    'nc.create.blocked-title': ('Renseignez le titre pour pouvoir déclarer.', 'Fill in the title to report.', 'Complete el título para poder declarar.', 'أدخل العنوان لتتمكن من الإبلاغ.', '報告するにはタイトルを入力してください。', '填写标题后方可上报。'),
    'nc.create.blocked-description': ('Renseignez la description pour pouvoir déclarer.', 'Fill in the description to report.', 'Complete la descripción para poder declarar.', 'أدخل الوصف لتتمكن من الإبلاغ.', '報告するには説明を入力してください。', '填写描述后方可上报。'),
    'nc.create.submit': ('Déclarer', 'Report', 'Declarar', 'إبلاغ', '報告', '上报'),
    'nc.create.success': ('Non-conformité déclarée.', 'Non-conformance reported.', 'No conformidad declarada.', 'تم الإبلاغ عن عدم المطابقة.', '不適合を報告しました。', '已上报不合格项。'),
    'nc.create.success-offline': ('NC enregistrée hors-ligne — elle sera synchronisée au retour du réseau.', 'NC saved offline — it will be synchronized once the network returns.', 'NC guardada sin conexión — se sincronizará al volver la red.', 'تم حفظ عدم المطابقة دون اتصال — ستُزامَن عند عودة الشبكة.', '不適合をオフラインで保存しました — ネットワーク回復時に同期されます。', '不合格项已离线保存——网络恢复后将同步。'),

    # --- détail --------------------------------------------------------------
    'nc.detail.eyebrow': ('Non-conformité · Saisie terrain · Analyse · Résolution', 'Non-conformance · Field capture · Analysis · Resolution', 'No conformidad · Captura en campo · Análisis · Resolución', 'عدم مطابقة · تسجيل ميداني · تحليل · حل', '不適合 · 現場記録 · 分析 · 解決', '不合格项 · 现场录入 · 分析 · 解决'),
    'nc.detail.back-tooltip': ('Retour à la liste', 'Back to list', 'Volver a la lista', 'العودة إلى القائمة', '一覧に戻る', '返回列表'),
    'nc.detail.not-found': ('Non-conformité introuvable.', 'Non-conformance not found.', 'No conformidad no encontrada.', 'عدم المطابقة غير موجودة.', '不適合が見つかりません。', '未找到不合格项。'),
    'nc.detail.detected': ('Détectée le', 'Detected on', 'Detectada el', 'تاريخ الاكتشاف', '検出日', '检测日期'),
    'nc.detail.resolved': ('Résolue le', 'Resolved on', 'Resuelta el', 'تاريخ الحل', '解決日', '解决日期'),
    'nc.detail.closed': ('Clôturée le', 'Closed on', 'Cerrada el', 'تاريخ الإغلاق', 'クローズ日', '关闭日期'),
    'nc.detail.location': ('Position', 'Location', 'Ubicación', 'الموقع', '位置', '位置'),
    'nc.detail.capa-link': ('CAPA liée', 'Linked CAPA', 'CAPA vinculada', 'CAPA المرتبطة', '関連CAPA', '关联 CAPA'),
    'nc.detail.root-cause': ('Cause racine', 'Root cause', 'Causa raíz', 'السبب الجذري', '根本原因', '根本原因'),
    'nc.detail.resolution-note': ('Note de résolution', 'Resolution note', 'Nota de resolución', 'ملاحظة الحل', '解決ノート', '解决说明'),
    'nc.detail.photos': ('Pièces jointes', 'Attachments', 'Archivos adjuntos', 'المرفقات', '添付ファイル', '附件'),
    'nc.detail.start-analysis': ('Analyser', 'Analyze', 'Analizar', 'تحليل', '分析', '分析'),
    'nc.detail.start-analysis-tooltip': ("Démarrer l'analyse", 'Start analysis', 'Iniciar el análisis', 'بدء التحليل', '分析を開始', '开始分析'),
    'nc.detail.define-action': ('Définir action', 'Define action', 'Definir acción', 'تحديد الإجراء', 'アクションを定義', '定义措施'),
    'nc.detail.define-action-tooltip': ("Définir l'action corrective", 'Define the corrective action', 'Definir la acción correctiva', 'تحديد الإجراء التصحيحي', '是正処置を定義', '定义纠正措施'),
    'nc.detail.resolve': ('Résoudre', 'Resolve', 'Resolver', 'حل', '解決', '解决'),
    'nc.detail.resolve-tooltip': ('Résoudre la non-conformité', 'Resolve the non-conformance', 'Resolver la no conformidad', 'حل عدم المطابقة', '不適合を解決', '解决不合格项'),
    'nc.detail.close': ('Clôturer', 'Close', 'Cerrar', 'إغلاق', 'クローズ', '关闭'),
    'nc.detail.close-tooltip': ('Clôturer la non-conformité', 'Close the non-conformance', 'Cerrar la no conformidad', 'إغلاق عدم المطابقة', '不適合をクローズ', '关闭不合格项'),
    'nc.detail.cancel-tooltip': ('Annuler la non-conformité', 'Cancel the non-conformance', 'Cancelar la no conformidad', 'إلغاء عدم المطابقة', '不適合をキャンセル', '取消不合格项'),
    'nc.detail.cancel-confirm-title': ('Annuler cette non-conformité ?', 'Cancel this non-conformance?', '¿Cancelar esta no conformidad?', 'إلغاء عدم المطابقة هذه؟', 'この不適合をキャンセルしますか？', '取消此不合格项？'),
    'nc.detail.cancel-confirm-message': ('La non-conformité sera marquée comme annulée. Cette décision est traçable.', 'The non-conformance will be marked as cancelled. This decision is traceable.', 'La no conformidad se marcará como cancelada. Esta decisión es trazable.', 'سيتم وضع علامة على عدم المطابقة بأنها ملغاة. هذا القرار قابل للتتبّع.', '不適合はキャンセル済みとしてマークされます。この決定はトレーサブルです。', '该不合格项将被标记为已取消。此决定可追溯。'),
    'nc.detail.transition-success': ('Statut mis à jour.', 'Status updated.', 'Estado actualizado.', 'تم تحديث الحالة.', 'ステータスを更新しました。', '状态已更新。'),
    'nc.detail.transition-error': ('Erreur lors de la transition.', 'Error during the transition.', 'Error durante la transición.', 'خطأ أثناء الانتقال.', '遷移中にエラーが発生しました。', '状态转换时出错。'),

    # --- photos (upload binaire) ---------------------------------------------
    'nc.photos.add': ('Ajouter une pièce', 'Add an attachment', 'Añadir un archivo', 'إضافة مرفق', '添付ファイルを追加', '添加附件'),
    'nc.photos.empty': ('Aucune pièce jointe. Ajoutez une photo du terrain, ou le document qui constate le problème.', 'No attachments. Add a field photo, or the document that records the problem.', 'Sin archivos adjuntos. Añade una foto de campo o el documento que constata el problema.', 'لا توجد مرفقات. أضف صورة ميدانية أو المستند المُثبِت للمشكلة.', '添付ファイルがありません。現場の写真、または問題を記録した文書を追加してください。', '暂无附件。请添加现场照片或记录问题的文件。'),
    'nc.photos.delete-tooltip': ('Supprimer la pièce jointe', 'Delete the attachment', 'Eliminar el archivo adjunto', 'حذف المرفق', '添付ファイルを削除', '删除附件'),
    'nc.photos.delete-confirm-title': ('Supprimer cette photo ?', 'Delete this photo?', '¿Eliminar esta foto?', 'حذف هذه الصورة؟', 'この写真を削除しますか？', '删除此照片？'),
    'nc.photos.delete-confirm-message': ('La photo sera définitivement supprimée du stockage. Cette action est irréversible.', 'The photo will be permanently deleted from storage. This action cannot be undone.', 'La foto se eliminará permanentemente del almacenamiento. Esta acción es irreversible.', 'سيتم حذف الصورة نهائيًا من التخزين. لا يمكن التراجع عن هذا الإجراء.', '写真はストレージから完全に削除されます。この操作は取り消せません。', '照片将从存储中永久删除。此操作不可撤销。'),
    'nc.photos.delete-success': ('Photo supprimée.', 'Photo deleted.', 'Foto eliminada.', 'تم حذف الصورة.', '写真を削除しました。', '已删除照片。'),
    'nc.photos.delete-error': ('Échec de la suppression de la photo.', 'Failed to delete the photo.', 'Error al eliminar la foto.', 'فشل حذف الصورة.', '写真の削除に失敗しました。', '删除照片失败。'),
    'nc.photos.upload-success': ('Photo ajoutée.', 'Photo added.', 'Foto añadida.', 'تمت إضافة الصورة.', '写真を追加しました。', '已添加照片。'),
    'nc.photos.upload-error': ("Échec de l'ajout de la photo.", 'Failed to add the photo.', 'Error al añadir la foto.', 'فشل إضافة الصورة.', '写真の追加に失敗しました。', '添加照片失败。'),
    'nc.photos.upload-rejected': ('Fichier refusé — image (JPEG, PNG, WebP, HEIC) de 10 Mo maximum.', 'File rejected — image (JPEG, PNG, WebP, HEIC) up to 10 MB.', 'Archivo rechazado — imagen (JPEG, PNG, WebP, HEIC) de 10 MB como máximo.', 'تم رفض الملف — صورة (JPEG، PNG، WebP، HEIC) بحد أقصى 10 ميغابايت.', 'ファイルが拒否されました — 画像（JPEG、PNG、WebP、HEIC）は最大10MBです。', '文件被拒绝——图片（JPEG、PNG、WebP、HEIC）最大 10 MB。'),
    'nc.photos.upload-closed': ("Impossible d'ajouter une photo à une non-conformité clôturée ou annulée.", 'Cannot add a photo to a closed or cancelled non-conformance.', 'No se puede añadir una foto a una no conformidad cerrada o cancelada.', 'لا يمكن إضافة صورة إلى عدم مطابقة مغلقة أو ملغاة.', 'クローズまたはキャンセルされた不適合には写真を追加できません。', '无法向已关闭或已取消的不合格项添加照片。'),
    'nc.photos.storage-disabled': ('Stockage de photos non configuré sur cet environnement.', 'Photo storage is not configured on this environment.', 'El almacenamiento de fotos no está configurado en este entorno.', 'لم يتم تكوين تخزين الصور في هذه البيئة.', 'この環境では写真ストレージが設定されていません。', '此环境未配置照片存储。'),
    'nc.photos.offline-tooltip': ('Photos disponibles en ligne uniquement', 'Photos available online only', 'Fotos disponibles solo en línea', 'الصور متاحة عبر الإنترنت فقط', '写真はオンラインでのみ利用可能', '照片仅在线时可用'),
    'nc.photos.offline-note': ("Hors-ligne : l'ajout de photos est disponible uniquement en ligne.", 'Offline: adding photos is available online only.', 'Sin conexión: añadir fotos solo está disponible en línea.', 'دون اتصال: إضافة الصور متاحة عبر الإنترنت فقط.', 'オフライン：写真の追加はオンライン時のみ利用できます。', '离线：仅在线时可添加照片。'),
    'nc.photos.legacy-subtitle': ('URLs renseignées (sans envoi de fichier)', 'Entered URLs (without file upload)', 'URLs introducidas (sin subir archivo)', 'روابط مُدخَلة (بدون رفع ملف)', '入力されたURL（ファイルアップロードなし）', '已填写的 URL（未上传文件）'),

    # --- défauts visibles sur les photos (IA, ADR 0176) ----------------------
    'nc.photo-analysis.title': ('Défauts visibles sur les photos (IA)', 'Visible defects in photos (AI)', 'Defectos visibles en las fotos (IA)', 'العيوب الظاهرة في الصور (الذكاء الاصطناعي)', '写真に見える欠陥（AI）', '照片中的可见缺陷（AI）'),
    'nc.photo-analysis.intro': ("L'IA locale décrit ce qu'elle voit sur une photo jointe. Elle peut se tromper ou signaler un défaut qui n'existe pas : une personne vérifie, et rien n'est écrit dans la fiche.", 'The local AI describes what it sees in an attached photo. It can be wrong or report a defect that does not exist: a person checks, and nothing is written to the record.', 'La IA local describe lo que ve en una foto adjunta. Puede equivocarse o señalar un defecto que no existe: una persona lo verifica y nada se escribe en la ficha.', 'يصف الذكاء الاصطناعي المحلي ما يراه في صورة مرفقة. قد يخطئ أو يشير إلى عيب غير موجود: يتحقق شخص من ذلك، ولا يُكتب شيء في السجل.', 'ローカルAIが添付写真に見えるものを説明します。誤りや、存在しない欠陥を報告することがあります。必ず人が確認し、記録には何も書き込まれません。', '本地 AI 描述其在所附照片中看到的内容。它可能出错或报告并不存在的缺陷：须由人员核实，且不会写入记录。'),
    'nc.photo-analysis.no-photo': ('Joignez une photo JPEG ou PNG pour la faire analyser.', 'Attach a JPEG or PNG photo to have it analyzed.', 'Adjunte una foto JPEG o PNG para analizarla.', 'أرفق صورة JPEG أو PNG لتحليلها.', '分析するにはJPEGまたはPNGの写真を添付してください。', '请附上 JPEG 或 PNG 照片以进行分析。'),
    'nc.photo-analysis.analyze': ('Analyser les défauts', 'Analyze defects', 'Analizar los defectos', 'تحليل العيوب', '欠陥を分析', '分析缺陷'),
    'nc.photo-analysis.again': ("Relancer l'analyse", 'Run the analysis again', 'Repetir el análisis', 'إعادة التحليل', '再分析', '重新分析'),
    'nc.photo-analysis.running': ('Analyse en cours : elle peut prendre quelques minutes. Vous pouvez quitter la page.', 'Analysis in progress: it can take a few minutes. You can leave the page.', 'Análisis en curso: puede tardar unos minutos. Puede salir de la página.', 'التحليل جارٍ: قد يستغرق بضع دقائق. يمكنك مغادرة الصفحة.', '分析中です。数分かかることがあります。ページを離れても構いません。', '正在分析：可能需要几分钟。您可以离开此页面。'),
    'nc.photo-analysis.subject': ("Ce que montre la photo, selon l'IA :", 'What the photo shows, according to the AI:', 'Lo que muestra la foto, según la IA:', 'ما تظهره الصورة، وفق الذكاء الاصطناعي:', 'AIによる写真の内容：', 'AI 认为照片显示的内容：'),
    'nc.photo-analysis.none': ("L'IA ne relève aucun défaut visible.", 'The AI reports no visible defect.', 'La IA no señala ningún defecto visible.', 'لا يشير الذكاء الاصطناعي إلى أي عيب ظاهر.', 'AIは目に見える欠陥を報告していません。', 'AI 未发现可见缺陷。'),
    'nc.photo-analysis.confidence': ("Confiance déclarée par l'IA : {$INTERPOLATION} %", 'Confidence stated by the AI: {$INTERPOLATION}%', 'Confianza declarada por la IA: {$INTERPOLATION} %', 'الثقة التي يصرح بها الذكاء الاصطناعي: {$INTERPOLATION}٪', 'AIが示す信頼度：{$INTERPOLATION}％', 'AI 声明的置信度：{$INTERPOLATION}%'),
    'nc.photo-analysis.offline': ("Hors-ligne : l'analyse des photos est disponible uniquement en ligne.", 'Offline: photo analysis is available online only.', 'Sin conexión: el análisis de fotos solo está disponible en línea.', 'غير متصل: تحليل الصور متاح عبر الإنترنت فقط.', 'オフライン：写真の分析はオンラインでのみ利用できます。', '离线：照片分析仅在联网时可用。'),
    'nc.photo-analysis.start-error': ("L'analyse n'a pas pu être lancée.", 'The analysis could not be started.', 'No se pudo iniciar el análisis.', 'تعذر بدء التحليل.', '分析を開始できませんでした。', '无法启动分析。'),
    'nc.photo-analysis.external': ("Votre organisation utilise un fournisseur d'IA externe : les photos ne lui sont pas envoyées, l'analyse n'est donc pas disponible.", 'Your organization uses an external AI provider: photos are not sent to it, so the analysis is not available.', 'Su organización utiliza un proveedor de IA externo: las fotos no se le envían, por lo que el análisis no está disponible.', 'تستخدم مؤسستك مزود ذكاء اصطناعي خارجيًا: لا تُرسل إليه الصور، لذلك فالتحليل غير متاح.', '貴組織は外部のAIプロバイダーを使用しています。写真は送信されないため、分析は利用できません。', '贵组织使用外部 AI 提供商：照片不会发送给它，因此无法进行分析。'),
    'nc.photo-analysis.no-vision': ("Le modèle d'IA installé ne lit pas les images : l'analyse n'est pas disponible sur cet environnement.", 'The installed AI model does not read images: the analysis is not available on this environment.', 'El modelo de IA instalado no lee imágenes: el análisis no está disponible en este entorno.', 'نموذج الذكاء الاصطناعي المثبت لا يقرأ الصور: التحليل غير متاح في هذه البيئة.', 'インストールされているAIモデルは画像を読み取れません。この環境では分析を利用できません。', '已安装的 AI 模型无法读取图像：此环境不提供该分析。'),
    'nc.photo-analysis.busy': ("Trop d'analyses sont déjà en cours. Relancez dans quelques minutes.", 'Too many analyses are already in progress. Try again in a few minutes.', 'Ya hay demasiados análisis en curso. Vuelva a intentarlo en unos minutos.', 'هناك عدد كبير جدًا من التحليلات الجارية. أعد المحاولة بعد بضع دقائق.', '実行中の分析が多すぎます。数分後にもう一度お試しください。', '正在进行的分析过多。请几分钟后重试。'),
    'nc.photo-analysis.expired': ("L'analyse a dépassé son délai.", 'The analysis timed out.', 'El análisis superó su plazo.', 'تجاوز التحليل مهلته.', '分析が時間切れになりました。', '分析已超时。'),
    'nc.photo-analysis.failed': ("L'analyse n'a pas abouti.", 'The analysis did not complete.', 'El análisis no se completó.', 'لم يكتمل التحليل.', '分析は完了しませんでした。', '分析未完成。'),

    # --- résolution ----------------------------------------------------------

    # --- rejet d'une réclamation externe (ADR 0069) ---------------------------
    'nc.detail.reject': ('Rejeter', 'Reject', 'Rechazar', 'رفض', '却下', '驳回'),
    'nc.detail.reject-tooltip': (
        "Écarter la réclamation, motif à l'appui", 'Set the complaint aside, with a reason',
        'Descartar la reclamación, indicando el motivo', 'استبعاد الشكوى مع بيان السبب',
        '理由を添えてクレームを却下する', '说明理由后驳回投诉'),
    'nc.detail.rejection-reason': (
        'Motif du rejet', 'Reason for rejection', 'Motivo del rechazo',
        'سبب الرفض', '却下の理由', '驳回理由'),
    'nc.detail.rejected-at': (
        'Rejetée le', 'Rejected on', 'Rechazada el', 'تاريخ الرفض', '却下日', '驳回于'),
    'nc.list.tile-rejected': (
        'Rejetées', 'Rejected', 'Rechazadas', 'مرفوضة', '却下', '已驳回'),
    'nc.reject.title': (
        'Rejeter la réclamation', 'Reject the complaint', 'Rechazar la reclamación',
        'رفض الشكوى', 'クレームを却下する', '驳回投诉'),
    'nc.reject.submit': ('Rejeter', 'Reject', 'Rechazar', 'رفض', '却下', '驳回'),
    'nc.reject.hint': (
        "Dis pourquoi la réclamation n'est pas retenue : ce motif sera lu par le client et par l'auditeur, et restera attaché à",
        'Say why the complaint is not upheld: this reason will be read by the customer and by the auditor, and will stay attached to',
        'Indique por qué no se admite la reclamación: este motivo lo leerán el cliente y el auditor, y quedará vinculado a',
        'بيِّن سبب عدم قبول الشكوى: سيقرأ هذا السبب العميل والمُراجِع، وسيبقى مرتبطًا بـ',
        'クレームを認めない理由を記してください。この理由は顧客と監査人が読み、次の記録に残り続けます：',
        '请说明投诉不被采纳的原因：客户与审核员都会读到，并将始终附于'),
    'nc.reject.reason-label': (
        'Motif du rejet', 'Reason for rejection', 'Motivo del rechazo',
        'سبب الرفض', '却下の理由', '驳回理由'),
    'nc.reject.reason-placeholder': (
        'Hors périmètre contractuel, constat non reproduit, pièce non fournie…',
        'Outside contractual scope, finding not reproduced, evidence not supplied…',
        'Fuera del ámbito contractual, hallazgo no reproducido, prueba no aportada…',
        'خارج النطاق التعاقدي، لم يُعَد إنتاج الملاحظة، لم تُقدَّم الأدلة…',
        '契約範囲外、事象の再現なし、証拠の提出なし…',
        '超出合同范围、问题无法复现、未提供证据……'),
    'nc.reject.reason-required': (
        'Le motif du rejet est requis.', 'The reason for rejection is required.',
        'El motivo del rechazo es obligatorio.', 'سبب الرفض مطلوب.',
        '却下の理由は必須です。', '必须填写驳回理由。'),
    'nc.reject.blocked': (
        "Dites pourquoi la réclamation n'est pas retenue.",
        'Say why the complaint is not upheld.',
        'Indique por qué no se admite la reclamación.',
        'بيِّن سبب عدم قبول الشكوى.',
        'クレームを認めない理由を記してください。', '请说明投诉不被采纳的原因。'),
    'nc.reject.success': (
        'Réclamation rejetée.', 'Complaint rejected.', 'Reclamación rechazada.',
        'تم رفض الشكوى.', 'クレームを却下しました。', '投诉已驳回。'),
    'nc.reject.error': (
        'Rejet impossible.', 'Rejection failed.', 'Rechazo imposible.',
        'تعذَّر الرفض.', '却下できませんでした。', '无法驳回。'),
    # --- l'équipe en charge (D1 du 8D) ---------------------------------------
    'nc.create.section-team': (
        "Qui s’en occupe", 'Who handles it', 'Quién se encarga',
        'من يتولّى الأمر', '担当者', '由谁负责'),
    'nc.create.team-label': (
        'Équipe en charge', 'Team in charge', 'Equipo responsable',
        'الفريق المسؤول', '担当チーム', '负责团队'),
    'nc.create.team-hint': (
        "Le premier nommé pilote l’écart. Cette équipe est reprise en D1 du rapport 8D.",
        'The first person named leads. This team is carried into D1 of the 8D report.',
        'La primera persona designada es la responsable. Este equipo se recoge en el D1 del informe 8D.',
        'أول شخص مُسمّى هو القائد. يُنقل هذا الفريق إلى D1 في تقرير 8D.',
        '最初に指名された人がリーダーです。このチームは 8D 報告書の D1 に引き継がれます。',
        '第一位被指定者为负责人。该团队将带入 8D 报告的 D1。'),
    'nc.create.blocked-team': (
        "Nommez au moins une personne dans l’équipe en charge.",
        'Name at least one person in the team in charge.',
        'Designe al menos a una persona en el equipo responsable.',
        'سمِّ شخصًا واحدًا على الأقل في الفريق المسؤول.',
        '担当チームに少なくとも 1 名を指名してください。',
        '请在负责团队中至少指定一人。'),
    'nc.detail.team': (
        'Équipe en charge', 'Team in charge', 'Equipo responsable',
        'الفريق المسؤول', '担当チーム', '负责团队'),
    'nc.detail.team-edit': (
        "Modifier l’équipe", 'Change the team', 'Modificar el equipo',
        'تعديل الفريق', 'チームを変更', '修改团队'),
    'nc.detail.team-add': (
        'Ajouter une personne', 'Add a person', 'Añadir a una persona',
        'إضافة شخص', '担当者を追加', '添加人员'),
    'nc.detail.team-none': (
        "Aucune équipe nommée sur cet écart. Le D1 du rapport 8D restera à saisir.",
        'No team has been named on this issue. D1 of the 8D report will have to be filled in by hand.',
        'No se ha designado ningún equipo para esta desviación. El D1 del informe 8D deberá rellenarse a mano.',
        'لم يُسمَّ أي فريق لهذه الحالة. سيبقى D1 في تقرير 8D بحاجة إلى إدخال يدوي.',
        'この不適合にはチームが指名されていません。8D 報告書の D1 は手入力のままになります。',
        '此偏差尚未指定团队。8D 报告的 D1 仍需手动填写。'),
    'nc.detail.team-saved': (
        'Équipe enregistrée.', 'Team saved.', 'Equipo guardado.',
        'تم حفظ الفريق.', 'チームを保存しました。', '团队已保存。'),
    'nc.detail.team-failed': (
        "L’équipe n’a pas pu être enregistrée.", 'The team could not be saved.',
        'No se pudo guardar el equipo.', 'تعذّر حفظ الفريق.',
        'チームを保存できませんでした。', '无法保存该团队。'),
    # --- les schémas d'analyse de cause, lus sur la fiche --------------------
    'nc.detail.cause-analysis': (
        'Analyse de cause', 'Root cause analysis', 'Análisis de causa',
        'تحليل السبب', '原因分析', '原因分析'),
    'nc.detail.cause-open-whys': (
        "Dérouler l’analyse", 'Work through the analysis', 'Desarrollar el análisis',
        'متابعة التحليل', '分析を進める', '展开分析'),
    'nc.detail.cause-open-ishikawa': (
        'Travailler le diagramme', 'Work on the diagram', 'Trabajar el diagrama',
        'العمل على المخطط', '図を編集する', '编辑图表'),
    'nc.detail.cause-whys-empty': (
        "Aucun pourquoi n’a encore été posé. Déroulez l’analyse pour commencer.",
        'No “why” has been asked yet. Work through the analysis to begin.',
        'Todavía no se ha planteado ningún «por qué». Desarrolle el análisis para empezar.',
        'لم يُطرح أي سؤال «لماذا» بعد. تابع التحليل للبدء.',
        'まだ「なぜ」が立てられていません。分析を進めて始めてください。',
        '尚未提出任何「为什么」。展开分析以开始。'),
    'nc.detail.cause-ishikawa-empty': (
        "Aucune cause n’a encore été posée sur ce diagramme.",
        'No cause has been placed on this diagram yet.',
        'Todavía no se ha colocado ninguna causa en este diagrama.',
        'لم تُضف أي سبب إلى هذا المخطط بعد.',
        'この図にはまだ原因が置かれていません。',
        '此图尚未放入任何原因。'),
    # Au pluriel depuis l'ADR 0115 : un dossier porte plusieurs actions, et le 8D
    # les nomme separement (D3 confinement, D5 corrective, D6 prevention).
    'nc.detail.capa-action': (
        'Actions correctives', 'Corrective actions',
        'Acciones correctivas', 'الإجراءات التصحيحية',
        '是正対策', '纠正措施'),
}
