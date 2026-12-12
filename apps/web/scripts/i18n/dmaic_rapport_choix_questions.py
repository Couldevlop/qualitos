# -*- coding: utf-8 -*-
"""Rapport client DMAIC : choisir les questions à extraire, phase par phase.

Avant l'extraction, chaque phase demande « Voulez-vous tout extraire ? ».
« Non » déplie ses questions, toutes cochées ; on décoche celles à laisser
hors du rapport. Les réponses Oui / Non, « Annuler » et « Extraire »
réutilisent common.yes, common.no, common.cancel et nc.export.submit ; les noms
de phase, dmaic.res.phase.*.

Les XLF sont GÉNÉRÉS depuis ces tables : ne jamais éditer `src/locale/*.xlf` à
la main, la CI rejoue la génération et refuse toute divergence.

Ordre des langues : fr, en, es, ar, ja, zh.
"""

TRANSLATIONS = {
    'dmaic.res.report-pick.title': (
        'Rapport client : questions à extraire',
        'Customer report: questions to export',
        'Informe al cliente: preguntas a exportar',
        'تقرير العميل: الأسئلة المراد استخراجها',
        '顧客報告書：出力する質問',
        '客户报告：要导出的问题'),
    'dmaic.res.report-pick.intro': (
        'Pour chaque phase, extrayez tout, ou décochez les questions à laisser hors du rapport.',
        'For each phase, export everything, or untick the questions to leave out of the report.',
        'Para cada fase, exporte todo o desmarque las preguntas que quiera dejar fuera del informe.',
        'لكل مرحلة، استخرج كل شيء، أو أزل التحديد عن الأسئلة التي تريد استبعادها من التقرير.',
        'フェーズごとに、すべて出力するか、報告書から外す質問のチェックを外してください。',
        '对每个阶段，可全部导出，或取消勾选不想写入报告的问题。'),
    'dmaic.res.report-pick.ask': (
        'Voulez-vous tout extraire ?',
        'Do you want to export everything?',
        '¿Desea exportarlo todo?',
        'هل تريد استخراج كل شيء؟',
        'すべて出力しますか？',
        '是否全部导出？'),
}
