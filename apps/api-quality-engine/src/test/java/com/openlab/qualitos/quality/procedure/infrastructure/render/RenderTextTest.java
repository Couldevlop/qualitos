package com.openlab.qualitos.quality.procedure.infrastructure.render;

import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RenderTextTest {

    @Test
    void wrap_cuts_like_the_mockup_and_ellipsises_the_last_kept_line() {
        assertThat(RenderText.wrap("R\u00e9ception d\u2019une demande", 20, 2))
                .containsExactly("R\u00e9ception d\u2019une", "demande");
        assertThat(RenderText.wrap("alpha beta gamma", 5, 2)).containsExactly("alpha", "be\u2026");
        assertThat(RenderText.wrap("a b c", 1, 2)).containsExactly("a", "\u2026");
        assertThat(RenderText.wrap("  ", 5, 2)).containsExactly("");
        assertThat(RenderText.wrap(null, 5, 2)).containsExactly("");
        assertThat(RenderText.wrap("motimmensementlong", 4, 3)).containsExactly("motimmensementlong");
    }

    @Test
    void pdf_text_keeps_french_and_replaces_what_the_fonts_cannot_write() {
        assertThat(RenderText.forPdf("\u00ab \u00e9t\u00e9 \u00bb \u2014 \u2026 \u2022 \u2019"))
                .isEqualTo("\u00ab \u00e9t\u00e9 \u00bb \u2014 \u2026 \u2022 \u2019");
        assertThat(RenderText.forPdf("a\u2192b\n\u2713\t\u007f")).isEqualTo("a->b ? ?");
        assertThat(RenderText.forPdf(null)).isEmpty();
    }

    @Test
    void xml_text_drops_control_characters_but_keeps_emoji_pairs() {
        assertThat(RenderText.forXml("a\u0001b\tc\uD83D\uDE00\uD800")).isEqualTo("a b\tc\uD83D\uDE00 ");
        assertThat(RenderText.forXml(null)).isEmpty();
    }

    @Test
    void width_wrapping_breaks_words_and_overlong_tokens() throws Exception {
        PDType1Font f = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        List<String> lines = RenderText.wrapWidth("un deux trois quatre cinq", f, 10, 60);
        assertThat(lines.size()).isGreaterThan(1);
        assertThat(String.join(" ", lines)).isEqualTo("un deux trois quatre cinq");
        List<String> cut = RenderText.wrapWidth("x".repeat(80), f, 10, 50);
        assertThat(cut.size()).isGreaterThan(1);
        assertThat(String.join("", cut)).isEqualTo("x".repeat(80));
        assertThat(RenderText.wrapWidth("", f, 10, 50)).containsExactly("");
        assertThat(RenderText.list(null)).isEmpty();
        assertThat(RenderText.nz(null)).isEmpty();
    }
}
