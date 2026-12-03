# -*- coding: utf-8 -*-
"""Table i18n — la date de fabrication du lot, au D2 de la fiche d'écart. id: (fr, en, es, ar, ja, zh).

Elle se saisit au D2 et se relit sur la fiche close, mais n'entre PAS dans le
rapport 8D : le D2 du rapport est tenu à sept faits, et le jour de production de
notre lot est une donnée d'atelier — elle sert à borner un tri ou un rappel chez
nous, pas à être remise au client.
"""

TRANSLATIONS = {
    'nc.8d.manufactured': ('Date de fabrication', 'Manufacturing date', 'Fecha de fabricación', 'تاريخ التصنيع', '製造日', '生产日期'),
    'nc.8d.manufactured-hint': (
        "Le jour où le lot a été fabriqué, s'il est connu.",
        'The day the batch was manufactured, if known.',
        'El día en que se fabricó el lote, si se conoce.',
        'اليوم الذي صُنعت فيه الدفعة، إن كان معروفًا.',
        'ロットが製造された日（判明している場合）。',
        '该批次的生产日期（如已知）。'),
}
