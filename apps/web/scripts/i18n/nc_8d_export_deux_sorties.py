# -*- coding: utf-8 -*-
"""Table i18n - deux sorties pour le rapport 8D, un seul bouton.

La barre portait trois gestes voisins -- « Emettre », « Enregistrer en PDF »,
« Exporter » -- dont deux produisaient un document et un le figeait. Il fallait
connaitre le modele pour savoir lequel prendre, et le plus engageant des trois,
celui qui signe et ancre, etait offert au meme rang que les autres.

« Exporter » pose desormais la question que l'utilisateur se pose vraiment : ce
document, c'est pour relire ou pour opposer ? L'emission n'a pas disparu, elle
est devenue la VERSION FINALE -- et ne s'atteint plus qu'en sachant ce qu'elle
engage.

id: (fr, en, es, ar, ja, zh)
"""

TRANSLATIONS = {
    'nc.8d.export-dialog-title': (
        'Exporter le rapport 8D',
        'Export the 8D report',
        'Exportar el informe 8D',
        'تصدير تقرير 8D',
        '8Dレポートを書き出す',
        '导出 8D 报告'),
    'nc.8d.export-dialog-intro': (
        "Le rapport de l'écart <strong>{$NCREF}</strong> peut sortir de deux "
        "façons. Le choix n'est pas qu'une question de fichier : l'un se "
        "refait, l'autre engage.",
        'The report for non-conformity <strong>{$NCREF}</strong> can come out '
        'in two ways. The choice is not just about a file: one can be redone, '
        'the other commits you.',
        'El informe de la no conformidad <strong>{$NCREF}</strong> puede '
        'salir de dos formas. La elección no es solo cuestión de archivo: uno '
        'se rehace, el otro compromete.',
        'يمكن إخراج تقرير حالة عدم المطابقة <strong>{$NCREF}</strong> بطريقتين. '
        'الاختيار ليس مسألة ملف فحسب: أحدهما يمكن إعادته، والآخر يُلزم.',
        '不適合 <strong>{$NCREF}</strong> のレポートは2通りの形で出力できます。'
        '単なるファイルの違いではありません。一方はやり直せ、他方は確定します。',
        '不合格项 <strong>{$NCREF}</strong> 的报告有两种输出方式。这不只是文件格式的'
        '问题：一种可以重做，另一种具有约束力。'),

    'nc.8d.export-draft': (
        'Brouillon', 'Draft', 'Borrador', 'مسودة', '下書き', '草稿'),
    'nc.8d.export-draft-help': (
        "Le rapport en l'état, marqué brouillon : ni signé, ni ancré. Pour "
        "relire, ou faire relire. Il peut encore changer.",
        'The report as it stands, marked draft: neither signed nor anchored. '
        'To read over, or have others read. It can still change.',
        'El informe tal cual, marcado como borrador: ni firmado ni anclado. '
        'Para releer o hacer releer. Todavía puede cambiar.',
        'التقرير كما هو، موسوم كمسودة: غير موقّع وغير مُثبّت. للمراجعة أو '
        'لعرضه على غيرك. ولا يزال قابلاً للتغيير.',
        '現状のレポート。下書きと明記され、署名も記録もされません。自分で読み返す、'
        'あるいは他者に読んでもらうためのもので、まだ変更できます。',
        '当前状态的报告，标注为草稿：未签名、未存证。供自己复核或交他人复核，仍可修改。'),

    'nc.8d.export-final': (
        'Version finale', 'Final version', 'Versión final',
        'النسخة النهائية', '最終版', '最终版'),
    'nc.8d.export-final-help': (
        "Le contenu est figé, son empreinte signée et ancrée. Le document "
        "devient opposable et ne pourra plus être modifié.",
        'The content is frozen, its fingerprint signed and anchored. The '
        'document becomes binding and can no longer be modified.',
        'El contenido queda congelado, su huella firmada y anclada. El '
        'documento pasa a ser oponible y ya no podrá modificarse.',
        'يُجمَّد المحتوى، وتُوقَّع بصمته وتُثبَّت. تصبح الوثيقة ملزمة ولا يمكن '
        'تعديلها بعد ذلك.',
        '内容は確定し、そのハッシュが署名・記録されます。文書は対抗力を持ち、'
        ' 以後は変更できません。',
        '内容将被冻结，其指纹经签名并存证。该文件具备对外效力，之后不可再修改。'),
    'nc.8d.export-final-partial': (
        "Des disciplines n'ont aucun contenu : le document portera la mention "
        "« partiel ». Son contenu sera figé, signé et ancré, et ne pourra plus "
        "être modifié.",
        'Some disciplines have no content: the document will be marked '
        '"partial". Its content will be frozen, signed and anchored, and can '
        'no longer be modified.',
        'Algunas disciplinas no tienen contenido: el documento llevará la '
        'mención «parcial». Su contenido quedará congelado, firmado y '
        'anclado, y ya no podrá modificarse.',
        'بعض المراحل بلا محتوى: ستحمل الوثيقة إشارة «جزئي». وسيُجمَّد محتواها '
        'ويُوقَّع ويُثبَّت، ولن يمكن تعديله بعد ذلك.',
        '内容のない工程があります。文書には「部分的」と表示されます。内容は確定し、'
        '署名・記録され、以後は変更できません。',
        '部分环节没有内容：文件将标注“不完整”。其内容将被冻结、签名并存证，之后不可再修改。'),
    'nc.8d.export-final-blocked': (
        "Impossible tant que l'écart n'est pas clos : c'est la clôture qui "
        "arrête le contenu. Clôturez l'écart sur sa fiche, puis revenez ici.",
        'Not possible until the non-conformity is closed: it is the closure '
        'that settles the content. Close it on its own page, then come back.',
        'Imposible mientras la no conformidad no esté cerrada: es el cierre '
        'el que fija el contenido. Ciérrela en su ficha y vuelva aquí.',
        'غير ممكن ما دامت حالة عدم المطابقة غير مغلقة: فالإغلاق هو ما يثبّت '
        'المحتوى. أغلقها من بطاقتها ثم عُد إلى هنا.',
        '不適合が閉じられるまでは実行できません。内容を確定させるのは終結です。'
        '不適合のページで終結させてから、ここに戻ってください。',
        '在不合格项关闭前无法执行：内容由关闭环节定稿。请先在其页面关闭该不合格项，再回到此处。'),

    'nc.8d.export-tooltip-choice': (
        "Le rapport en brouillon, ou sa version finale signée et ancrée",
        'The report as a draft, or its final signed and anchored version',
        'El informe en borrador, o su versión final firmada y anclada',
        'التقرير كمسودة، أو نسخته النهائية الموقّعة والمثبّتة',
        'レポートの下書き、または署名・記録された最終版',
        '报告的草稿，或经签名存证的最终版'),
}
