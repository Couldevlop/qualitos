package com.openlab.qualitos.core.partnerbranding.web;

import com.openlab.qualitos.core.edition.SaasOnly;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingService;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.BrandView;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerLogo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * La marque d'un cabinet — couleur et logo — tenue par l'éditeur (ADR 0160).
 *
 * <p>Même garde que la fiche du cabinet : super administrateur, et
 * {@link SaasOnly} (ADR 0082). Le logo est servi avec les précautions du logo
 * d'un client (type validé, {@code nosniff}, CSP fermée) : c'est un fichier venu
 * de l'extérieur, affiché dans le domaine applicatif.
 */
@RestController
@RequestMapping("/api/v1/partner-firms/{firmId}/branding")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Partner firms", description = "Cabinets partenaires — éditeur seulement")
@SaasOnly
public class PartnerFirmBrandingController {

    private static final Logger log = LoggerFactory.getLogger(PartnerFirmBrandingController.class);

    private final PartnerBrandingService service;

    public PartnerFirmBrandingController(PartnerBrandingService service) {
        this.service = service;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Read a partner firm's report branding")
    public ResponseEntity<BrandView> get(@PathVariable UUID firmId) {
        return ResponseEntity.ok(service.view(firmId));
    }

    @PutMapping
    @Transactional
    @Operation(summary = "Set or clear a partner firm's brand colour")
    public ResponseEntity<BrandView> recolor(@PathVariable UUID firmId, @RequestBody ColorRequest request) {
        BrandView saved = service.recolor(firmId, request == null ? null : request.brandColor());
        log.info("partner.firm.brand.color firm_id={} color={}", firmId, saved.brandColor());
        return ResponseEntity.ok(saved);
    }

    @GetMapping("/logo")
    @Transactional(readOnly = true)
    @Operation(summary = "Serve a partner firm's logo")
    public ResponseEntity<byte[]> logo(@PathVariable UUID firmId,
                                       @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false)
                                       String ifNoneMatch) {
        Optional<PartnerLogo> found = service.logo(firmId);
        if (found.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        PartnerLogo logo = found.get();
        String etag = "\"" + logo.sha256() + "\"";
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(304).eTag(etag).build();
        }
        return ResponseEntity.ok()
                .eTag(etag)
                .contentType(MediaType.parseMediaType(logo.contentType()))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename("logo").build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .body(logo.content());
    }

    @PostMapping(value = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @Operation(summary = "Upload a partner firm's logo (PNG or JPEG)")
    public ResponseEntity<BrandView> uploadLogo(@PathVariable UUID firmId,
                                                @RequestParam("file") MultipartFile file) throws IOException {
        BrandView saved = service.replaceLogo(firmId, file.getContentType(), file.getBytes());
        log.info("partner.firm.brand.logo.updated firm_id={} bytes={} sha256={}",
                firmId, file.getSize(), saved.logoSha256());
        return ResponseEntity.ok(saved);
    }

    @DeleteMapping("/logo")
    @Transactional
    @Operation(summary = "Remove a partner firm's logo")
    public ResponseEntity<BrandView> removeLogo(@PathVariable UUID firmId) {
        BrandView saved = service.removeLogo(firmId);
        log.info("partner.firm.brand.logo.removed firm_id={}", firmId);
        return ResponseEntity.ok(saved);
    }

    /** {@code null} ou vide : le cabinet n'a plus de couleur. */
    public record ColorRequest(@Size(max = 7) String brandColor) {
    }
}
