package com.openlab.qualitos.quality.storyboard.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.storyboard.application.StoryboardPrefillService;
import com.openlab.qualitos.quality.storyboard.domain.IndicatorDraft;
import com.openlab.qualitos.quality.storyboard.domain.InvalidKpiSelectionException;
import com.openlab.qualitos.quality.storyboard.domain.InvalidStoryboardMonthException;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardKpiInactiveException;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardKpiNotFoundException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("web")
@WebMvcTest(controllers = StoryboardPrefillController.class)
@Import(MethodSecurityTestConfig.class)
class StoryboardPrefillControllerTest {

    static final String URL = "/api/v1/ai/storyboard/prefill";
    static final UUID FPY = UUID.randomUUID();
    static final UUID CAPA = UUID.randomUUID();

    @Autowired MockMvc mockMvc;
    @MockitoBean StoryboardPrefillService service;
    private final ObjectMapper om = new ObjectMapper();

    private String body(String period, List<?> ids) throws Exception {
        return om.writeValueAsString(Map.of("period", period, "kpiIds", ids));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void prefill_returnsOneLinePerKpi_withTheMonthAndTheMissingReadingSaid() throws Exception {
        when(service.prefill(eq("05/2026"), eq(List.of(FPY, CAPA)))).thenReturn(new StoryboardPrefillService.Prefill(
                "05/2026", List.of(
                        new IndicatorDraft(FPY, "First Pass Yield", "%", "≥ 98", "97,4", "+1,2 pt",
                                IndicatorDraft.Availability.MEASURED, 1, "MONTHLY"),
                        new IndicatorDraft(CAPA, "Délai CAPA", "j", "≤ 30", null, null,
                                IndicatorDraft.Availability.NO_MEASUREMENT, 0, "QUARTERLY"))));

        mockMvc.perform(post(URL).with(csrf()).contentType("application/json")
                        .content(body("05/2026", List.of(FPY, CAPA))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("05/2026"))
                .andExpect(jsonPath("$.points[0].kpiId").value(FPY.toString()))
                .andExpect(jsonPath("$.points[0].label").value("First Pass Yield"))
                .andExpect(jsonPath("$.points[0].target").value("≥ 98"))
                .andExpect(jsonPath("$.points[0].value").value("97,4"))
                .andExpect(jsonPath("$.points[0].trend").value("+1,2 pt"))
                .andExpect(jsonPath("$.points[0].availability").value("MEASURED"))
                .andExpect(jsonPath("$.points[0].readings").value(1))
                .andExpect(jsonPath("$.points[1].availability").value("NO_MEASUREMENT"))
                .andExpect(jsonPath("$.points[1].value").doesNotExist())
                .andExpect(jsonPath("$.points[1].frequency").value("QUARTERLY"));
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void prefill_refusesAPeriodThatIsNotMonthYear_orAnEmptyOrOversizedSelection() throws Exception {
        List<UUID> tooMany = IntStream.range(0, StoryboardPrefillService.MAX_KPIS + 1)
                .mapToObj(i -> UUID.randomUUID()).toList();
        mockMvc.perform(post(URL).with(csrf()).contentType("application/json").content(body("Mai 2026", List.of(FPY))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(URL).with(csrf()).contentType("application/json").content(body("05/2026", List.of())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(URL).with(csrf()).contentType("application/json").content(body("05/2026", tooMany)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void prefill_mapsTheModuleRefusals() throws Exception {
        when(service.prefill(any(), eq(List.of(FPY)))).thenThrow(new StoryboardKpiNotFoundException(FPY));
        when(service.prefill(any(), eq(List.of(CAPA)))).thenThrow(new StoryboardKpiInactiveException(CAPA));
        UUID third = UUID.randomUUID();
        UUID fourth = UUID.randomUUID();
        when(service.prefill(any(), eq(List.of(third)))).thenThrow(new InvalidStoryboardMonthException("x"));
        when(service.prefill(any(), eq(List.of(fourth)))).thenThrow(new InvalidKpiSelectionException(50));

        mockMvc.perform(post(URL).with(csrf()).contentType("application/json").content(body("05/2026", List.of(FPY))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(URL).with(csrf()).contentType("application/json").content(body("05/2026", List.of(CAPA))))
                .andExpect(status().isConflict());
        mockMvc.perform(post(URL).with(csrf()).contentType("application/json").content(body("05/2026", List.of(third))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(URL).with(csrf()).contentType("application/json").content(body("05/2026", List.of(fourth))))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "USER")
    void prefill_insufficientRole_returns403() throws Exception {
        mockMvc.perform(post(URL).with(csrf()).contentType("application/json").content(body("05/2026", List.of(FPY))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test @WithAnonymousUser
    void prefill_anonymous_isRefused() throws Exception {
        mockMvc.perform(post(URL).with(csrf()).contentType("application/json").content(body("05/2026", List.of(FPY))))
                .andExpect(status().is4xxClientError());
        verifyNoInteractions(service);
    }
}
