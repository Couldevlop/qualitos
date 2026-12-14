package com.openlab.qualitos.core.user;

import com.openlab.qualitos.core.common.MissingTenantContextException;
import com.openlab.qualitos.core.contributor.application.ContributorSeats;
import com.openlab.qualitos.core.contributor.domain.MemberSeat;
import com.openlab.qualitos.core.externalaccess.domain.ExternalAccessDeadline;
import com.openlab.qualitos.core.identity.IdentityProvider;
import com.openlab.qualitos.core.identity.PlatformRoles;
import com.openlab.qualitos.core.security.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * Les membres d'un client et leurs comptes de connexion (ADR 0079).
 *
 * <p>Le client vient TOUJOURS du jeton. Une lecture ou une écriture par
 * identifiant vérifie que le membre est du client du jeton : le filtre Hibernate
 * par client ne s'applique pas à une lecture par clé primaire, et sans ce
 * contrôle un administrateur pouvait modifier le membre d'un autre client
 * (404 indiscernable de l'absence).
 *
 * <p>Les rôles se règlent dans le fournisseur d'identité ET ici : c'est le
 * fournisseur qui les met dans le jeton, donc c'est lui qui fait foi ; la table
 * en garde la copie que l'écran affiche.
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final IdentityProvider identity;
    private final ContributorSeats seats;
    private Clock clock = Clock.systemUTC();

    public UserService(UserRepository userRepository, IdentityProvider identity, ContributorSeats seats) {
        this.userRepository = userRepository;
        this.identity = identity;
        this.seats = seats;
    }

    /**
     * L'horloge qui dit le jour d'aujourd'hui : celle de l'application
     * ({@code ClockConfig}), ou celle d'un banc.
     */
    @Autowired(required = false)
    void useClock(Clock clock) {
        this.clock = clock;
    }

    /**
     * Résout le tenant courant depuis le JWT (via TenantContext).
     * Lève MissingTenantContextException si absent — jamais depuis le body.
     */
    private UUID resolveTenantId() {
        String tenantId = TenantContext.getTenantId();
        if (tenantId == null) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(tenantId);
    }

    public Page<UserDto.Response> findAll(Pageable pageable) {
        // Le filtre Hibernate tenantFilter est activé par TenantHibernateFilterInterceptor
        // avant l'exécution de cette requête — isolation garantie au niveau base.
        return userRepository.findAll(pageable).map(UserDto.Response::from);
    }

    public UserDto.Response findById(UUID id) {
        return UserDto.Response.from(memberOfTenant(id));
    }

    public UserDto.Response findByKeycloakId(String keycloakId) {
        UUID tenant = resolveTenantId();
        return userRepository.findByKeycloakId(keycloakId)
                .filter(u -> tenant.equals(u.getTenantId()))
                .map(UserDto.Response::from)
                .orElseThrow(() -> new UserNotFoundException(keycloakId));
    }

    @Transactional
    public UserDto.Response create(UserDto.CreateRequest request) {
        // Le tenantId vient TOUJOURS du JWT, jamais du body
        UUID tenantId = resolveTenantId();

        // Forme du realm (minuscules) : celle qu'attend chk_app_user_roles_role.
        // Écrits tels quels, « ADMIN_TENANT » ou « admin » faisaient échouer
        // l'insertion sur la contrainte, en 500.
        Set<String> roles = PlatformRoles.validated(request.roles());

        if (userRepository.existsByKeycloakId(request.keycloakId())) {
            throw new UserAlreadyExistsException(request.keycloakId());
        }
        // Un lecteur n'est jamais refusé ; un contributeur, si la licence est pleine (ADR 0162).
        seats.ensureRoomFor(tenantId, MemberSeat.NONE, new MemberSeat(roles, true));

        AppUser user = AppUser.builder()
                .tenantId(tenantId)
                .keycloakId(request.keycloakId())
                .email(request.email())
                .roles(roles)
                .active(true)
                .build();

        AppUser saved = userRepository.save(user);
        log.info("User created: keycloakId={}, tenantId={}", saved.getKeycloakId(), saved.getTenantId());
        return UserDto.Response.from(saved);
    }

    /**
     * Invite un membre dans le client du jeton : son compte est créé avec ses
     * rôles, puis enregistré ici. Si l'enregistrement échoue, le compte créé est
     * supprimé — pas de compte orphelin capable de se connecter sans être membre.
     */
    @Transactional
    public UserDto.InviteResponse invite(UserDto.InviteRequest request) {
        UUID tenantId = resolveTenantId();
        Set<String> roles = PlatformRoles.validated(request.roles());
        // Avant de créer le compte : un refus ne laisse rien derrière lui (ADR 0082).
        // Un lecteur n'est jamais refusé ; un contributeur, si la licence est pleine (ADR 0162).
        seats.ensureRoomFor(tenantId, MemberSeat.NONE, new MemberSeat(roles, true));
        // Avant de créer le compte, comme la limite : un auditeur externe sans
        // date de fin est refusé sans rien laisser derrière lui (ADR 0159).
        Instant echeance = ExternalAccessDeadline.resolve(roles, request.accessEndsOn(), null,
                LocalDate.now(clock)).orElse(null);
        IdentityProvider.CreatedAccount compte = identity.create(new IdentityProvider.NewAccount(
                tenantId, request.email().strip(), request.firstName(), request.lastName(), roles));
        try {
            if (echeance != null) {
                identity.setAccessUntil(compte.accountId(), echeance);
            }
            AppUser saved = userRepository.saveAndFlush(AppUser.builder()
                    .tenantId(tenantId)
                    .keycloakId(compte.accountId())
                    .email(request.email().strip())
                    .displayName(AppUser.displayNameOf(request.firstName(), request.lastName()))
                    .roles(roles)
                    .accessUntil(echeance)
                    .active(true)
                    .build());
            log.info("user.invited user_id={} tenant_id={}", saved.getId(), tenantId);
            return new UserDto.InviteResponse(UserDto.Response.from(saved), compte.temporaryPassword(),
                    compte.invitationSent());
        } catch (RuntimeException e) {
            identity.delete(compte.accountId());
            throw e;
        }
    }

    /**
     * Change les rôles ou l'état d'un membre du client du jeton — dans son compte
     * de connexion d'abord : c'est lui que le jeton reflète.
     */
    @Transactional
    public UserDto.Response update(UUID id, UserDto.UpdateRequest request) {
        AppUser user = memberOfTenant(id);

        Set<String> roles = request.roles() != null && !request.roles().isEmpty()
                ? PlatformRoles.validated(request.roles()) : null;
        // L'échéance se décide AVANT d'écrire quoi que ce soit : un rôle
        // d'auditeur externe sans date de fin ne doit rien changer (ADR 0159).
        Instant echeance = ExternalAccessDeadline.resolve(roles != null ? roles : user.getRoles(),
                request.accessEndsOn(), user.getAccessUntil(), LocalDate.now(clock)).orElse(null);
        // Avant d'écrire, comme l'échéance : un rôle d'écriture donné à un
        // lecteur, ou un contributeur réactivé, prend une place (ADR 0162).
        seats.ensureRoomFor(user.getTenantId(), new MemberSeat(user.getRoles(), user.isActive()),
                new MemberSeat(roles != null ? roles : user.getRoles(),
                        request.active() != null ? request.active() : user.isActive()));
        if (roles != null) {
            identity.setRoles(user.getKeycloakId(), roles);
            user.setRoles(roles);
        }
        if (!java.util.Objects.equals(echeance, user.getAccessUntil())) {
            identity.setAccessUntil(user.getKeycloakId(), echeance);
            user.setAccessUntil(echeance);
        }
        if (request.active() != null && request.active() != user.isActive()) {
            identity.setEnabled(user.getKeycloakId(), request.active());
            user.setActive(request.active());
            if (!request.active()) {
                revoquerLesSessions(user);
            }
        }

        AppUser saved = userRepository.save(user);
        log.info("User updated: id={}", saved.getId());
        return UserDto.Response.from(saved);
    }

    /** Retire l'accès sans effacer l'historique : le compte est désactivé, pas supprimé. */
    @Transactional
    public void deactivate(UUID id) {
        AppUser user = memberOfTenant(id);
        identity.setEnabled(user.getKeycloakId(), false);
        user.setActive(false);
        userRepository.save(user);
        revoquerLesSessions(user);
        log.info("User deactivated: id={}", id);
    }

    /**
     * Ferme les sessions ouvertes du compte qu'on vient de fermer.
     *
     * <p>DESACTIVER N'EST PAS REVOQUER. Sans cet appel, le fournisseur
     * d'identite refuse de delivrer de NOUVEAUX jetons, mais celui que la
     * personne a deja dans son navigateur reste valable jusqu'a son echeance :
     * elle continue de lire, d'ecrire et de signer pendant tout ce temps, avec
     * un compte que l'administrateur croit ferme. Or on desactive justement les
     * jours ou l'on ne peut pas attendre.
     *
     * <p>L'ECHEC NE DEFAIT PAS LA DESACTIVATION. Le compte est deja ferme en
     * base et chez le fournisseur ; relever l'exception annulerait la
     * transaction et rouvrirait un acces qu'on voulait couper -- on aurait
     * echoue a faire PLUS, et on finirait par faire MOINS. On le journalise en
     * erreur, ce qui laisse une trace a reprendre, la session expirant de
     * toute facon d'elle-meme.
     */
    private void revoquerLesSessions(AppUser user) {
        try {
            identity.logout(user.getKeycloakId());
        } catch (RuntimeException e) {
            log.error("user.sessions.revocation-failed user_id={} reason={}",
                    user.getId(), e.getMessage());
        }
    }

    private AppUser memberOfTenant(UUID id) {
        UUID tenant = resolveTenantId();
        return userRepository.findById(id)
                .filter(u -> tenant.equals(u.getTenantId()))
                .orElseThrow(() -> new UserNotFoundException(id));
    }
}
