package com.openlab.qualitos.core.partner;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Ce qui entre et ce qui sort du domaine partenaire. */
public final class PartnerDto {

    private PartnerDto() {
    }

    // ---------- le cabinet ----------

    public record FirmRequest(
            @NotBlank @Size(min = 3, max = 63)
            @Pattern(regexp = "^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$",
                    message = "identifiant attendu en minuscules, chiffres et tirets")
            String slug,
            @NotBlank @Size(max = 255) String name,
            @Size(max = 255) String legalName,
            @Size(max = 64) String legalForm,
            @Size(max = 64) String registrationNumber,
            @Size(max = 32) String vatNumber,
            @Size(max = 255) String addressLine1,
            @Size(max = 255) String addressLine2,
            @Size(max = 16) String postalCode,
            @Size(max = 128) String city,
            // DEUX LETTRES, la casse est indifferente. Le service met en
            // majuscules avant d'enregistrer : « fr » est un code pays juste,
            // ecrit en minuscules, et le refuser apprendrait a l'utilisateur
            // une regle de forme qui ne sert qu'a la machine. Ce qui n'est pas
            // deux lettres reste refuse -- normaliser n'est pas rattraper.
            @Pattern(regexp = "^[A-Za-z]{2}$|^$",
                    message = "code pays attendu sur deux lettres (ISO 3166-1)")
            String countryCode,
            @Email @Size(max = 254) String contactEmail,
            @Size(max = 32) String contactPhone,
            // Nul vaut PARTNER : un cabinet ordinaire. PUBLISHER designe l'equipe
            // de l'editeur, qui entre chez un client sur son accord (ADR 0158 §7).
            FirmKind kind
    ) {}

    public record FirmResponse(
            UUID id,
            String slug,
            String name,
            String legalName,
            String legalForm,
            String registrationNumber,
            String vatNumber,
            String addressLine1,
            String addressLine2,
            String postalCode,
            String city,
            String countryCode,
            String contactEmail,
            String contactPhone,
            boolean active,
            long consultantCount,
            long grantedCount,
            Instant createdAt,
            FirmKind kind
    ) {
        static FirmResponse from(PartnerFirm firm, long consultants, long granted) {
            return new FirmResponse(firm.getId(), firm.getSlug(), firm.getName(),
                    firm.getLegalName(), firm.getLegalForm(), firm.getRegistrationNumber(),
                    firm.getVatNumber(), firm.getAddressLine1(), firm.getAddressLine2(),
                    firm.getPostalCode(), firm.getCity(), firm.getCountryCode(),
                    firm.getContactEmail(), firm.getContactPhone(),
                    firm.isActive(), consultants, granted, firm.getCreatedAt(), firm.getKind());
        }
    }

    // ---------- les consultants ----------

    public record ConsultantRequest(
            @NotBlank @Size(max = 255) String displayName,
            @NotBlank @Email @Size(max = 254) String email
    ) {}

    public record ConsultantResponse(
            UUID id,
            UUID firmId,
            String displayName,
            String email,
            boolean active,
            /** Vrai des que la personne s'est connectee une premiere fois. */
            boolean linked
    ) {
        static ConsultantResponse from(PartnerConsultant c) {
            return new ConsultantResponse(c.getId(), c.getFirmId(), c.getDisplayName(),
                    c.getEmail(), c.isActive(), c.getAccountId() != null);
        }
    }

    // ---------- les accords ----------

    /** Ce que l'editeur propose : un cabinet, un client, et l'objet de la mission. */
    public record ProposeRequest(
            @NotNull UUID tenantId,
            @NotNull EngagementScope scope,
            @Size(max = 500) String purpose
    ) {}

    /**
     * Ce que le client accorde. La fin est OBLIGATOIRE et dans le futur : un
     * acces sans terme devient un acces oublie, et c'est exactement ce que cet
     * accord existe pour empecher.
     */
    public record GrantRequest(
            @NotNull EngagementScope scope,
            @NotNull @Future LocalDate endsOn,
            @Size(max = 500) String purpose
    ) {}

    public record EngagementResponse(
            UUID id,
            UUID tenantId,
            String tenantName,
            UUID firmId,
            String firmName,
            FirmKind firmKind,
            EngagementScope scope,
            EngagementStatus status,
            LocalDate startsOn,
            LocalDate endsOn,
            String purpose,
            /** Vrai si l'acces est ouvert AUJOURD'HUI : statut accorde ET dates tenantes. */
            boolean openToday,
            Instant proposedAt,
            Instant decidedAt,
            Instant revokedAt
    ) {
        static EngagementResponse from(PartnerEngagement e, String tenantName, PartnerFirm firm,
                                       LocalDate today) {
            return new EngagementResponse(e.getId(), e.getTenantId(), tenantName,
                    e.getFirmId(), firm == null ? null : firm.getName(),
                    firm == null ? null : firm.getKind(), e.getScope(), e.getStatus(),
                    e.getStartsOn(), e.getEndsOn(), e.getPurpose(),
                    e.opensAccessOn(today), e.getProposedAt(), e.getDecidedAt(), e.getRevokedAt());
        }
    }
}
