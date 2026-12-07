# -*- coding: utf-8 -*-
"""Table i18n - rapport 8D : le refus faute de second facteur.

L'emission signe et ancre une preuve opposable : le serveur l'exige au palier
fort. Une connexion ordinaire ne vaut pas ce palier, meme si un code a ete
saisi a l'ouverture de session -- il ne s'obtient qu'en le DEMANDANT. L'ecran
le dit et propose le geste, au lieu d'un « Emission impossible » qui laissait
chercher. id: (fr, en, es, ar, ja, zh)."""

TRANSLATIONS = {
    'nc.8d.step-up': (
        "L'émission du rapport exige votre code à usage unique.",
        'Issuing the report requires your one-time code.',
        'La emisión del informe requiere su código de un solo uso.',
        'يتطلب إصدار التقرير رمزك لمرة واحدة.',
        'レポートの発行にはワンタイムコードが必要です。',
        '签发报告需要您的一次性验证码。'),
}
