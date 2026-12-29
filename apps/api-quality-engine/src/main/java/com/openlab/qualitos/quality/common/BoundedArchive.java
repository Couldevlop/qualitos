package com.openlab.qualitos.quality.common;

import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Refuse une archive bureautique (.docx, .xlsx) qui grossirait au-delà des bornes, avant
 * que POI ne la charge.
 *
 * <p>Elle est décompressée une première fois sans rien garder. Le lecteur est celui de
 * POI : un autre pourrait ne pas voir les mêmes entrées.
 */
public final class BoundedArchive {

    /** Nombre d'entrées au-delà duquel une archive n'est pas lue. */
    public static final int MAX_ENTRIES = 10_000;
    /**
     * Balises et attributs au-delà desquels une archive n'est pas lue : POI bâtit un objet
     * pour chacun, si bien que leur nombre, plus que le volume, décide de la mémoire occupée.
     */
    public static final int MAX_MARKUP = 2_000_000;
    /** La déclaration XML se referme bien avant ; au-delà, l'entrée échappe au contrôle. */
    private static final int HEAD = 1024;
    /** Les encodages où « < » et « = » s'écrivent avec les octets que l'on compte. */
    private static final Set<String> COUNTED_ENCODINGS = Set.of(
            "utf-8", "utf8", "utf-16", "utf-16le", "utf-16be", "us-ascii", "iso-8859-1", "windows-1252");
    private static final Pattern ENCODING = Pattern.compile("encoding\\s*=\\s*[\"']([^\"']*)[\"']");

    private BoundedArchive() {
    }

    public static void require(byte[] bytes, long maxDecodedBytes) throws IOException {
        byte[] buffer = new byte[8192];
        long inflated = 0;
        int entries = 0;
        int markup = 0;
        try (ZipArchiveInputStream zip = new ZipArchiveInputStream(new ByteArrayInputStream(bytes))) {
            while (zip.getNextEntry() != null) {
                if (++entries > MAX_ENTRIES) {
                    throw new IOException("Archive aux entrées trop nombreuses");
                }
                byte[] head = new byte[HEAD];
                int headLength = 0;
                for (int read = zip.read(buffer); read >= 0; read = zip.read(buffer)) {
                    inflated += read;
                    if (inflated > maxDecodedBytes) {
                        throw new IOException("Archive trop volumineuse une fois décompressée");
                    }
                    int kept = Math.min(read, HEAD - headLength);
                    System.arraycopy(buffer, 0, head, headLength, kept);
                    headLength += kept;
                    for (int i = 0; i < read; i++) {
                        if ((buffer[i] == '<' || buffer[i] == '=') && ++markup > MAX_MARKUP) {
                            throw new IOException("Document aux balises trop nombreuses");
                        }
                    }
                }
                requireCountedEncoding(head, headLength);
            }
        }
        if (entries == 0) {
            throw new IOException("Archive sans entrée lisible");
        }
    }

    /**
     * Compter les balises suppose de savoir comment elles s'écrivent : en EBCDIC, « < » est
     * un autre octet, et le compte resterait à zéro. Une entrée XML d'un tel encodage,
     * reconnue à sa signature ou à sa déclaration, est refusée.
     */
    private static void requireCountedEncoding(byte[] head, int length) throws IOException {
        if (length >= 4 && (head[0] & 0xFF) == 0x4C && (head[1] & 0xFF) == 0x6F
                && (head[2] & 0xFF) == 0xA7 && (head[3] & 0xFF) == 0x94) {
            throw new IOException("Encodage XML non pris en charge");
        }
        // Les octets nuls sont ceux de l'UTF-16 : retirés, la déclaration se lit pareil.
        String text = new String(head, 0, length, StandardCharsets.ISO_8859_1).replace("\0", "");
        int start = text.indexOf("<?xml");
        if (start < 0 || start > 3) {
            return;
        }
        int end = text.indexOf("?>", start);
        if (end < 0) {
            throw new IOException("Déclaration XML illisible");
        }
        Matcher encoding = ENCODING.matcher(text.substring(start, end));
        if (encoding.find() && !COUNTED_ENCODINGS.contains(encoding.group(1).toLowerCase(Locale.ROOT))) {
            throw new IOException("Encodage XML non pris en charge");
        }
    }
}
