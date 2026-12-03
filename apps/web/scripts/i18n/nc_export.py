# -*- coding: utf-8 -*-
"""Table i18n — extraction d'un registre d'écarts en classeur (§4.3). id: (fr, en, es, ar, ja, zh).

Ces libellés ne servent pas qu'à l'écran : ils sont ENVOYÉS AU SERVEUR avec la
demande d'extraction, et deviennent les en-têtes du classeur. Le serveur ne
porte aucun mot destiné à être lu — il n'a ni messages.properties ni
MessageSource —, donc un en-tête absent d'ici sortirait sous son code
(REFERENCE, CUSTOMER…). C'est voulu : l'oubli se voit dans le fichier.

Les valeurs codées (état, gravité, catégorie) ne sont PAS ici : elles ont déjà
leurs tables partagées, lues par les tuyaux statusLabel / severityLabel /
ncCategoryLabel. Seule l'origine manquait.
"""

TRANSLATIONS = {
    # --- la colonne « Client » de la liste externe ---
    'nc.list.col-customer': ('Client', 'Customer', 'Cliente', 'العميل', '顧客', '客户'),

    # --- l'origine : aucune table partagée ne la portait ---
    'nc.origin.internal': ('Interne', 'Internal', 'Interno', 'داخلي', '内部', '内部'),
    'nc.origin.external': ('Externe', 'External', 'Externo', 'خارجي', '外部', '外部'),

    # --- la fenêtre ---
    'nc.export.open': ('Extraire en XLS', 'Export to XLS', 'Exportar a XLS', 'تصدير إلى XLS', 'XLSで抽出', '导出为 XLS'),
    'nc.export.title': ('Colonnes à extraire', 'Columns to export', 'Columnas a exportar', 'الأعمدة المطلوب تصديرها', '抽出する列', '要导出的列'),
    'nc.export.hint': (
        "L'extraction porte sur les écarts que la liste montre en ce moment, filtres compris — et non sur tout le registre.",
        'The export covers the records the list currently shows, filters included — not the whole register.',
        'La exportación abarca los registros que la lista muestra en este momento, filtros incluidos — no todo el registro.',
        'يشمل التصدير السجلات التي تعرضها القائمة حاليًا، بما في ذلك عوامل التصفية — وليس السجل بأكمله.',
        '抽出の対象は、現在リストに表示されている事象（フィルタ適用後）であり、台帳全体ではありません。',
        '导出范围为列表当前显示的记录（含筛选条件），而非整个登记册。'),
    'nc.export.select-all': ('Tout cocher', 'Select all', 'Seleccionar todo', 'تحديد الكل', 'すべて選択', '全选'),
    'nc.export.select-none': ('Tout décocher', 'Clear all', 'Desmarcar todo', 'إلغاء تحديد الكل', 'すべて解除', '全部取消'),
    'nc.export.submit': ('Extraire', 'Export', 'Exportar', 'تصدير', '抽出', '导出'),
    'nc.export.count': (
        '{$CHOSEN} colonne(s) sur {$TOTAL}',
        '{$CHOSEN} of {$TOTAL} columns',
        '{$CHOSEN} de {$TOTAL} columnas',
        '{$CHOSEN} من {$TOTAL} أعمدة',
        '{$TOTAL} 列中 {$CHOSEN} 列',
        '{$TOTAL} 列中的 {$CHOSEN} 列'),
    'nc.export.min-one': (
        'Cochez au moins une colonne : un classeur sans colonne ne dit rien.',
        'Select at least one column: a workbook with no column says nothing.',
        'Marque al menos una columna: un libro sin columnas no dice nada.',
        'حدِّد عمودًا واحدًا على الأقل: مصنَّف بلا أعمدة لا يفيد بشيء.',
        '少なくとも1列を選択してください。列のない表は何も伝えません。',
        '请至少选择一列：没有列的工作簿说明不了任何问题。'),
    'nc.export.failed': ('Extraction impossible.', 'Export failed.', 'Exportación imposible.', 'التصدير غير ممكن.', '抽出できませんでした。', '导出失败。'),

    # --- le nom du fichier et de l'onglet ---
    'nc.export.sheet-external': ('Réclamations', 'Complaints', 'Reclamaciones', 'الشكاوى', '苦情', '客户投诉'),
    'nc.export.sheet-internal': ('Non-conformités', 'Non-conformities', 'No conformidades', 'حالات عدم المطابقة', '不適合', '不合格项'),
    'nc.export.file-external': ('reclamations', 'complaints', 'reclamaciones', 'complaints', 'complaints', 'complaints'),
    'nc.export.file-internal': ('non-conformites', 'non-conformities', 'no-conformidades', 'non-conformities', 'non-conformities', 'non-conformities'),

    # --- les dix-sept colonnes ---
    'nc.export.col-reference': ('Référence', 'Reference', 'Referencia', 'المرجع', '参照番号', '编号'),
    'nc.export.col-title': ('Titre', 'Title', 'Título', 'العنوان', 'タイトル', '标题'),
    'nc.export.col-customer': ('Client', 'Customer', 'Cliente', 'العميل', '顧客', '客户'),
    'nc.export.col-category': ('Catégorie', 'Category', 'Categoría', 'الفئة', 'カテゴリ', '类别'),
    'nc.export.col-subcategory': ('Nature', 'Nature', 'Naturaleza', 'الطبيعة', '種別', '性质'),
    'nc.export.col-severity': ('Gravité', 'Severity', 'Gravedad', 'الخطورة', '重大度', '严重程度'),
    'nc.export.col-status': ('Statut', 'Status', 'Estado', 'الحالة', 'ステータス', '状态'),
    'nc.export.col-origin': ('Origine', 'Origin', 'Origen', 'المصدر', '発生元', '来源'),
    'nc.export.col-product': ('Produit', 'Product', 'Producto', 'المنتج', '製品', '产品'),
    'nc.export.col-batch': ('Lot', 'Batch', 'Lote', 'الدفعة', 'ロット', '批次'),
    'nc.export.col-reporter': ('Détecté par', 'Detected by', 'Detectado por', 'اكتشفه', '検出者', '发现人'),
    'nc.export.col-detected-at': ('Détecté le', 'Detected on', 'Detectado el', 'تاريخ الاكتشاف', '検出日', '发现日期'),
    'nc.export.col-created-at': ('Créé le', 'Created on', 'Creado el', 'تاريخ الإنشاء', '作成日', '创建日期'),
    'nc.export.col-description': ('Description', 'Description', 'Descripción', 'الوصف', '説明', '描述'),
    'nc.export.col-root-cause': ('Cause racine', 'Root cause', 'Causa raíz', 'السبب الجذري', '根本原因', '根本原因'),
    'nc.export.col-resolved-at': ('Résolu le', 'Resolved on', 'Resuelto el', 'تاريخ الحل', '解決日', '解决日期'),
    'nc.export.col-closed-at': ('Clos le', 'Closed on', 'Cerrado el', 'تاريخ الإغلاق', '完了日', '关闭日期'),
}
