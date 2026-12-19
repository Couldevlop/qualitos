# -*- coding: utf-8 -*-
"""Table i18n — clés des fournisseurs d'IA saisies en console (ADR 0169).

id: (fr, en, es, ar, ja, zh).

Une clé enregistrée ne se réaffiche jamais : les libellés ne promettent que ses
quatre derniers caractères, la date et l'auteur.
"""

TRANSLATIONS = {
    'ai-keys.title': ('Clés des fournisseurs externes', 'External provider keys', 'Claves de los proveedores externos', 'مفاتيح المزوّدين الخارجيين', '外部プロバイダーのキー', '外部提供商密钥'),
    'ai-keys.help.platform': (
        "La clé de la plateforme sert tous les clients qui n'ont pas saisi la leur. Sans clé ici, c'est celle de l'environnement du service d'IA qui s'applique.",
        "The platform key serves every client that has not entered its own. Without a key here, the AI service's environment key applies.",
        'La clave de la plataforma sirve a todos los clientes que no han introducido la suya. Sin clave aquí, se aplica la del entorno del servicio de IA.',
        'يخدم مفتاح المنصة جميع العملاء الذين لم يُدخلوا مفتاحهم. وبدون مفتاح هنا، يُطبَّق مفتاح بيئة خدمة الذكاء الاصطناعي.',
        'プラットフォームのキーは、独自のキーを入力していないすべての顧客に使われます。ここにキーがない場合は、AI サービスの環境のキーが適用されます。',
        '平台密钥用于所有未输入自有密钥的客户。此处没有密钥时，适用 AI 服务环境中的密钥。'),
    'ai-keys.help.tenant': (
        "Votre clé remplace celle de la plateforme pour votre organisation : les demandes partent alors sous votre compte chez le fournisseur. Sans clé propre, celle de la plateforme s'applique.",
        "Your key replaces the platform key for your organisation: requests are then sent under your own account with the provider. Without your own key, the platform key applies.",
        'Su clave sustituye a la de la plataforma para su organización: las solicitudes se envían entonces con su propia cuenta en el proveedor. Sin clave propia, se aplica la de la plataforma.',
        'يحلّ مفتاحك محلّ مفتاح المنصة لمؤسستك: تُرسَل الطلبات عندئذٍ باسم حسابك لدى المزوّد. وبدون مفتاح خاص، يُطبَّق مفتاح المنصة.',
        'お客様のキーは、組織に対してプラットフォームのキーに代わって使われます。リクエストはプロバイダーにおけるお客様のアカウントで送信されます。独自のキーがない場合は、プラットフォームのキーが適用されます。',
        '您的密钥将替代平台密钥用于您的组织：请求将以您在提供商处的账户发送。没有自有密钥时，适用平台密钥。'),
    'ai-keys.help.never-shown': (
        "Une clé enregistrée est chiffrée et ne vous sera jamais réaffichée : seuls ses quatre derniers caractères permettent de la reconnaître. Le modèle local n'a pas de clé.",
        'A saved key is encrypted and will never be shown again: only its last four characters let you recognise it. The local model has no key.',
        'Una clave guardada se cifra y nunca se le volverá a mostrar: solo sus cuatro últimos caracteres permiten reconocerla. El modelo local no tiene clave.',
        'يُشفَّر المفتاح المحفوظ ولن يُعرض عليك مجددًا أبدًا: لا يتيح التعرّف عليه سوى أحرفه الأربعة الأخيرة. النموذج المحلي ليس له مفتاح.',
        '保存されたキーは暗号化され、二度と表示されません。識別できるのは末尾の 4 文字だけです。ローカルモデルにはキーがありません。',
        '已保存的密钥经过加密，永远不会再次显示：只能通过最后四个字符识别。本地模型没有密钥。'),
    'ai-keys.load-failed': ("Les clés des fournisseurs n'ont pas pu être chargées.", 'The provider keys could not be loaded.', 'No se han podido cargar las claves de los proveedores.', 'تعذّر تحميل مفاتيح المزوّدين.', 'プロバイダーのキーを読み込めませんでした。', '无法加载提供商密钥。'),
    'ai-keys.vault-unavailable': (
        "Le chiffrement des clés n'est pas en service sur cette installation (clé maître absente) : aucune clé ne peut être enregistrée.",
        'Key encryption is not in service on this installation (master key missing): no key can be saved.',
        'El cifrado de las claves no está en servicio en esta instalación (falta la clave maestra): no se puede guardar ninguna clave.',
        'تشفير المفاتيح غير مُفعَّل في هذا التثبيت (المفتاح الرئيسي مفقود): لا يمكن حفظ أي مفتاح.',
        'このインストールではキーの暗号化が稼働していません（マスターキーがありません）。キーは保存できません。',
        '此安装未启用密钥加密（缺少主密钥）：无法保存任何密钥。'),
    'ai-keys.configured': ('Configurée, se termine par {$INTERPOLATION}', 'Configured, ends with {$INTERPOLATION}', 'Configurada, termina en {$INTERPOLATION}', 'مُهيّأ، ينتهي بـ {$INTERPOLATION}', '設定済み、末尾 {$INTERPOLATION}', '已配置，结尾为 {$INTERPOLATION}'),
    'ai-keys.none.platform': ("Aucune clé : celle de l'environnement s'applique", 'No key: the environment key applies', 'Sin clave: se aplica la del entorno', 'لا مفتاح: يُطبَّق مفتاح البيئة', 'キーなし：環境のキーが適用されます', '无密钥：适用环境密钥'),
    'ai-keys.none.tenant': ("Aucune clé propre : celle de la plateforme s'applique", 'No own key: the platform key applies', 'Sin clave propia: se aplica la de la plataforma', 'لا مفتاح خاص: يُطبَّق مفتاح المنصة', '独自のキーなし：プラットフォームのキーが適用されます', '无自有密钥：适用平台密钥'),
    'ai-keys.updated': ('Saisie le {$INTERPOLATION} par', 'Entered on {$INTERPOLATION} by', 'Introducida el {$INTERPOLATION} por', 'أُدخل في {$INTERPOLATION} بواسطة', '{$INTERPOLATION} に入力、入力者', '于 {$INTERPOLATION} 由'),
    'ai-keys.field': ("Clé d'API", 'API key', 'Clave de API', 'مفتاح API', 'API キー', 'API 密钥'),
    'ai-keys.field-replace': ("Nouvelle clé d'API", 'New API key', 'Nueva clave de API', 'مفتاح API جديد', '新しい API キー', '新的 API 密钥'),
    'ai-keys.field-invalid': ('Une clé compte au moins 16 caractères, sans espace.', 'A key has at least 16 characters, with no spaces.', 'Una clave tiene al menos 16 caracteres, sin espacios.', 'يتكوّن المفتاح من 16 حرفًا على الأقل، دون مسافات.', 'キーは空白なしで 16 文字以上です。', '密钥至少 16 个字符，不含空格。'),
    'ai-keys.remove': ('Retirer la clé', 'Remove the key', 'Retirar la clave', 'إزالة المفتاح', 'キーを削除', '移除密钥'),
    'ai-keys.saved': ('Clé enregistrée.', 'Key saved.', 'Clave guardada.', 'تم حفظ المفتاح.', 'キーを保存しました。', '密钥已保存。'),
    'ai-keys.save-failed': ("La clé n'a pas pu être enregistrée.", 'The key could not be saved.', 'No se ha podido guardar la clave.', 'تعذّر حفظ المفتاح.', 'キーを保存できませんでした。', '无法保存密钥。'),
    'ai-keys.removed': ('Clé retirée.', 'Key removed.', 'Clave retirada.', 'تمت إزالة المفتاح.', 'キーを削除しました。', '密钥已移除。'),
    'ai-keys.remove-failed': ("La clé n'a pas pu être retirée.", 'The key could not be removed.', 'No se ha podido retirar la clave.', 'تعذّرت إزالة المفتاح.', 'キーを削除できませんでした。', '无法移除密钥。'),
    'ai-keys.step-up': ('Changer une clé exige votre code à usage unique.', 'Changing a key requires your one-time code.', 'Cambiar una clave exige su código de un solo uso.', 'يتطلّب تغيير المفتاح رمزك لمرة واحدة.', 'キーの変更にはワンタイムコードが必要です。', '更改密钥需要您的一次性验证码。'),

    'platform.nav.ai-keys': ('Clés d’IA', 'AI keys', 'Claves de IA', 'مفاتيح الذكاء الاصطناعي', 'AI キー', 'AI 密钥'),
    'platform.nav.ai-keys.hint': ('Les clés des fournisseurs d’IA externes', 'Keys of the external AI providers', 'Las claves de los proveedores de IA externos', 'مفاتيح مزوّدي الذكاء الاصطناعي الخارجيين', '外部 AI プロバイダーのキー', '外部 AI 提供商的密钥'),
    'platform.ai-keys.title': ("Clés d'IA", 'AI keys', 'Claves de IA', 'مفاتيح الذكاء الاصطناعي', 'AI キー', 'AI 密钥'),
    'platform.ai-keys.subtitle': (
        "Le compte sous lequel partent les demandes des clients qui n'ont pas saisi leur clé.",
        'The account under which requests are sent for clients that have not entered their own key.',
        'La cuenta con la que se envían las solicitudes de los clientes que no han introducido su clave.',
        'الحساب الذي تُرسَل باسمه طلبات العملاء الذين لم يُدخلوا مفتاحهم.',
        '独自のキーを入力していない顧客のリクエストが送信されるアカウントです。',
        '未输入自有密钥的客户的请求将以此账户发送。'),
}
