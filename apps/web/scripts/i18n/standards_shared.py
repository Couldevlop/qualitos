# -*- coding: utf-8 -*-
"""Table i18n — normes qui partagent une clause (ADR 0183).

id: (fr, en, es, ar, ja, zh). L'origine se dit toujours : catalogue, ou IA à vérifier.
"""

TRANSLATIONS = {
    'standards.shared.title': (
        'Normes qui partagent cette clause',
        'Standards that share this clause',
        'Normas que comparten esta cláusula',
        'المعايير التي تشترك في هذا البند',
        'この箇条を共有する規格',
        '共有此条款的标准',
    ),
    'standards.shared.hint': (
        "Cochez les normes que cette pièce doit aussi prouver : elle y sera liée en même temps. Rien n'est coché d'avance.",
        'Tick the standards this item must also support: it will be linked to them at the same time. Nothing is ticked in advance.',
        'Marque las normas que este elemento también debe probar: se vinculará a ellas al mismo tiempo. Nada está marcado de antemano.',
        'حدد المعايير التي يجب أن يثبتها هذا المستند أيضًا: سيتم ربطه بها في الوقت نفسه. لا شيء محدد مسبقًا.',
        'この証拠を適用する規格にチェックを入れてください。同時に紐付けられます。事前に選択されている項目はありません。',
        '请勾选此证据还应证明的标准：将同时与其关联。默认不勾选任何项。',
    ),
    'standards.shared.origin-catalogue': (
        'Équivalence du catalogue',
        'Catalogue equivalence',
        'Equivalencia del catálogo',
        'تكافؤ من الفهرس',
        'カタログ上の同等箇条',
        '目录中的等效条款',
    ),
    'standards.shared.origin-ai': (
        "Proche selon l'IA, à vérifier",
        'Close according to AI, to be checked',
        'Próxima según la IA, por verificar',
        'قريب وفقًا للذكاء الاصطناعي، يجب التحقق منه',
        'AIによる類似判定（要確認）',
        'AI 认为相近，需核实',
    ),
    'standards.shared.loading': (
        'Recherche des autres normes adoptées qui partagent cette clause…',
        'Looking for other adopted standards that share this clause…',
        'Buscando otras normas adoptadas que comparten esta cláusula…',
        'جارٍ البحث عن المعايير المعتمدة الأخرى التي تشترك في هذا البند…',
        'この箇条を共有する採用済みの他規格を検索しています…',
        '正在查找共有此条款的其他已采用标准…',
    ),
    'standards.shared.failed': (
        "La recherche n'a pas abouti pour toutes vos normes : la liste peut être incomplète.",
        'The search did not complete for all your standards: the list may be incomplete.',
        'La búsqueda no se completó para todas sus normas: la lista puede estar incompleta.',
        'لم يكتمل البحث في جميع معاييركم: قد تكون القائمة غير كاملة.',
        '一部の規格で検索が完了しませんでした。一覧は不完全な可能性があります。',
        '未能对您的所有标准完成查找：列表可能不完整。',
    ),
    'standards.shared.none': (
        'Aucune autre norme adoptée ne partage cette clause.',
        'No other adopted standard shares this clause.',
        'Ninguna otra norma adoptada comparte esta cláusula.',
        'لا يوجد معيار معتمد آخر يشترك في هذا البند.',
        'この箇条を共有する採用済みの他規格はありません。',
        '没有其他已采用标准共有此条款。',
    ),
    'standards.detail.shared-linked': (
        "Preuve liée aussi à {$count} exigence(s) d'autres normes",
        'Evidence also linked to {$count} requirement(s) of other standards',
        'Evidencia vinculada también a {$count} requisito(s) de otras normas',
        'تم ربط الدليل أيضًا بعدد {$count} من متطلبات معايير أخرى',
        '他規格の要求事項{$count}件にも証拠を紐付けました',
        '证据还已关联到其他标准的 {$count} 项要求',
    ),
    'standards.detail.shared-error': (
        "La preuve est liée à cette norme, mais pas aux autres normes cochées : réessayez depuis chacune d'elles.",
        'The evidence is linked to this standard, but not to the other ticked standards: try again from each of them.',
        'La evidencia está vinculada a esta norma, pero no a las otras normas marcadas: vuelva a intentarlo desde cada una de ellas.',
        'تم ربط الدليل بهذا المعيار، ولكن ليس بالمعايير الأخرى المحددة: أعد المحاولة من كل منها.',
        '証拠はこの規格に紐付けられましたが、チェックした他規格には紐付けられていません。各規格の画面から再試行してください。',
        '证据已关联到此标准，但未关联到勾选的其他标准：请从各标准中重试。',
    ),
}
