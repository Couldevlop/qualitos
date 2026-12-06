# -*- coding: utf-8 -*-
"""Table i18n - récidive déclarée à la saisie (écarts et fournisseurs).

id: (fr, en, es, ar, ja, zh)
"""

TRANSLATIONS = {
    # --- Bloc des écarts antérieurs similaires (écart interne / externe) ---
    'nc.recurrence.section': (
        'Écarts antérieurs similaires trouvés',
        'Similar previous NCs found',
        'Desviaciones anteriores similares encontradas',
        'تم العثور على حالات سابقة مشابهة',
        '類似の過去の不適合が見つかりました',
        '找到类似的历史不符项',
    ),
    'nc.recurrence.hint': (
        "Même catégorie, même nature et même produit. Merci de les relire avant de "
        "créer cette NC, et de cocher ceux qui sont le même problème.",
        'Same category, nature and product. Please re-read them before creating this '
        'NC, and tick the ones that are the same issue.',
        'Misma categoría, misma naturaleza y mismo producto. Vuelva a leerlas antes de '
        'crear esta NC y marque las que sean el mismo problema.',
        'الفئة والطبيعة والمنتج نفسها. يُرجى مراجعتها قبل إنشاء هذه الحالة، وتحديد ما '
        'يمثّل المشكلة نفسها.',
        '同じ分類・性質・製品です。この不適合を作成する前に再読し、同じ問題である'
        'ものにチェックを入れてください。',
        '类别、性质和产品相同。请在创建本不符项前重新阅读，并勾选属于同一问题的项。',
    ),
    'nc.recurrence.same': (
        'Même écart',
        'Same NC',
        'Misma desviación',
        'الحالة نفسها',
        '同じ不適合',
        '同一不符项',
    ),
    'nc.recurrence.add-batch': (
        'Ajouter un lot ou un ordre de fabrication (optionnel)',
        'Add a lot or work order (optional)',
        'Añadir un lote u orden de fabricación (opcional)',
        'إضافة دفعة أو أمر عمل (اختياري)',
        'ロットまたは製造指示を追加（任意）',
        '添加批次或工单（可选）',
    ),
    'nc.recurrence.review': (
        'Relire',
        'Review',
        'Revisar',
        'مراجعة',
        '再読',
        '查看',
    ),
    'nc.recurrence.manufactured-on': (
        "Quand le produit de ce nouvel écart a-t-il été fabriqué ?",
        'When was the product of this new NC manufactured?',
        '¿Cuándo se fabricó el producto de esta nueva desviación?',
        'متى تم تصنيع منتج هذه الحالة الجديدة؟',
        'この新しい不適合の製品はいつ製造されましたか？',
        '本次不符项的产品是何时制造的？',
    ),
    'nc.recurrence.manufactured-on-required': (
        "Une récidive reconnue a besoin de cette date : sans elle, elle ne mesure rien.",
        'A declared recurrence needs this date: without it, it measures nothing.',
        'Una recurrencia declarada necesita esta fecha: sin ella, no mide nada.',
        'التاريخ مطلوب للتكرار المعلن؛ بدونه لا يقيس شيئًا.',
        '宣言された再発にはこの日付が必要です。これがなければ何も測れません。',
        '已申明的复发需要此日期；缺少它便无从衡量。',
    ),
    'nc.recurrence.batch': (
        'Lot ou ordre de fabrication',
        'Batch or work order',
        'Lote u orden de fabricación',
        'الدفعة أو أمر العمل',
        'ロットまたは製造指示',
        '批次或工单',
    ),
    'nc.recurrence.batch-hint': (
        "Facultatif, s'il est connu.",
        'Optional, if known.',
        'Opcional, si se conoce.',
        'اختياري إن كان معروفًا.',
        '任意（分かる場合）。',
        '可选（如已知）。',
    ),

    # --- Fenêtre de relecture (lecture seule) ---
    'nc.recurrence.summary-close': (
        'Fermer',
        'Close',
        'Cerrar',
        'إغلاق',
        '閉じる',
        '关闭',
    ),
    'nc.recurrence.summary-loading': (
        "Lecture de l'écart…",
        'Loading the NC…',
        'Cargando la desviación…',
        'جارٍ التحميل…',
        '読み込み中…',
        '正在读取…',
    ),
    'nc.recurrence.summary-failed': (
        "Cet écart n'a pas pu être lu. Il a peut-être été supprimé, ou il ne vous est "
        "pas accessible.",
        'This NC could not be read. It may have been deleted, or it is not accessible to you.',
        'No se pudo leer esta desviación. Puede haber sido eliminada o no es accesible.',
        'تعذّر قراءة هذه الحالة؛ ربما حُذفت أو أنها غير متاحة لك.',
        'この不適合を読み取れませんでした。削除された、または閲覧権限がない可能性があります。',
        '无法读取此不符项。它可能已被删除，或您无权访问。',
    ),
    'nc.recurrence.summary-statement': (
        'Constat',
        'Statement',
        'Constatación',
        'الملاحظة',
        '所見',
        '问题陈述',
    ),
    'nc.recurrence.summary-no-statement': (
        'Aucun constat saisi.',
        'No statement recorded.',
        'Sin constatación registrada.',
        'لا توجد ملاحظة مسجّلة.',
        '所見の記録なし。',
        '未填写问题陈述。',
    ),
    'nc.recurrence.summary-root-cause': (
        'Cause racine retenue',
        'Root cause retained',
        'Causa raíz retenida',
        'السبب الجذري المعتمد',
        '特定された根本原因',
        '已确定的根本原因',
    ),
    'nc.recurrence.summary-no-root-cause': (
        "Aucune cause racine retenue : cet écart n'a pas été analysé jusque-là.",
        'No root cause retained: this NC was not analysed that far.',
        'Sin causa raíz: esta desviación no se analizó hasta ese punto.',
        'لم يتم تحديد سبب جذري؛ لم تُحلَّل هذه الحالة إلى هذا الحد.',
        '根本原因は特定されていません。この不適合はそこまで分析されていません。',
        '未确定根本原因：此不符项尚未分析到该程度。',
    ),
    'nc.recurrence.summary-actions': (
        "Actions nées de cet écart",
        'Actions born of this NC',
        'Acciones derivadas de esta desviación',
        'الإجراءات الناتجة عن هذه الحالة',
        'この不適合から生じた処置',
        '由此不符项产生的行动',
    ),
    'nc.recurrence.summary-no-actions': (
        "Aucune action n'a été ouverte sur cet écart.",
        'No action was opened on this NC.',
        'No se abrió ninguna acción sobre esta desviación.',
        'لم يتم فتح أي إجراء على هذه الحالة.',
        'この不適合に対する処置は開始されていません。',
        '未针对此不符项开展任何行动。',
    ),
}
