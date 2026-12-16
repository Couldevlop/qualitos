# -*- coding: utf-8 -*-
"""La fin de contrat d'un client, dans la console de l'éditeur (ADR 0163).

Deux temps : l'export complet et signé, puis, au plus tôt trente jours après,
l'effacement certifié. id: (fr, en, es, ar, ja, zh).
"""

TRANSLATIONS = {

    # --- accès depuis la liste des clients ---------------------------------
    'platform.clients.offboarding': (
        'Fin de contrat', 'End of contract', 'Fin de contrato', 'إنهاء العقد', '契約終了', '合同终止'),

    # --- en-tête -----------------------------------------------------------
    'platform.offboarding.title': (
        'Fin de contrat', 'End of contract', 'Fin de contrato', 'إنهاء العقد', '契約終了', '合同终止'),
    'platform.offboarding.subtitle': (
        'Export complet des données du client, puis effacement certifié.',
        "Full export of the client's data, then certified erasure.",
        'Exportación completa de los datos del cliente y, después, borrado certificado.',
        'تصدير كامل لبيانات العميل، ثم محو موثق.',
        '顧客データの完全なエクスポートと、その後の証明付き消去。',
        '完整导出客户数据，然后进行经认证的删除。'),
    'platform.offboarding.back': ('Clients', 'Clients', 'Clientes', 'العملاء', '顧客', '客户'),
    'platform.offboarding.load-failed': (
        "L'état de la fin de contrat n'a pas pu être chargé.",
        'The end-of-contract status could not be loaded.',
        'No se pudo cargar el estado del fin de contrato.',
        'تعذر تحميل حالة إنهاء العقد.',
        '契約終了の状況を読み込めませんでした。',
        '无法加载合同终止状态。'),

    # --- états -------------------------------------------------------------
    'platform.offboarding.status-none': (
        'Aucune fin de contrat engagée', 'No end of contract started', 'Ningún fin de contrato iniciado',
        'لم يبدأ أي إنهاء للعقد', '契約終了は開始されていません', '尚未启动合同终止'),
    'platform.offboarding.status-exporting': (
        'Export en cours', 'Export in progress', 'Exportación en curso', 'التصدير جارٍ',
        'エクスポート中', '正在导出'),
    'platform.offboarding.status-export-failed': (
        'Export échoué', 'Export failed', 'Exportación fallida', 'فشل التصدير',
        'エクスポート失敗', '导出失败'),
    'platform.offboarding.status-export-ready': (
        'Export prêt', 'Export ready', 'Exportación lista', 'التصدير جاهز',
        'エクスポート完了', '导出就绪'),
    'platform.offboarding.status-purging': (
        'Effacement en cours', 'Erasure in progress', 'Borrado en curso', 'المحو جارٍ',
        '消去中', '正在删除'),
    'platform.offboarding.status-purged': (
        'Données effacées', 'Data erased', 'Datos borrados', 'تم محو البيانات',
        'データ消去済み', '数据已删除'),

    # --- étape 1 : export --------------------------------------------------
    'platform.offboarding.export-title': (
        'Exporter et geler', 'Export and freeze', 'Exportar y congelar', 'التصدير والتجميد',
        'エクスポートと凍結', '导出并冻结'),
    'platform.offboarding.export-help': (
        "Une archive ZIP rassemble toutes les données du client : un fichier JSON par table, ses "
        "fichiers déposés, son logo et un manifeste qui donne l'empreinte SHA-256 de chaque fichier, "
        "signé par la plateforme. Elle se lit sans QualitOS. Le client est gelé au lancement : il est "
        "désactivé et ses comptes utilisateurs sont désactivés et déconnectés.",
        "A ZIP archive gathers all of the client's data: one JSON file per table, its uploaded files, "
        "its logo and a manifest giving the SHA-256 fingerprint of each file, signed by the platform. "
        "It can be read without QualitOS. The client is frozen at launch: it is deactivated and its "
        "user accounts are disabled and signed out.",
        "Un archivo ZIP reúne todos los datos del cliente: un archivo JSON por tabla, sus archivos "
        "depositados, su logotipo y un manifiesto con la huella SHA-256 de cada archivo, firmado por "
        "la plataforma. Se puede leer sin QualitOS. El cliente queda congelado al iniciar: se desactiva "
        "y sus cuentas de usuario se desactivan y se cierran sus sesiones.",
        "يجمع أرشيف ZIP كل بيانات العميل: ملف JSON لكل جدول، والملفات المودعة، والشعار، وبيانًا يتضمن "
        "بصمة SHA-256 لكل ملف موقَّعًا من المنصة. يمكن قراءته دون QualitOS. يُجمَّد العميل عند البدء: "
        "يُعطَّل وتُعطَّل حسابات مستخدميه ويُسجَّل خروجها.",
        "ZIP アーカイブに顧客の全データをまとめます。テーブルごとの JSON ファイル、登録済みファイル、ロゴ、"
        "各ファイルの SHA-256 フィンガープリントを記載しプラットフォームが署名したマニフェストです。"
        "QualitOS なしで読めます。開始時に顧客は凍結されます。顧客は無効化され、ユーザーアカウントは"
        "無効化されてログアウトされます。",
        "ZIP 归档汇集客户的全部数据：每张表一个 JSON 文件、其上传的文件、其徽标，以及列出每个文件 "
        "SHA-256 指纹并由平台签名的清单。无需 QualitOS 即可阅读。启动时客户即被冻结：客户被停用，"
        "其用户账户被停用并注销。"),
    'platform.offboarding.export-start': (
        "Lancer l'export", 'Start the export', 'Iniciar la exportación', 'بدء التصدير',
        'エクスポートを開始', '开始导出'),
    'platform.offboarding.export-retry': (
        "Relancer l'export", 'Restart the export', 'Relanzar la exportación', 'إعادة التصدير',
        'エクスポートを再実行', '重新导出'),
    'platform.offboarding.export-failed-reason': (
        "L'export a échoué :", 'The export failed:', 'La exportación falló:', 'فشل التصدير:',
        'エクスポートに失敗しました:', '导出失败：'),
    'platform.offboarding.export-running': (
        "L'archive est en cours de construction. Cette page se met à jour d'elle-même.",
        'The archive is being built. This page updates itself.',
        'El archivo se está generando. Esta página se actualiza sola.',
        'جارٍ إنشاء الأرشيف. تتحدث هذه الصفحة تلقائيًا.',
        'アーカイブを作成中です。このページは自動的に更新されます。',
        '正在生成归档。本页面会自动更新。'),
    'platform.offboarding.export-confirm-title': (
        'Lancer la fin de contrat ?', 'Start the end of contract?', '¿Iniciar el fin de contrato?',
        'بدء إنهاء العقد؟', '契約終了を開始しますか?', '开始合同终止？'),
    'platform.offboarding.export-confirm-message': (
        "Le client est désactivé et tous ses comptes utilisateurs sont désactivés et déconnectés, pour "
        "que ses données ne changent plus pendant l'export. Ses données ne sont pas effacées à cette étape.",
        "The client is deactivated and all its user accounts are disabled and signed out, so that its "
        "data no longer changes during the export. Its data is not erased at this step.",
        "El cliente se desactiva y todas sus cuentas de usuario se desactivan y se cierran sus sesiones, "
        "para que sus datos ya no cambien durante la exportación. Sus datos no se borran en esta etapa.",
        "يُعطَّل العميل وتُعطَّل جميع حسابات مستخدميه ويُسجَّل خروجها، حتى لا تتغير بياناته أثناء "
        "التصدير. لا تُمحى بياناته في هذه المرحلة.",
        "エクスポート中にデータが変わらないよう、顧客は無効化され、すべてのユーザーアカウントが"
        "無効化されてログアウトされます。この段階ではデータは消去されません。",
        "客户将被停用，其所有用户账户将被停用并注销，以确保导出期间数据不再变化。此步骤不会删除其数据。"),
    'platform.offboarding.export-confirm-action': (
        'Geler et exporter', 'Freeze and export', 'Congelar y exportar', 'التجميد والتصدير',
        '凍結してエクスポート', '冻结并导出'),
    'platform.offboarding.export-failed': (
        "L'export n'a pas pu être lancé.", 'The export could not be started.',
        'No se pudo iniciar la exportación.', 'تعذر بدء التصدير.',
        'エクスポートを開始できませんでした。', '无法启动导出。'),
    'platform.offboarding.exported-at': (
        'Export terminé le', 'Export completed on', 'Exportación terminada el', 'اكتمل التصدير في',
        'エクスポート完了日時', '导出完成于'),
    'platform.offboarding.archive-size': ('Taille', 'Size', 'Tamaño', 'الحجم', 'サイズ', '大小'),
    'platform.offboarding.archive-files': ('Fichiers', 'Files', 'Archivos', 'الملفات', 'ファイル数', '文件数'),
    'platform.offboarding.archive-sha': (
        "Empreinte SHA-256 de l'archive", 'SHA-256 fingerprint of the archive',
        'Huella SHA-256 del archivo', 'بصمة SHA-256 للأرشيف',
        'アーカイブの SHA-256 フィンガープリント', '归档的 SHA-256 指纹'),
    'platform.offboarding.manifest-sha': (
        'Empreinte SHA-256 du manifeste signé', 'SHA-256 fingerprint of the signed manifest',
        'Huella SHA-256 del manifiesto firmado', 'بصمة SHA-256 للبيان الموقَّع',
        '署名済みマニフェストの SHA-256 フィンガープリント', '已签名清单的 SHA-256 指纹'),
    'platform.offboarding.download-archive': (
        "Télécharger l'archive", 'Download the archive', 'Descargar el archivo', 'تنزيل الأرشيف',
        'アーカイブをダウンロード', '下载归档'),
    'platform.offboarding.link-failed': (
        "Le lien de téléchargement n'a pas pu être obtenu.", 'The download link could not be obtained.',
        'No se pudo obtener el enlace de descarga.', 'تعذر الحصول على رابط التنزيل.',
        'ダウンロードリンクを取得できませんでした。', '无法获取下载链接。'),
    'platform.offboarding.sync-failed': (
        "Le point d'avancement n'a pas pu être fait. Rechargez la page.",
        'The progress could not be checked. Reload the page.',
        'No se pudo comprobar el avance. Recargue la página.',
        'تعذر التحقق من التقدم. أعد تحميل الصفحة.',
        '進捗を確認できませんでした。ページを再読み込みしてください。',
        '无法检查进度。请重新加载页面。'),

    # --- délai -------------------------------------------------------------
    'platform.offboarding.purge-not-before': (
        'Effacement possible à partir du', 'Erasure possible from', 'Borrado posible a partir del',
        'المحو ممكن ابتداءً من', '消去可能になる日時', '可删除的起始时间'),
    'platform.offboarding.days-left': (
        "Encore {$days} jour(s) avant l'effacement possible.",
        '{$days} day(s) left before erasure is possible.',
        'Faltan {$days} día(s) para que el borrado sea posible.',
        'متبقٍّ {$days} يوم/أيام قبل أن يصبح المحو ممكنًا.',
        '消去可能になるまで残り {$days} 日。',
        '距可删除还剩 {$days} 天。'),
    'platform.offboarding.purge-open': (
        'Le délai de trente jours est écoulé.', 'The thirty-day period has elapsed.',
        'El plazo de treinta días ha transcurrido.', 'انقضت مهلة الثلاثين يومًا.',
        '30 日間の期間が経過しました。', '三十天期限已过。'),

    # --- étape 2 : effacement ----------------------------------------------
    'platform.offboarding.purge-title': ('Effacer', 'Erase', 'Borrar', 'المحو', '消去', '删除'),
    'platform.offboarding.purge-help': (
        "L'effacement est irréversible. Il supprime les données du client dans chaque service, ses "
        "fichiers, ses comptes de connexion, son index de recherche IA et l'archive d'export elle-même. "
        "Il exige votre second facteur d'authentification.",
        "Erasure is irreversible. It deletes the client's data in every service, its files, its sign-in "
        "accounts, its AI search index and the export archive itself. It requires your second "
        "authentication factor.",
        "El borrado es irreversible. Elimina los datos del cliente en cada servicio, sus archivos, sus "
        "cuentas de acceso, su índice de búsqueda IA y el propio archivo de exportación. Requiere su "
        "segundo factor de autenticación.",
        "المحو لا رجعة فيه. يحذف بيانات العميل في كل خدمة، وملفاته، وحسابات الدخول، وفهرس البحث "
        "بالذكاء الاصطناعي، وأرشيف التصدير نفسه. ويتطلب العامل الثاني للمصادقة لديك.",
        "消去は元に戻せません。各サービス内の顧客データ、ファイル、ログインアカウント、AI 検索インデックス、"
        "そしてエクスポートアーカイブ自体を削除します。第二認証要素が必要です。",
        "删除不可撤销。它会删除客户在每个服务中的数据、其文件、登录账户、AI 搜索索引以及导出归档本身。"
        "需要您的第二认证因素。"),
    'platform.offboarding.retype-label': (
        'Retapez le nom exact du client', "Retype the client's exact name",
        'Vuelva a escribir el nombre exacto del cliente', 'أعد كتابة اسم العميل بدقة',
        '顧客の正確な名前を再入力してください', '请重新输入客户的确切名称'),
    'platform.offboarding.purge-start': (
        'Effacer définitivement', 'Erase permanently', 'Borrar definitivamente', 'المحو نهائيًا',
        '完全に消去', '永久删除'),
    'platform.offboarding.purge-resume': (
        "Reprendre l'effacement", 'Resume the erasure', 'Reanudar el borrado', 'استئناف المحو',
        '消去を再開', '继续删除'),
    'platform.offboarding.purge-failed': (
        "L'effacement n'a pas pu être lancé.", 'The erasure could not be started.',
        'No se pudo iniciar el borrado.', 'تعذر بدء المحو.',
        '消去を開始できませんでした。', '无法启动删除。'),
    'platform.offboarding.purge-failed-reason': (
        "Une étape de l'effacement a échoué ; relancez l'effacement pour la reprendre :",
        'An erasure step failed; run the erasure again to resume it:',
        'Un paso del borrado ha fallado; vuelva a lanzar el borrado para reanudarlo:',
        'فشلت خطوة من المحو؛ أعد تشغيل المحو لاستئنافها:',
        '消去の手順が失敗しました。消去を再実行して再開してください:',
        '删除的某一步骤失败；请重新执行删除以继续：'),
    'platform.offboarding.step-up': (
        "Cette action exige votre code à usage unique.", 'This action requires your one-time code.',
        'Esta acción requiere su código de un solo uso.', 'يتطلب هذا الإجراء رمزك لمرة واحدة.',
        'この操作にはワンタイムコードが必要です。', '此操作需要您的一次性验证码。'),
    'platform.offboarding.too-early': (
        "L'effacement n'est permis que trente jours après l'export.",
        'Erasure is only allowed thirty days after the export.',
        'El borrado solo se permite treinta días después de la exportación.',
        'لا يُسمح بالمحو إلا بعد ثلاثين يومًا من التصدير.',
        '消去はエクスポートの 30 日後からのみ可能です。',
        '仅在导出三十天后才允许删除。'),
    'platform.offboarding.name-mismatch': (
        'Le nom saisi ne correspond pas au nom du client.',
        "The name entered does not match the client's name.",
        'El nombre introducido no coincide con el del cliente.',
        'الاسم المُدخل لا يطابق اسم العميل.',
        '入力された名前が顧客名と一致しません。',
        '输入的名称与客户名称不符。'),
    'platform.offboarding.wrong-state': (
        "La fin de contrat n'est pas à une étape qui permet l'effacement.",
        'The end of contract is not at a stage that allows erasure.',
        'El fin de contrato no está en una etapa que permita el borrado.',
        'إنهاء العقد ليس في مرحلة تسمح بالمحو.',
        '契約終了は消去が可能な段階にありません。',
        '合同终止尚未处于允许删除的阶段。'),
    'platform.offboarding.step-quality-engine': (
        'Données qualité, fichiers et index IA', 'Quality data, files and AI index',
        'Datos de calidad, archivos e índice IA', 'بيانات الجودة والملفات وفهرس الذكاء الاصطناعي',
        '品質データ、ファイル、AI インデックス', '质量数据、文件和 AI 索引'),
    'platform.offboarding.step-iot-hub': (
        'Données IoT', 'IoT data', 'Datos IoT', 'بيانات إنترنت الأشياء', 'IoT データ', 'IoT 数据'),
    'platform.offboarding.step-identity': (
        'Comptes de connexion', 'Sign-in accounts', 'Cuentas de acceso', 'حسابات تسجيل الدخول',
        'ログインアカウント', '登录账户'),
    'platform.offboarding.step-core': (
        'Données du socle', 'Core platform data', 'Datos de la base de la plataforma',
        'بيانات المنصة الأساسية', '基盤データ', '平台基础数据'),
    'platform.offboarding.step-pending': (
        'En attente', 'Pending', 'Pendiente', 'قيد الانتظار', '待機中', '等待中'),
    'platform.offboarding.rows': ('lignes', 'rows', 'filas', 'صفوف', '行', '行'),
    'platform.offboarding.items': ('éléments', 'items', 'elementos', 'عناصر', '項目', '项'),

    # --- certificat --------------------------------------------------------
    'platform.offboarding.certificate-title': (
        "Certificat d'effacement", 'Erasure certificate', 'Certificado de borrado', 'شهادة المحو',
        '消去証明書', '删除证书'),
    'platform.offboarding.purged-at': (
        'Effacement terminé le', 'Erasure completed on', 'Borrado terminado el', 'اكتمل المحو في',
        '消去完了日時', '删除完成于'),
    'platform.offboarding.certificate-sha': (
        'Empreinte SHA-256 du certificat', 'SHA-256 fingerprint of the certificate',
        'Huella SHA-256 del certificado', 'بصمة SHA-256 للشهادة',
        '証明書の SHA-256 フィンガープリント', '证书的 SHA-256 指纹'),
    'platform.offboarding.download-certificate': (
        'Télécharger le certificat', 'Download the certificate', 'Descargar el certificado',
        'تنزيل الشهادة', '証明書をダウンロード', '下载证书'),
    'platform.offboarding.certificate-failed': (
        "Le certificat n'a pas pu être téléchargé.", 'The certificate could not be downloaded.',
        'No se pudo descargar el certificado.', 'تعذر تنزيل الشهادة.',
        '証明書をダウンロードできませんでした。', '无法下载证书。'),

    # --- ce qui subsiste ---------------------------------------------------
    'platform.offboarding.survives-title': (
        "Ce qui subsiste après l'effacement", 'What remains after erasure',
        'Lo que subsiste tras el borrado', 'ما يبقى بعد المحو', '消去後に残るもの', '删除后保留的内容'),
    'platform.offboarding.survives-invoices': (
        "Les factures du client et son profil de facturation, conservés dix ans au titre de "
        "l'obligation légale de conservation des pièces comptables.",
        "The client's invoices and billing profile, kept for ten years under the legal obligation to "
        "retain accounting records.",
        'Las facturas del cliente y su perfil de facturación, conservados diez años en virtud de la '
        'obligación legal de conservar los documentos contables.',
        'فواتير العميل وملف الفوترة الخاص به، محفوظة لمدة عشر سنوات بموجب الالتزام القانوني بحفظ '
        'المستندات المحاسبية.',
        '顧客の請求書と請求プロファイルは、会計書類の法定保存義務に基づき 10 年間保存されます。',
        '客户的发票及其计费资料，根据会计凭证的法定保存义务保留十年。'),
    'platform.offboarding.survives-platform-audit': (
        "La piste d'audit de la plateforme, qui consigne l'export et l'effacement.",
        'The platform audit trail, which records the export and the erasure.',
        'La pista de auditoría de la plataforma, que registra la exportación y el borrado.',
        'سجل تدقيق المنصة، الذي يوثق التصدير والمحو.',
        'エクスポートと消去を記録するプラットフォームの監査証跡。',
        '记录导出和删除的平台审计轨迹。'),
    'platform.offboarding.survives-backups': (
        "Les sauvegardes quotidiennes des bases, qui contiennent encore le client jusqu'à seize jours "
        "après l'effacement.",
        'The daily database backups, which still contain the client for up to sixteen days after the erasure.',
        'Las copias de seguridad diarias de las bases, que aún contienen al cliente hasta dieciséis días tras el borrado.',
        'النسخ الاحتياطية اليومية لقواعد البيانات، التي تظل تحتوي على العميل حتى ستة عشر يومًا بعد المحو.',
        'データベースの日次バックアップには、消去後最大 16 日間は顧客のデータが残ります。',
        '数据库每日备份在删除后最多十六天内仍包含该客户。'),
}
