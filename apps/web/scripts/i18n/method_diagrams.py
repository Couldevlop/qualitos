# -*- coding: utf-8 -*-
"""Table i18n - representations graphiques des methodes (SS3.5).

Cascade des 5 Pourquoi et arete de poisson Ishikawa : ces chaines ne sont pas
des libelles d'interface mais l'EQUIVALENT ACCESSIBLE des dessins (title/desc
du SVG). Elles doivent donc dire ce que la figure montre, et renvoyer vers la
liste ou les cartes qui portent le texte integral.

id: (fr, en, es, ar, ja, zh).
"""

TRANSLATIONS = {

    # --- Cascade des 5 Pourquoi ------------------------------------------------
    'fivewhys.diagram.title': (
        'Cascade des pourquoi',
        'Chain of whys',
        'Cascada de porqués',
        'سلسلة الأسئلة «لماذا»',
        'なぜの連鎖',
        '为什么的层层递进'),
    'fivewhys.diagram.desc-concluded': (
        "Descente de {$count} pourquoi jusqu'à la cause racine. Le détail de chaque réponse "
        'est repris dans la liste qui suit.',
        'A descent of {$count} whys down to the root cause. Each answer is written out in '
        'full in the list below.',
        'Descenso de {$count} porqués hasta la causa raíz. El detalle de cada respuesta se '
        'recoge en la lista siguiente.',
        'تسلسل من {$count} أسئلة «لماذا» وصولًا إلى السبب الجذري. تفاصيل كل إجابة واردة في '
        'القائمة التالية.',
        '根本原因に至るまでの「なぜ」{$count} 段の連鎖です。各回答の全文は下のリストにあります。',
        '从表象逐层追问 {$count} 次直至根本原因。每条回答的完整内容见下方列表。'),
    'fivewhys.diagram.desc-open': (
        "Descente de {$count} pourquoi, sans cause racine conclue à ce jour. Le détail de "
        'chaque réponse est repris dans la liste qui suit.',
        'A descent of {$count} whys, with no root cause concluded yet. Each answer is '
        'written out in full in the list below.',
        'Descenso de {$count} porqués, sin causa raíz concluida por ahora. El detalle de '
        'cada respuesta se recoge en la lista siguiente.',
        'تسلسل من {$count} أسئلة «لماذا»، دون تحديد سبب جذري حتى الآن. تفاصيل كل إجابة '
        'واردة في القائمة التالية.',
        '「なぜ」{$count} 段の連鎖です。根本原因はまだ結論づけられていません。'
        '各回答の全文は下のリストにあります。',
        '已追问 {$count} 次，尚未得出根本原因。每条回答的完整内容见下方列表。'),
    'fivewhys.diagram.step': (
        'Pourquoi n°{$rank}',
        'Why no. {$rank}',
        'Porqué n.º {$rank}',
        'لماذا رقم {$rank}',
        'なぜ その{$rank}',
        '第 {$rank} 个为什么'),

    # --- Arête de poisson (Ishikawa) -------------------------------------------
    'ishikawa.diagram.title': (
        'Diagramme en arête de poisson',
        'Fishbone diagram',
        'Diagrama de espina de pescado',
        'مخطط عظم السمكة',
        '特性要因図（フィッシュボーン）',
        '鱼骨图'),
    # Les cartes de branche ayant disparu du détail, la description ne peut plus
    # y renvoyer : elle annonce l'action possible sur une cause, et pointe vers
    # l'équivalent textuel qui les remplace.
    'ishikawa.diagram.desc': (
        'Arête de poisson : {$branches} familles de causes et {$causes} causes, sous-causes comprises, convergeant vers le problème. Activez une cause ou une sous-cause pour lui ajouter un sous-pourquoi ; les sous-causes se lisent en retrait de leur parente.',
        'Fishbone: {$branches} cause families and {$causes} causes, sub-causes included, converging on the problem. Activate a cause or a sub-cause to add a sub-why to it; sub-causes are drawn indented from their parent.',
        'Espina de pescado: {$branches} familias de causas y {$causes} causas, subcausas incluidas, que convergen en el problema. Active una causa o una subcausa para añadirle un subporqué; las subcausas se leen con sangría respecto a su madre.',
        'مخطط عظم السمكة: {$branches} عائلات أسباب و{$causes} سببًا، بما فيها الأسباب الفرعية، تلتقي عند المشكلة. فعِّل سببًا أو سببًا فرعيًا لإضافة سؤال فرعي إليه؛ وتُرسم الأسباب الفرعية بإزاحة عن أصلها.',
        '特性要因図：{$branches} 系統の要因分類と、下位要因を含む要因 {$causes} 件が問題へ収束します。要因または下位要因を選ぶと下位の「なぜ」を追加できます。下位要因は親より字下げして描かれます。',
        '鱼骨图：{$branches} 类原因、{$causes} 条原因（含子原因）汇聚于该问题。激活某条原因或子原因即可为其添加子问题；子原因相对其父级缩进显示。'),

    # Nom accessible d'une cause SUR le dessin : le libellé y est tronqué à la
    # largeur de sa colonne, or c'est justement sur cette cause qu'on va cliquer.
    'ishikawa.diagram.cause-action': (
        'Ajouter un sous-pourquoi à : {$cause}',
        'Add a sub-why to: {$cause}',
        'Añadir un subporqué a: {$cause}',
        'إضافة سؤال فرعي إلى: {$cause}',
        '下位の「なぜ」を追加：{$cause}',
        '为以下原因添加子问题：{$cause}'),
    'ishikawa.diagram.cause-scored': (
        '{$label} — {$score}', '{$label} — {$score}', '{$label} — {$score}',
        '{$label} — {$score}', '{$label} — {$score}', '{$label} — {$score}'),
}
