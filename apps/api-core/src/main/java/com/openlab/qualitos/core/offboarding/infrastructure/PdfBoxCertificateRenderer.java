package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Rend le certificat d'effacement en PDF (PDFBox, polices standard, comme les
 * factures). Le texte est entièrement fourni par le service : ce rendu ne
 * décide rien, il met en page.
 */
public class PdfBoxCertificateRenderer implements OffboardingPorts.CertificateRenderer {

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'UTC'").withZone(ZoneOffset.UTC);
    private static final float MARGIN = 50;
    private static final float LEADING = 13;
    private static final int WRAP = 95;
    private static final String CONTINUATION = "    ";

    private static final Map<String, String> STEP_TITLES = Map.of(
            "QUALITY_ENGINE", "Moteur qualite : lignes par table, piste d'audit, fichiers, archives",
            "IOT_HUB", "Hub IoT : lignes par table",
            "IDENTITY", "Fournisseur d'identite (Keycloak) : comptes du client",
            "CORE", "Socle (api-core) : lignes par table");

    @Override
    public byte[] render(OffboardingPorts.CertificateContent c) {
        List<String[]> lines = new ArrayList<>();
        title(lines, "Certificat d'effacement des donnees d'un client");
        text(lines, "Client : " + c.tenantName() + (c.tenantSlug() == null ? "" : " (" + c.tenantSlug() + ")"));
        text(lines, "Identifiant : " + c.tenantId());
        text(lines, "Export remis le : " + DATE.format(c.exportedAt()));
        text(lines, "Empreinte SHA-256 de l'archive : " + c.archiveSha256());
        text(lines, "Empreinte SHA-256 du manifeste signe : " + c.manifestSha256());
        text(lines, "Effacement confirme le : " + DATE.format(c.purgeStartedAt()));
        text(lines, "Effacement termine le : " + DATE.format(c.completedAt()));
        lines.add(new String[] {"", ""});
        title(lines, "Ce qui a ete efface");
        for (Map.Entry<String, Map<String, Long>> step : c.countsByStep().entrySet()) {
            heading(lines, STEP_TITLES.getOrDefault(step.getKey(), step.getKey()));
            long total = 0;
            for (Map.Entry<String, Long> count : step.getValue().entrySet()) {
                if (count.getValue() != 0) {
                    text(lines, "  " + count.getKey() + " : " + count.getValue());
                }
                total += count.getValue();
            }
            text(lines, "  Total : " + total + " (" + step.getValue().size() + " postes examines, ceux a zero omis)");
        }
        heading(lines, "Index vectoriel (ai-service)");
        text(lines, "  Collection supprimee : " + (c.ragCollection() == null ? "-" : c.ragCollection()));
        lines.add(new String[] {"", ""});
        title(lines, "Ce qui subsiste, et pourquoi");
        for (String survivor : c.survivors()) {
            text(lines, "- " + survivor);
        }
        text(lines, "Aucune sauvegarde quotidienne ne contient plus ces donnees apres le : "
                + DATE.format(c.backupsExpireAfter()));
        lines.add(new String[] {"", ""});
        text(lines, "L'empreinte SHA-256 de ce document est signee (Ed25519 + ML-DSA-65) et ancree ; signature et "
                + "reference d'ancrage sont conservees par la plateforme avec ce certificat.");
        return write(lines);
    }

    private static void title(List<String[]> lines, String s) {
        lines.add(new String[] {"T", s});
    }

    private static void heading(List<String[]> lines, String s) {
        lines.add(new String[] {"H", s});
    }

    private static void text(List<String[]> lines, String s) {
        for (String part : wrap(s)) {
            lines.add(new String[] {"", part});
        }
    }

    static List<String> wrap(String s) {
        List<String> out = new ArrayList<>();
        String rest = s;
        while (rest.length() > WRAP) {
            // Pas d'espace utile au-delà du retrait de continuation : coupe franche,
            // sinon le retrait seul serait coupé et la ligne ne raccourcirait jamais.
            int cut = rest.lastIndexOf(' ', WRAP);
            if (cut <= CONTINUATION.length()) {
                cut = WRAP;
            }
            out.add(rest.substring(0, cut));
            rest = CONTINUATION + rest.substring(cut).trim();
        }
        out.add(rest);
        return out;
    }

    private static byte[] write(List<String[]> lines) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDPageContentStream content = null;
            float y = 0;
            for (String[] line : lines) {
                if (content == null || y < MARGIN) {
                    if (content != null) {
                        content.close();
                    }
                    PDPage page = new PDPage(PDRectangle.A4);
                    doc.addPage(page);
                    content = new PDPageContentStream(doc, page);
                    y = page.getMediaBox().getHeight() - MARGIN;
                }
                PDType1Font font = line[0].isEmpty() ? regular : bold;
                float size = "T".equals(line[0]) ? 14 : 10;
                content.beginText();
                content.setFont(font, size);
                content.newLineAtOffset(MARGIN, y);
                content.showText(encodable(font, line[1]));
                content.endText();
                y -= "T".equals(line[0]) ? LEADING * 1.6f : LEADING;
            }
            if (content != null) {
                content.close();
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("rendu du certificat impossible", e);
        }
    }

    /** Remplace ce que la police standard ne sait pas encoder, plutôt que d'échouer. */
    static String encodable(PDType1Font font, String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            try {
                font.encode(ch);
                out.append(ch);
            } catch (IOException | IllegalArgumentException e) {
                out.append('?');
            }
            i += Character.charCount(cp);
        }
        return out.toString();
    }
}
