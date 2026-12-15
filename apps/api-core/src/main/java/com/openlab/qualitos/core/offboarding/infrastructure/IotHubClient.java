package com.openlab.qualitos.core.offboarding.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;
import com.openlab.qualitos.core.offboarding.application.RemoteServiceException;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Le hub IoT ({@code /api/v1/platform/offboarding/{tenantId}}), appelé avec le
 * jeton de l'éditeur. Sans URL configurée, l'appel échoue : la fin de contrat
 * ne prétend pas avoir exporté ni effacé ce qu'elle n'a pas atteint.
 */
public class IotHubClient implements OffboardingPorts.IotHub {

    static final String PROPERTY = "qualitos.iot-hub.base-url";

    /** Reçoit le flux ZIP de la part IoT. */
    @FunctionalInterface
    public interface PartReader {
        void read(InputStream zip) throws IOException;
    }

    private final String baseUrl;
    private final RestClient client;

    public IotHubClient(String baseUrl, RestClient client) {
        this.baseUrl = baseUrl;
        this.client = client;
    }

    private String uri(UUID tenantId, String path) {
        return BearerToken.requireBaseUrl(baseUrl, PROPERTY) + "/api/v1/platform/offboarding/" + tenantId + path;
    }

    public void export(UUID tenantId, PartReader reader) throws IOException {
        String bearer = BearerToken.current();
        String target = uri(tenantId, "/export");
        try {
            client.get().uri(target).header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                    .exchange((request, response) -> {
                        if (!response.getStatusCode().is2xxSuccessful()) {
                            throw new RemoteServiceException("le hub IoT a refusé l'export : "
                                    + response.getStatusCode());
                        }
                        reader.read(response.getBody());
                        return null;
                    });
        } catch (RestClientException e) {
            throw new IOException("le hub IoT n'a pas rendu sa part d'export : " + e.getMessage(), e);
        }
    }

    @Override
    public Map<String, Long> purge(UUID tenantId) {
        String bearer = BearerToken.current();
        JsonNode body;
        try {
            String raw = client.post().uri(uri(tenantId, "/purge"))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer)
                    .retrieve().body(String.class);
            body = raw == null || raw.isBlank() ? null : QualityEngineOffboardingAdapter.parse(raw);
        } catch (RestClientException e) {
            throw new RemoteServiceException("le hub IoT a refusé l'effacement : " + e.getMessage(), e);
        }
        if (body == null || !body.path("deletedRows").isObject()) {
            throw new RemoteServiceException("le hub IoT n'a pas rendu le compte de son effacement");
        }
        Map<String, Long> rows = new LinkedHashMap<>();
        body.path("deletedRows").fields().forEachRemaining(f -> rows.put(f.getKey(), f.getValue().asLong()));
        return rows;
    }
}
