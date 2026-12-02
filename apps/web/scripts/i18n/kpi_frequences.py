# -*- coding: utf-8 -*-
"""Table i18n - la frequence d'un KPI est le mois, et ne se choisit plus.

Les objectifs qualite et leur revue se tiennent au mois : un releve d'une autre
cadence ne tombait dans aucune de leurs fenetres. Le champ reste affiche, en
lecture seule, pour que l'ecran dise la cadence au lieu de la taire.
id: (fr, en, es, ar, ja, zh)."""

TRANSLATIONS = {
    'kpis.dialog.frequency-monthly': (
        'Mensuelle', 'Monthly', 'Mensual',
        'شهري', '月次', '每月'),
}
