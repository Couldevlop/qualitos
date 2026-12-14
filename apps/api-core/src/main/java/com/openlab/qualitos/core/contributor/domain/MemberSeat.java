package com.openlab.qualitos.core.contributor.domain;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * La place qu'un membre du client occupe dans la licence (ADR 0162).
 *
 * <p>La licence compte les CONTRIBUTEURS : un membre actif qui porte au moins un
 * rôle qui crée ou modifie. Un membre dont tous les rôles sont de lecture
 * ({@link #READING_ROLES}) est un LECTEUR : il n'occupe aucune place, et le
 * nombre de lecteurs est illimité. Un membre désactivé n'occupe rien.
 *
 * <p>Le classement se fait par rôle, et non par droit : api-core ne voit pas la
 * matrice des droits que chaque client règle dans le moteur. Un rôle de la liste
 * de lecture reste un lecteur même si le client lui a accordé un geste
 * d'écriture dans sa matrice ; l'ADR le dit et en tire les conséquences.
 *
 * @param roles  les rôles de plateforme du membre, tels que l'annuaire les garde
 * @param active vrai si le compte est actif
 */
public record MemberSeat(Set<String> roles, boolean active) {

    /** Les rôles qui écrivent : chacun fait du membre un contributeur. */
    public static final Set<String> WRITING_ROLES = Set.of(
            "admin_tenant", "quality_director", "quality_manager", "user");

    /** Les rôles de lecture (§16) : l'auditeur interne et l'auditeur tiers. */
    public static final Set<String> READING_ROLES = Set.of("auditor", "external_auditor");

    /** Les anciens noms, ramenés à celui du realm, comme le fait l'annuaire. */
    private static final Map<String, String> ALIASES = Map.of(
            "admin", "admin_tenant",
            "director_quality", "quality_director");

    /** Personne : l'état d'avant d'un membre qui arrive. */
    public static final MemberSeat NONE = new MemberSeat(Set.of(), false);

    public MemberSeat {
        roles = roles == null ? Set.of() : Set.copyOf(roles);
    }

    /** Vrai si ce membre occupe une place de contributeur. */
    public boolean takesSeat() {
        return active && writes(roles);
    }

    /**
     * Vrai si le passage de {@code before} à {@code after} prend une place de
     * plus : un lecteur qui reçoit un rôle d'écriture, un contributeur réactivé,
     * un contributeur qui arrive. Un contributeur qui change de rôle d'écriture
     * occupait déjà sa place.
     */
    public static boolean takesOneMore(MemberSeat before, MemberSeat after) {
        return after.takesSeat() && !before.takesSeat();
    }

    /** Vrai si l'un des rôles écrit ; la casse et les anciens noms sont ramenés à la forme du realm. */
    public static boolean writes(Collection<String> roles) {
        if (roles == null) {
            return false;
        }
        for (String role : roles) {
            if (role != null) {
                String nom = role.strip().toLowerCase(Locale.ROOT);
                if (WRITING_ROLES.contains(ALIASES.getOrDefault(nom, nom))) {
                    return true;
                }
            }
        }
        return false;
    }
}
