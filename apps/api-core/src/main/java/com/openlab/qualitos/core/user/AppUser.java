package com.openlab.qualitos.core.user;

import com.openlab.qualitos.core.common.SearchText;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Utilisateur applicatif QualitOS.
 *
 * <p>Chaque {@code AppUser} correspond à un utilisateur Keycloak (clé {@code keycloakId}).
 * Le {@code tenantId} est toujours extrait du JWT — jamais du body de la requête.
 *
 * <p>Le filtre Hibernate {@code tenantFilter} garantit qu'aucune requête sur cette
 * entité ne peut retourner des lignes d'un tenant différent du tenant courant.
 * La RLS PostgreSQL constitue une deuxième couche de défense.
 */
@Entity
@Table(
    name = "app_users",
    uniqueConstraints = {
        @UniqueConstraint(name = "uq_app_users_keycloak_id", columnNames = "keycloak_id"),
        @UniqueConstraint(name = "uq_app_users_tenant_email", columnNames = {"tenant_id", "email"})
    }
)
@EntityListeners(AuditingEntityListener.class)
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @NotNull
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @NotBlank
    @Column(name = "keycloak_id", nullable = false, length = 36)
    private String keycloakId;

    @NotBlank
    @Email
    @Size(max = 255)
    @Column(name = "email", nullable = false)
    private String email;

    /**
     * Rôles de plateforme du membre, écrits comme le realm les émet (V9,
     * {@link com.openlab.qualitos.core.identity.PlatformRoles}) : super_admin,
     * admin_tenant, quality_director, quality_manager, auditor, user,
     * external_auditor. Table {@code app_user_roles}.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
        name = "app_user_roles",
        joinColumns = @JoinColumn(name = "user_id")
    )
    @Column(name = "role", nullable = false, length = 50)
    @Builder.Default
    private Set<String> roles = new HashSet<>();

    /**
     * Nom affiché dans l'annuaire (ADR 0091), tel que saisi à l'invitation.
     * {@code null} pour un membre enregistré sans nom : l'annuaire montre alors
     * son adresse.
     */
    @Size(max = 200)
    @Column(name = "display_name", length = 200)
    private String displayName;

    /**
     * Forme de recherche du nom et de l'adresse ({@link SearchText}), recalculée
     * à chaque écriture : jamais saisie, jamais exposée.
     */
    @Column(name = "search_key", nullable = false, length = 512)
    @Setter(AccessLevel.NONE)
    private String searchKey;

    /**
     * L'échéance de l'accès d'un auditeur externe (ADR 0159) ; nulle pour les
     * autres rôles. Copie pour l'affichage : c'est l'attribut du compte, publié
     * dans le jeton, qui ferme l'accès.
     */
    @Column(name = "access_until")
    private Instant accessUntil;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** La clé de recherche suit le nom et l'adresse à chaque écriture. */
    @PrePersist
    @PreUpdate
    void refreshSearchKey() {
        String key = (SearchText.normalize(displayName) + " " + SearchText.normalize(email)).strip();
        this.searchKey = key.length() > 512 ? key.substring(0, 512) : key;
    }

    /**
     * Le nom à afficher, composé du prénom et du nom saisis ; {@code null} quand
     * aucun des deux n'est renseigné.
     */
    public static String displayNameOf(String firstName, String lastName) {
        String full = ((firstName == null ? "" : firstName.strip()) + " "
                + (lastName == null ? "" : lastName.strip())).strip();
        if (full.isEmpty()) {
            return null;
        }
        return full.length() > 200 ? full.substring(0, 200).strip() : full;
    }
}
