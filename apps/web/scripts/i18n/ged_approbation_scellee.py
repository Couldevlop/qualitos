# -*- coding: utf-8 -*-
"""Table i18n — approbation scellée hors de la GED (ADR 0168). id: (fr, en, es, ar, ja, zh).

Couvre la carte de la fiche document qui montre, pour une version approuvée et
scellée dans « Nouveau processus », ses signataires, son empreinte et sa
référence d'ancrage.
"""

TRANSLATIONS = {
    'documents.detail.sealed-title': (
        'Approbation scellée', 'Sealed approval', 'Aprobación sellada',
        'اعتماد مختوم', '封印済みの承認', '已封印的批准'),
    'documents.detail.sealed-by-procedure': (
        'Approuvée et scellée dans Nouveau processus',
        'Approved and sealed in New process',
        'Aprobada y sellada en Nuevo proceso',
        'معتمد ومختوم في «عملية جديدة»',
        '「新しいプロセス」で承認・封印済み',
        '已在“新流程”中批准并封印'),
    'documents.detail.sealed-signatories': (
        'Signataires', 'Signatories', 'Firmantes', 'الموقّعون', '署名者', '签署人'),
    'documents.detail.sealed-hash': (
        'Empreinte SHA-256', 'SHA-256 fingerprint', 'Huella SHA-256',
        'بصمة SHA-256', 'SHA-256 フィンガープリント', 'SHA-256 指纹'),
    'documents.detail.sealed-anchor': (
        "Référence d'ancrage", 'Anchoring reference', 'Referencia de anclaje',
        'مرجع الترسيخ', 'アンカリング参照', '锚定引用'),
}
