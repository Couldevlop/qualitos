# -*- coding: utf-8 -*-
"""Le lot de corrections du 4 décembre : DMAIC, écart, indicateur, fournisseurs.

Ce que ces mots servent, dans l'ordre du lot.

DMAIC — chaque phase dit ce qui lui manque, et non la seule phase en cours :
le compte ne s'obtenait qu'après un « Avancer » refusé, donc on apprenait ce
qui bloquait en se faisant refuser le passage. « non renseigné » repère le
champ sur place, en ambre, sans le rouge du reproche.

DMAIC — le statut d'une action liée à une CAPA se LIT : il vient du dossier,
qui porte le travail et sa preuve (ADR 0151). La note dit d'où il vient, sans
quoi on chercherait le menu disparu. Les deux gestes — « Démarrer »,
« Terminer » — réutilisent les identifiants de l'écran du dossier CAPA : ce
sont les mêmes mots pour le même geste.

CAPA — l'origine « Projet DMAIC » remplace « Détection interne » pour les
dossiers nés d'une fiche de résolution : celle-ci ne les rattachait à rien.

ÉCART — la nature du constat se pose enfin au D2, là où l'on décrit le
problème ; et le jour de fabrication s'EFFACE, au lieu de ne pouvoir que se
remplacer par une autre date.

INDICATEUR — un relevé ne se mesure pas demain.

DROITS — le module fournisseurs n'avait aucune action au catalogue : ses
dix-huit routes tombaient sous le seul « authentifié ».

Les XLF sont GÉNÉRÉS depuis ces tables : ne jamais éditer `src/locale/*.xlf` à
la main, la CI rejoue la génération et refuse toute divergence.

Ordre des langues : fr, en, es, ar, ja, zh.
"""

TRANSLATIONS = {
    # ------------------------------------- DMAIC : ce qui manque, dans chaque phase
    'dmaic.res.pending-in-phase': (
        'champ(s) non renseigné(s) dans cette phase, repérés ci-dessous.',
        'field(s) not filled in this phase, marked below.',
        'campo(s) sin rellenar en esta fase, señalados a continuación.',
        'حقل (حقول) غير مُعبَّأ في هذه المرحلة، مُحدَّد أدناه.',
        'このフェーズで未記入の項目があります（下に表示）。',
        '本阶段有未填写的字段，已在下方标出。'),
    'dmaic.res.unanswered': (
        'non renseigné', 'not filled in', 'sin rellenar',
        'غير مُعبَّأ', '未記入', '未填写'),

    # ------------------------------------- DMAIC : le statut vient de la CAPA
    'dmaic.res.status-from-capa': (
        'porté par la CAPA',
        'held by the CAPA case',
        'lo lleva el expediente CAPA',
        'يحمله ملف الإجراء التصحيحي',
        'CAPA 案件が保持',
        '由 CAPA 档案承载'),
    'dmaic.res.capa-reload-failed': (
        "L'action a changé dans son dossier ; la fiche n'a pas pu le relire.",
        'The action changed in its case, but the sheet could not re-read it.',
        'La acción cambió en su expediente; la ficha no pudo volver a leerlo.',
        'تغيّر الإجراء في ملفه، ولم تتمكّن البطاقة من إعادة قراءته.',
        'アクションは案件側で変更されましたが、シートが再読み込みできませんでした。',
        '该行动已在其档案中变更，但表单未能重新读取。'),

    # ------------------------------------- CAPA : l'origine « projet DMAIC »
    'capa.source.dmaic-project': (
        'Projet DMAIC', 'DMAIC project', 'Proyecto DMAIC',
        'مشروع DMAIC', 'DMAIC プロジェクト', 'DMAIC 项目'),

    # ------------------------------------- Écart : la nature du constat, au D2
    'nc.8d.finding-nature': (
        'Nature du constat', 'Nature of finding', 'Naturaleza del hallazgo',
        'طبيعة الملاحظة', '所見の種類', '发现的性质'),
    'nc.8d.finding-nature-hint': (
        "Le classement fin, dans la famille de l'écart.",
        "The fine classification, within the finding's family.",
        'La clasificación fina, dentro de la familia del hallazgo.',
        'التصنيف الدقيق، داخل عائلة الملاحظة.',
        '所見の分類内での細分類です。',
        '在该不符合项所属类别下的细分类。'),

    # ------------------------------------- Écart : le jour de fabrication s'efface
    'nc.8d.manufactured-clear': (
        'Effacer la date de fabrication',
        'Clear the manufacturing date',
        'Borrar la fecha de fabricación',
        'مسح تاريخ التصنيع',
        '製造日を消去',
        '清除制造日期'),

    # ------------------------------------- Indicateur : pas de relevé à venir
    'kpis.measurement.start-in-future': (
        "Le début de période ne peut pas être après aujourd'hui.",
        'The period start cannot be later than today.',
        'El inicio del periodo no puede ser posterior a hoy.',
        'لا يمكن أن يكون بداية الفترة بعد اليوم.',
        '期間の開始日は本日より後にできません。',
        '周期开始日期不能晚于今天。'),

    # ------------------------------------- Droits : le module fournisseurs
    'authz.module.supplier': (
        'Qualité fournisseurs', 'Supplier quality', 'Calidad de proveedores',
        'جودة المورّدين', 'サプライヤー品質', '供应商质量'),
    'authz.perm.supplier-manage': (
        'Tenir le panel fournisseurs, ses audits et ses certificats',
        'Maintain the supplier panel, its audits and its certificates',
        'Mantener el panel de proveedores, sus auditorías y sus certificados',
        'إدارة قائمة المورّدين وتدقيقاتها وشهاداتها',
        'サプライヤー一覧・監査・認証を管理する',
        '维护供应商名录及其审核与证书'),
    'authz.perm.supplier-nc-declare': (
        'Déclarer un écart sur une livraison',
        'Report a non-conformity on a delivery',
        'Declarar una no conformidad en una entrega',
        'الإبلاغ عن عدم مطابقة في عملية تسليم',
        '納入に対する不適合を報告する',
        '对一次交付提出不符合项'),
    'authz.perm.supplier-nc-process': (
        'Instruire un écart fournisseur et réclamer son 8D',
        'Process a supplier non-conformity and request its 8D',
        'Instruir una no conformidad de proveedor y reclamar su 8D',
        'معالجة عدم مطابقة مورّد وطلب تقرير 8D الخاص بها',
        'サプライヤー不適合を処理し 8D を請求する',
        '处理供应商不符合项并索要其 8D 报告'),
    'authz.perm.supplier-document-manage': (
        "Verser et retirer les pièces d'un dossier fournisseur",
        'Add and remove the attachments of a supplier file',
        'Adjuntar y retirar los documentos de un expediente de proveedor',
        'إضافة وإزالة مستندات ملف المورّد',
        'サプライヤー資料の添付と削除',
        '添加和移除供应商档案的附件'),
}
