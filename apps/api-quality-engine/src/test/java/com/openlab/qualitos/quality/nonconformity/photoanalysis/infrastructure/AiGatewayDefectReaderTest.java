package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.aigateway.AiCompletionResult;
import com.openlab.qualitos.quality.aigateway.AiExternalImageException;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.aigateway.AiImageUnsupportedException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.ExternalProviderException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.ModelWithoutImagesException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.UnusableAnswerException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoDefect;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoReading;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Le modèle local ne reçoit que la photo ; une réponse hors format n'est jamais rafistolée. */
class AiGatewayDefectReaderTest {

    static final byte[] PHOTO = {1, 2};
    final AiGatewayClient ai = mock(AiGatewayClient.class);
    final AiGatewayDefectReader reader = new AiGatewayDefectReader(ai, new ObjectMapper());

    @Test
    void la_reponse_du_modele_devient_une_lecture() {
        AiCompletionResult answer = new AiCompletionResult("""
                {"objet":" Une bielle ","defauts":[{"defaut":"Fissure","localisation":"bord gauche",
                 "description":"Ligne sombre","confiance":70}]}""", "ollama", 40, 60000);
        when(ai.describeImage(AiGatewayDefectReader.SYSTEM_PROMPT, AiGatewayDefectReader.USER_PROMPT,
                AiGatewayDefectReader.MAX_TOKENS, AiGatewayDefectReader.FORMAT, PHOTO)).thenReturn(answer);

        PhotoReading reading = reader.read(PHOTO);

        assertThat(reading.subject()).isEqualTo("Une bielle");
        assertThat(reading.defects())
                .containsExactly(new PhotoDefect("Fissure", "bord gauche", "Ligne sombre", 70));
    }

    @Test
    void aucun_defaut_visible_est_une_reponse() {
        assertThat(reader.parse("{\"objet\":\"Une pièce\",\"defauts\":[]}").defects()).isEmpty();
    }

    @Test
    void un_refus_de_la_passerelle_se_dit_dans_les_mots_du_module() {
        when(ai.describeImage(anyString(), anyString(), anyInt(), any(), eq(PHOTO)))
                .thenThrow(new AiExternalImageException("mistral"))
                .thenThrow(new AiImageUnsupportedException(null));
        assertThatThrownBy(() -> reader.read(PHOTO)).isInstanceOf(ExternalProviderException.class);
        assertThatThrownBy(() -> reader.read(PHOTO)).isInstanceOf(ModelWithoutImagesException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "pas du json", "{\"objet\":\"x\",\"defauts\":[", "{\"objet\":\"x\"}", "{\"defauts\":[]}",
            "{\"objet\":\"x\",\"defauts\":[{\"defaut\":\"a\",\"description\":\"b\"}]}",
            "{\"objet\":\"x\",\"defauts\":[{\"defaut\":\"a\",\"description\":\"b\",\"confiance\":140}]}",
            "{\"objet\":\"x\",\"defauts\":[{\"defaut\":\"\",\"description\":\"b\",\"confiance\":40}]}"})
    void une_reponse_hors_format_est_inexploitable(String answer) {
        assertThatThrownBy(() -> reader.parse(answer)).isInstanceOf(UnusableAnswerException.class);
    }
}
