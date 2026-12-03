# -*- coding: utf-8 -*-
"""Table i18n — extraction d'un registre d'écarts fournisseurs en classeur. id: (fr, en, es, ar, ja, zh).

Ces libellés ne servent pas qu'à l'écran : ils sont ENVOYÉS AU SERVEUR avec la
demande d'extraction, et deviennent les en-têtes du classeur. Le serveur ne
porte aucun mot destiné à être lu — il n'a ni messages.properties ni
MessageSource —, donc un en-tête absent d'ici sortirait sous son code
(REFERENCE, SUPPLIER_NAME…). C'est voulu : l'oubli se voit dans le fichier.

Les colonnes diffèrent de celles des écarts internes — un lot, une référence
pièce, une quantité, le 8D demandé et reçu —, d'où une table à part. Ce que les
deux extractions partagent, c'est la fenêtre de choix et le socle serveur.

Les valeurs codées (statut, gravité) ne sont PAS ici : elles ont déjà leurs
tables partagées, lues par les tuyaux statusLabel / severityLabel. Les booléens
du 8D réutilisent common.yes / common.no.
"""

TRANSLATIONS = {
    # --- ce que l'extraction couvre, dit avant le clic ---
    'suppliers.export.hint': (
        "L'extraction porte sur les écarts que la liste montre en ce moment, filtres compris — et non sur tout le registre.",
        'The export covers the records the list currently shows, filters included — not the whole register.',
        'La exportación abarca los registros que la lista muestra en este momento, filtros incluidos — no todo el registro.',
        'يشمل التصدير السجلات التي تعرضها القائمة حاليًا، بما في ذلك عوامل التصفية — وليس السجل بأكمله.',
        '抽出の対象は、現在リストに表示されている事象（フィルタ適用後）であり、台帳全体ではありません。',
        '导出范围为列表当前显示的记录（含筛选条件），而非整个登记册。'),

    # --- le nom du fichier et de l'onglet ---
    'suppliers.export.sheet': ('Écarts fournisseurs', 'Supplier non-conformities', 'No conformidades de proveedores', 'حالات عدم مطابقة الموردين', 'サプライヤー不適合', '供应商不合格项'),
    'suppliers.export.file': ('nc-fournisseurs', 'supplier-nc', 'nc-proveedores', 'supplier-nc', 'supplier-nc', 'supplier-nc'),

    # --- les seize colonnes ---
    'suppliers.export.col-reference': ('Référence', 'Reference', 'Referencia', 'المرجع', '参照番号', '编号'),
    'suppliers.export.col-supplier-code': ('Code fournisseur', 'Supplier code', 'Código de proveedor', 'رمز المورد', 'サプライヤーコード', '供应商代码'),
    'suppliers.export.col-supplier-name': ('Fournisseur', 'Supplier', 'Proveedor', 'المورد', 'サプライヤー', '供应商'),
    'suppliers.export.col-lot': ('Lot', 'Batch', 'Lote', 'الدفعة', 'ロット', '批次'),
    'suppliers.export.col-part-number': ('Référence pièce', 'Part number', 'Referencia de pieza', 'رقم القطعة', '部品番号', '零件号'),
    'suppliers.export.col-part-quantity': ('Quantité', 'Quantity', 'Cantidad', 'الكمية', '数量', '数量'),
    'suppliers.export.col-description': ('Description', 'Description', 'Descripción', 'الوصف', '説明', '描述'),
    'suppliers.export.col-severity': ('Gravité', 'Severity', 'Gravedad', 'الخطورة', '重大度', '严重程度'),
    'suppliers.export.col-status': ('Statut', 'Status', 'Estado', 'الحالة', 'ステータス', '状态'),
    'suppliers.export.col-detected-on': ('Détecté le', 'Detected on', 'Detectado el', 'تاريخ الاكتشاف', '検出日', '发现日期'),
    'suppliers.export.col-resolved-on': ('Résolu le', 'Resolved on', 'Resuelto el', 'تاريخ الحل', '解決日', '解决日期'),
    'suppliers.export.col-resolution': ('Résolution', 'Resolution', 'Resolución', 'الحل', '是正内容', '处理结果'),
    'suppliers.export.col-8d-requested': ('8D demandé', '8D requested', '8D solicitado', 'طُلب تقرير 8D', '8D要求', '已要求 8D'),
    'suppliers.export.col-8d-received': ('8D reçu', '8D received', '8D recibido', 'تم استلام تقرير 8D', '8D受領', '已收到 8D'),
    'suppliers.export.col-document-count': ('Documents', 'Documents', 'Documentos', 'المستندات', '文書数', '文档数'),
    'suppliers.export.col-created-at': ('Créé le', 'Created on', 'Creado el', 'تاريخ الإنشاء', '作成日', '创建日期'),
}
