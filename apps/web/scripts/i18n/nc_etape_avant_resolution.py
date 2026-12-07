# -*- coding: utf-8 -*-
"""Table i18n - l'ecart qui porte deja une action n'a plus qu'a etre instruit.

Le refus de resoudre reclamait deux gestes des que l'ecart etait ouvert :
l'instruire, PUIS y inscrire une action. Or l'ecart endigue porte deja la
sienne -- on consigne le lot avant de savoir pourquoi --, et la phrase
designait donc un geste accompli, visible au D3 de la meme page. Ouvrir
l'analyse suffit alors : le dossier d'actions etant la, le serveur porte
l'ecart du meme geste a l'etape ou il se resout (`startAnalysis`).

id: (fr, en, es, ar, ja, zh)
"""

TRANSLATIONS = {
    'nc.detail.resolve-needs-analysis-only': (
        "Cet écart porte déjà une action, mais il n'est pas encore instruit. "
        "Lancez « Analyser » : son dossier d'actions étant ouvert, l'écart "
        "passe du même geste à l'étape où il se résout.",
        'This non-conformity already carries an action, but it has not been '
        'analysed yet. Start "Analyse": since its action case is open, the '
        'non-conformity moves in the same step to the stage where it can be '
        'resolved.',
        'Esta no conformidad ya tiene una acción, pero aún no se ha analizado. '
        'Inicie «Analizar»: al estar abierto su expediente de acciones, la no '
        'conformidad pasa con el mismo gesto a la etapa en la que se resuelve.',
        'تحمل حالة عدم المطابقة هذه إجراءً بالفعل، لكن لم يتم تحليلها بعد. '
        'ابدأ «التحليل»: بما أن ملف الإجراءات مفتوح، تنتقل الحالة بالخطوة '
        'نفسها إلى المرحلة التي تُحل فيها.',
        'この不適合には既にアクションがありますが、まだ分析されていません。'
        '「分析」を開始してください。アクション案件が開いているため、'
        '不適合は同じ操作で解決できる段階へ進みます。',
        '该不合格项已有措施，但尚未进行分析。请点击“分析”：由于其措施档案已打开，'
        '不合格项将同时进入可解决的阶段。'),
}
