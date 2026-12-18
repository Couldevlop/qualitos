package com.openlab.qualitos.quality.procedure.domain;

import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option;

import java.time.Instant;
import java.util.UUID;

/**
 * Un signataire de la procédure : le pilote (obligatoire, toujours le premier) ou un
 * autre, optionnel ou rendu obligatoire.
 *
 * <p>La personne vient de l'annuaire : son compte, et son nom figé à la désignation —
 * un compte renommé ne réécrit pas une signature déjà donnée.
 */
public final class Signatory {

    private final UUID id;
    private UUID accountId;
    private String displayName;
    private String email;
    private Option function;
    private final boolean pilot;
    private boolean required;
    private SignatoryStatus status;
    private Instant signedAt;
    private String hash;

    public Signatory(UUID id, UUID accountId, String displayName, String email, Option function,
                     boolean pilot, boolean required, SignatoryStatus status, Instant signedAt, String hash) {
        if (id == null || function == null || status == null) {
            throw new ProcedureValidationException("Signataire incomplet.");
        }
        this.id = id;
        this.accountId = accountId;
        this.displayName = ProcedureText.clean(displayName, ProcedureText.TITLE, "nom du signataire");
        this.email = ProcedureText.clean(email, ProcedureText.TITLE, "courriel du signataire");
        this.function = function;
        this.pilot = pilot;
        this.required = pilot || required;
        this.status = status;
        this.signedAt = signedAt;
        this.hash = hash;
    }

    static Signatory pilotFor(Option function) {
        return new Signatory(UUID.randomUUID(), null, "", "", function, true, true,
                SignatoryStatus.DRAFT, null, null);
    }

    void designate(UUID accountId, String displayName, String email, Option function, boolean required) {
        if (status != SignatoryStatus.DRAFT) {
            throw new ProcedureStateException("Un signataire sollicité ou ayant signé ne se modifie plus.");
        }
        this.accountId = accountId;
        this.displayName = ProcedureText.clean(displayName, ProcedureText.TITLE, "nom du signataire");
        this.email = ProcedureText.clean(email, ProcedureText.TITLE, "courriel du signataire");
        if (!pilot) {
            this.function = function;
            this.required = required;
        }
    }

    void request() {
        status = SignatoryStatus.REQUESTED;
    }

    void sign(Instant at, String contentHash) {
        status = SignatoryStatus.SIGNED;
        signedAt = at;
        hash = contentHash;
    }

    void reset() {
        status = SignatoryStatus.DRAFT;
        signedAt = null;
        hash = null;
    }

    public UUID id() { return id; }
    public UUID accountId() { return accountId; }
    public String displayName() { return displayName; }
    public String email() { return email; }
    public Option function() { return function; }
    public boolean pilot() { return pilot; }
    public boolean required() { return required; }
    public SignatoryStatus status() { return status; }
    public Instant signedAt() { return signedAt; }
    public String hash() { return hash; }
}
