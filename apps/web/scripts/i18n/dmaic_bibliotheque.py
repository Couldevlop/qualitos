# -*- coding: utf-8 -*-
"""Table i18n - la bibliotheque de detrompeurs se modifie depuis le DMAIC.

Le catalogue de la plateforme se lit ; les dispositifs de la bibliotheque du
client se modifient ou se retirent.

id: (fr, en, es, ar, ja, zh)
"""

TRANSLATIONS = {
    'dmaic.detail.pokayoke-library': (
        'Bibliothèque', 'Library', 'Biblioteca', 'المكتبة', 'ライブラリ', '库'),
    'pokayoke.library.title': (
        'Bibliothèque de détrompeurs', 'Mistake-proofing library',
        'Biblioteca de dispositivos antierror', 'مكتبة أجهزة منع الأخطاء',
        'ポカヨケ・ライブラリ', '防错装置库'),
    'pokayoke.library.subtitle': (
        'Le catalogue de la plateforme se lit ; les dispositifs de votre bibliothèque se modifient ou se retirent.',
        'The platform catalogue is read-only; devices in your library can be edited or removed.',
        'El catálogo de la plataforma es de solo lectura; los dispositivos de su biblioteca se pueden modificar o retirar.',
        'كتالوج المنصة للقراءة فقط؛ أما أجهزة مكتبتكم فيمكن تعديلها أو سحبها.',
        'プラットフォームのカタログは閲覧のみです。自社ライブラリの装置は編集・削除できます。',
        '平台目录仅供查阅；您库中的装置可以修改或移除。'),
    'pokayoke.library.own': (
        'Votre bibliothèque', 'Your library', 'Su biblioteca', 'مكتبتكم',
        '自社ライブラリ', '您的库'),
    'pokayoke.library.shared': (
        'Catalogue', 'Catalogue', 'Catálogo', 'الكتالوج', 'カタログ', '目录'),
    'pokayoke.library.empty': (
        'Aucun dispositif dans la bibliothèque.', 'No device in the library.',
        'Ningún dispositivo en la biblioteca.', 'لا يوجد أي جهاز في المكتبة.',
        'ライブラリに装置はありません。', '库中没有装置。'),
    'pokayoke.library.updated': (
        'Détrompeur modifié.', 'Mistake-proofing device updated.',
        'Dispositivo antierror modificado.', 'تم تعديل جهاز منع الخطأ.',
        'ポカヨケを更新しました。', '防错装置已修改。'),
    'pokayoke.library.error-update': (
        "Le détrompeur n'a pas pu être modifié.", 'The device could not be updated.',
        'No se pudo modificar el dispositivo.', 'تعذّر تعديل الجهاز.',
        '装置を更新できませんでした。', '无法修改该装置。'),
    'pokayoke.library.delete-title': (
        'Retirer ce détrompeur de la bibliothèque ?', 'Remove this device from the library?',
        '¿Retirar este dispositivo de la biblioteca?', 'هل تريد سحب هذا الجهاز من المكتبة؟',
        'この装置をライブラリから削除しますか？', '要从库中移除此装置吗？'),
    'pokayoke.library.delete-message': (
        'Il ne pourra plus être assigné à un projet.', 'It can no longer be assigned to a project.',
        'Ya no podrá asignarse a un proyecto.', 'لن يعود بالإمكان إسناده إلى أي مشروع.',
        '今後プロジェクトに割り当てることはできなくなります。', '此后将无法再分配给项目。'),
    'pokayoke.library.deleted': (
        'Détrompeur retiré de la bibliothèque.', 'Device removed from the library.',
        'Dispositivo retirado de la biblioteca.', 'تم سحب الجهاز من المكتبة.',
        '装置をライブラリから削除しました。', '装置已从库中移除。'),
    'pokayoke.library.error-deployed': (
        "Ce détrompeur est déployé sur un projet : détachez-le d'abord.",
        'This device is deployed on a project: detach it first.',
        'Este dispositivo está desplegado en un proyecto: desvincúlelo primero.',
        'هذا الجهاز منشور على مشروع: افصله أولاً.',
        'この装置はプロジェクトに配備されています。先に取り外してください。',
        '该装置已部署在项目上：请先解除。'),
    'pokayoke.library.error-delete': (
        "Le détrompeur n'a pas pu être retiré.", 'The device could not be removed.',
        'No se pudo retirar el dispositivo.', 'تعذّر سحب الجهاز.',
        '装置を削除できませんでした。', '无法移除该装置。'),
    'pokayoke.edit.title': (
        'Modifier le détrompeur', 'Edit the mistake-proofing device',
        'Modificar el dispositivo antierror', 'تعديل جهاز منع الخطأ',
        'ポカヨケを編集', '修改防错装置'),
    'pokayoke.edit.subtitle': (
        "Le code et l'origine restent ceux de l'inscription.",
        'The code and origin stay those recorded at registration.',
        'El código y el origen siguen siendo los del registro.',
        'يبقى الرمز والمصدر كما سُجّلا عند الإدراج.',
        'コードと出所は登録時のままです。',
        '编号和来源保持登记时的内容。'),
}
