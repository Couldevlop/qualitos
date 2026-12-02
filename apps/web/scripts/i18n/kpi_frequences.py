# -*- coding: utf-8 -*-
"""Table i18n - les cadences de releve d'un KPI, en toutes lettres.

La frequence ne se choisit plus -- elle est le mois --, mais le champ se lit
sur la valeur enregistree : la fenetre sert AUSSI a modifier un KPI existant,
et un indicateur trimestriel y afficherait « Mensuelle » tout en enregistrant
« trimestrielle ». Les sept cadences sont donc traduites, et non la seule.
Elles s'affichaient jusqu'ici en code brut (« MONTHLY »).
id: (fr, en, es, ar, ja, zh)."""

TRANSLATIONS = {
    'kpis.frequency.realtime': (
        'Temps réel', 'Real time', 'Tiempo real',
        'الوقت الفعلي', 'リアルタイム', '实时'),
    'kpis.frequency.daily': (
        'Quotidienne', 'Daily', 'Diaria',
        'يومي', '日次', '每日'),
    'kpis.frequency.weekly': (
        'Hebdomadaire', 'Weekly', 'Semanal',
        'أسبوعي', '週次', '每周'),
    'kpis.frequency.monthly': (
        'Mensuelle', 'Monthly', 'Mensual',
        'شهري', '月次', '每月'),
    'kpis.frequency.quarterly': (
        'Trimestrielle', 'Quarterly', 'Trimestral',
        'ربع سنوي', '四半期', '每季度'),
    'kpis.frequency.yearly': (
        'Annuelle', 'Yearly', 'Anual',
        'سنوي', '年次', '每年'),
    'kpis.frequency.on-demand': (
        'À la demande', 'On demand', 'A demanda',
        'عند الطلب', '随時', '按需'),
}
