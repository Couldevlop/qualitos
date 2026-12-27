package com.openlab.qualitos.quality.pdca.web;

import com.openlab.qualitos.quality.pdca.application.PdcaDto;
import com.openlab.qualitos.quality.pdca.application.PdcaService;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository.CycleQuery;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository.CycleSort;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/pdca")
public class PdcaController {

    private final PdcaService pdcaService;

    public PdcaController(PdcaService pdcaService) {
        this.pdcaService = pdcaService;
    }

    @GetMapping("/cycles")
    @Transactional(readOnly = true)
    public Page<PdcaDto.CycleResponse> listCycles(
            @RequestParam(required = false) PdcaStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        PdcaDto.CyclePage page = pdcaService.findAll(status, toQuery(pageable));
        return new PageImpl<>(page.content(), pageable, page.totalElements());
    }

    @PostMapping("/cycles")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public PdcaDto.CycleResponse createCycle(@Valid @RequestBody PdcaWebDto.CreateCycleRequest request) {
        return pdcaService.createCycle(request.toCommand());
    }

    @GetMapping("/cycles/{id}")
    @Transactional(readOnly = true)
    public PdcaDto.CycleResponse getCycle(@PathVariable UUID id) {
        return pdcaService.findById(id);
    }

    @PatchMapping("/cycles/{id}/advance")
    @Transactional
    public PdcaDto.CycleResponse advanceCycle(@PathVariable UUID id) {
        return pdcaService.advanceCycle(id);
    }

    @PatchMapping("/cycles/{id}/cancel")
    @Transactional
    public PdcaDto.CycleResponse cancelCycle(@PathVariable UUID id) {
        return pdcaService.cancelCycle(id);
    }

    @PostMapping("/cycles/{id}/steps")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public PdcaDto.StepResponse addStep(
            @PathVariable UUID id,
            @Valid @RequestBody PdcaWebDto.StepRequest request) {
        return pdcaService.addStep(id, request.toCommand());
    }

    @PatchMapping("/cycles/{id}/steps/{stepId}")
    @Transactional
    public PdcaDto.StepResponse updateStep(
            @PathVariable UUID id,
            @PathVariable UUID stepId,
            @RequestBody PdcaWebDto.StepRequest request) {
        return pdcaService.updateStep(id, stepId, request.toCommand());
    }

    @PutMapping("/cycles/{id}/steps/{stepId}")
    @Transactional
    public PdcaDto.StepResponse editStep(
            @PathVariable UUID id,
            @PathVariable UUID stepId,
            @Valid @RequestBody PdcaWebDto.StepEditRequest request) {
        return pdcaService.editStep(id, stepId, request.toCommand());
    }

    @DeleteMapping("/cycles/{id}/steps/{stepId}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteStep(@PathVariable UUID id, @PathVariable UUID stepId) {
        pdcaService.deleteStep(id, stepId);
    }

    private static CycleQuery toQuery(Pageable pageable) {
        return new CycleQuery(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().stream()
                        .map(o -> new CycleSort(o.getProperty(), o.isAscending(), o.isIgnoreCase()))
                        .toList());
    }
}
