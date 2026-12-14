package com.openlab.qualitos.core.user;

import com.openlab.qualitos.core.common.MissingTenantContextException;
import com.openlab.qualitos.core.security.TenantContext;
import com.openlab.qualitos.core.edition.EditionExceptions;
import com.openlab.qualitos.core.contributor.application.ContributorSeats;
import com.openlab.qualitos.core.contributor.domain.MemberSeat;
import com.openlab.qualitos.core.externalaccess.domain.ExternalAccessDeadlineException;
import com.openlab.qualitos.core.identity.IdentityProvider;
import com.openlab.qualitos.core.identity.InvalidRoleException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserService")
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private IdentityProvider identity;

    /** Les places de contributeurs de la licence : sans réglage, elles ne refusent rien. */
    @Mock
    private ContributorSeats seats;

    @InjectMocks
    private UserService userService;

    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();

    private AppUser sampleUser;

    @BeforeEach
    void setUp() {
        sampleUser = AppUser.builder()
                .id(USER_ID)
                .tenantId(TENANT_ID)
                .keycloakId("kc-user-abc")
                .email("alice@acme.com")
                .roles(Set.of("QUALITY_MANAGER"))
                .active(true)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    @Nested
    @DisplayName("findAll")
    class FindAll {

        @Test
        @DisplayName("Returns page of user DTOs")
        void returnsPageOfDtos() {
            Pageable pageable = PageRequest.of(0, 20);
            given(userRepository.findAll(pageable))
                    .willReturn(new PageImpl<>(List.of(sampleUser)));

            Page<UserDto.Response> result = userService.findAll(pageable);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).email()).isEqualTo("alice@acme.com");
        }

        @Test
        @DisplayName("Returns empty page when no users exist")
        void returnsEmptyPage() {
            Pageable pageable = PageRequest.of(0, 20);
            given(userRepository.findAll(pageable)).willReturn(Page.empty());

            Page<UserDto.Response> result = userService.findAll(pageable);

            assertThat(result.getContent()).isEmpty();
        }
    }

    @Nested
    @DisplayName("findById")
    class FindById {

        @BeforeEach
        void tenant() {
            TenantContext.setTenantId(TENANT_ID.toString());
        }

        @Test
        @DisplayName("Returns user DTO when found")
        void returnsDtoWhenFound() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));

            UserDto.Response result = userService.findById(USER_ID);

            assertThat(result.id()).isEqualTo(USER_ID);
            assertThat(result.tenantId()).isEqualTo(TENANT_ID);
            assertThat(result.email()).isEqualTo("alice@acme.com");
        }

        @Test
        @DisplayName("Throws UserNotFoundException when not found")
        void throwsWhenNotFound() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> userService.findById(USER_ID))
                    .isInstanceOf(UserNotFoundException.class)
                    .hasMessageContaining(USER_ID.toString());
        }
    }

    @Nested
    @DisplayName("findByKeycloakId")
    class FindByKeycloakId {

        @BeforeEach
        void tenant() {
            TenantContext.setTenantId(TENANT_ID.toString());
        }

        @Test
        @DisplayName("Returns user DTO when keycloakId found")
        void returnsDtoWhenFound() {
            given(userRepository.findByKeycloakId("kc-user-abc"))
                    .willReturn(Optional.of(sampleUser));

            UserDto.Response result = userService.findByKeycloakId("kc-user-abc");

            assertThat(result.keycloakId()).isEqualTo("kc-user-abc");
        }

        @Test
        @DisplayName("Throws UserNotFoundException when keycloakId not found")
        void throwsWhenNotFound() {
            given(userRepository.findByKeycloakId("unknown")).willReturn(Optional.empty());

            assertThatThrownBy(() -> userService.findByKeycloakId("unknown"))
                    .isInstanceOf(UserNotFoundException.class)
                    .hasMessageContaining("unknown");
        }
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("Creates user with tenantId from TenantContext (JWT) — never from body")
        void createsTenantIdFromContext() {
            TenantContext.setTenantId(TENANT_ID.toString());

            UserDto.CreateRequest request = new UserDto.CreateRequest(
                    "kc-new-user", "bob@acme.com", Set.of("USER"));

            given(userRepository.existsByKeycloakId("kc-new-user")).willReturn(false);
            given(userRepository.save(any(AppUser.class))).willAnswer(inv -> {
                AppUser u = inv.getArgument(0);
                return AppUser.builder()
                        .id(UUID.randomUUID())
                        .tenantId(u.getTenantId())
                        .keycloakId(u.getKeycloakId())
                        .email(u.getEmail())
                        .roles(u.getRoles())
                        .active(true)
                        .createdAt(Instant.now())
                        .updatedAt(Instant.now())
                        .build();
            });

            UserDto.Response result = userService.create(request);

            ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
            verify(userRepository).save(captor.capture());

            // tenant_id doit venir du contexte JWT, pas du body
            assertThat(captor.getValue().getTenantId()).isEqualTo(TENANT_ID);
            assertThat(result.email()).isEqualTo("bob@acme.com");
        }

        @Test
        @DisplayName("Throws MissingTenantContextException when no tenant in context")
        void throwsWhenNoTenantContext() {
            // TenantContext vide — aucun JWT tenant_id
            UserDto.CreateRequest request = new UserDto.CreateRequest(
                    "kc-no-tenant", "test@test.com", Set.of("USER"));

            assertThatThrownBy(() -> userService.create(request))
                    .isInstanceOf(MissingTenantContextException.class);
        }

        @Test
        @DisplayName("Throws UserAlreadyExistsException when keycloakId already exists")
        void throwsWhenKeycloakIdExists() {
            TenantContext.setTenantId(TENANT_ID.toString());
            given(userRepository.existsByKeycloakId("kc-existing")).willReturn(true);

            UserDto.CreateRequest request = new UserDto.CreateRequest(
                    "kc-existing", "other@acme.com", Set.of("USER"));

            assertThatThrownBy(() -> userService.create(request))
                    .isInstanceOf(UserAlreadyExistsException.class)
                    .hasMessageContaining("kc-existing");
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @BeforeEach
        void tenant() {
            TenantContext.setTenantId(TENANT_ID.toString());
        }

        @Test
        @DisplayName("Updates roles when roles are provided")
        void updatesRoles() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            given(userRepository.save(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));

            UserDto.UpdateRequest request = new UserDto.UpdateRequest(
                    Set.of("QUALITY_DIRECTOR", "AUDITOR"), null, null);

            UserDto.Response result = userService.update(USER_ID, request);

            // Normalisés en noms du realm, et réglés dans le compte de connexion d'abord.
            assertThat(result.roles()).containsExactlyInAnyOrder("quality_director", "auditor");
            verify(identity).setRoles("kc-user-abc", Set.of("quality_director", "auditor"));
        }

        @Test
        @DisplayName("Updates active status")
        void updatesActiveStatus() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            given(userRepository.save(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));

            UserDto.UpdateRequest request = new UserDto.UpdateRequest(
                    Set.of("USER"), false, null);

            UserDto.Response result = userService.update(USER_ID, request);

            assertThat(result.active()).isFalse();
            verify(identity).setEnabled("kc-user-abc", false);
            // DESACTIVER N'EST PAS REVOQUER : sans cette fermeture, le jeton
            // deja dans le navigateur reste valable jusqu'a son echeance, et la
            // personne continue de lire, d'ecrire et de signer avec un compte
            // que l'administrateur croit ferme.
            verify(identity).logout("kc-user-abc");
        }

        @Test
        @DisplayName("Throws UserNotFoundException when user not found")
        void throwsWhenNotFound() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

            UserDto.UpdateRequest request = new UserDto.UpdateRequest(Set.of("USER"), null, null);
            assertThatThrownBy(() -> userService.update(USER_ID, request))
                    .isInstanceOf(UserNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("deactivate")
    class Deactivate {

        @BeforeEach
        void tenant() {
            TenantContext.setTenantId(TENANT_ID.toString());
        }

        @Test
        @DisplayName("Sets active to false on user")
        void deactivatesUser() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            given(userRepository.save(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));

            userService.deactivate(USER_ID);

            ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
            verify(userRepository).save(captor.capture());
            assertThat(captor.getValue().isActive()).isFalse();
            verify(identity).setEnabled("kc-user-abc", false);
            // Le MEME invariant sur le chemin que l'ecran emprunte : la console
            // retire l'acces par une modification, pas par la desactivation
            // dediee. Couvrir l'un sans l'autre laissait la moitie du produit
            // sans revocation.
            verify(identity).logout("kc-user-abc");
        }

        @Test
        @DisplayName("La fermeture des sessions qui echoue ne rouvre pas l'acces")
        void laRevocationQuiEchoueNeDefaitPasLaDesactivation() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            given(userRepository.save(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));
            // Le fournisseur d'identite ne repond pas sur la fermeture.
            willThrow(new IllegalStateException("keycloak injoignable"))
                    .given(identity).logout("kc-user-abc");

            // On ne releve pas : le compte est deja ferme en base et chez le
            // fournisseur. Relever annulerait la transaction et ROUVRIRAIT un
            // acces qu'on voulait couper -- on aurait echoue a faire plus, et
            // on finirait par faire moins.
            userService.deactivate(USER_ID);

            ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
            verify(userRepository).save(captor.capture());
            assertThat(captor.getValue().isActive()).isFalse();
            verify(identity).setEnabled("kc-user-abc", false);
        }

        @Test
        @DisplayName("Throws UserNotFoundException when user not found")
        void throwsWhenNotFound() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> userService.deactivate(USER_ID))
                    .isInstanceOf(UserNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("isolation et invitation")
    class IsolationEtInvitation {

        @BeforeEach
        void tenant() {
            TenantContext.setTenantId(TENANT_ID.toString());
        }

        @Test
        @DisplayName("Un membre d'un autre client est introuvable, en lecture comme en écriture")
        void autreClientIntrouvable() {
            AppUser etranger = AppUser.builder().id(USER_ID).tenantId(UUID.randomUUID()).keycloakId("kc-x")
                    .email("x@autre.fr").roles(Set.of("user")).active(true).build();
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(etranger));
            given(userRepository.findByKeycloakId("kc-x")).willReturn(Optional.of(etranger));

            assertThatThrownBy(() -> userService.findById(USER_ID)).isInstanceOf(UserNotFoundException.class);
            assertThatThrownBy(() -> userService.findByKeycloakId("kc-x")).isInstanceOf(UserNotFoundException.class);
            assertThatThrownBy(() -> userService.update(USER_ID, new UserDto.UpdateRequest(Set.of("admin_tenant"), null, null)))
                    .isInstanceOf(UserNotFoundException.class);
            assertThatThrownBy(() -> userService.deactivate(USER_ID)).isInstanceOf(UserNotFoundException.class);
            verifyNoInteractions(identity);
        }

        @Test
        @DisplayName("Un rôle hors liste — super_admin compris — est refusé avant d'écrire où que ce soit")
        void roleNonAttribuable() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            assertThatThrownBy(() -> userService.update(USER_ID, new UserDto.UpdateRequest(Set.of("super_admin"), null, null)))
                    .isInstanceOf(InvalidRoleException.class);
            assertThatThrownBy(() -> userService.invite(new UserDto.InviteRequest("b@acme.fr", null, null, Set.of("super_admin"), null)))
                    .isInstanceOf(InvalidRoleException.class);
            verifyNoInteractions(identity);
        }

        @Test
        @DisplayName("Inviter crée le compte dans le client du jeton, puis le membre ; le mot de passe provisoire est rendu")
        void inviteDansLeClientDuJeton() {
            given(identity.create(any())).willReturn(new IdentityProvider.CreatedAccount("kc-new", "xxxx-xxxx-xxxx", false));
            given(userRepository.saveAndFlush(any(AppUser.class))).willAnswer(inv -> {
                AppUser u = inv.getArgument(0);
                u.setId(UUID.randomUUID());
                return u;
            });

            UserDto.InviteResponse r = userService.invite(new UserDto.InviteRequest(
                    " bob@acme.fr ", "Bob", "Martin", Set.of("Quality_Manager"), null));

            ArgumentCaptor<IdentityProvider.NewAccount> compte = ArgumentCaptor.forClass(IdentityProvider.NewAccount.class);
            verify(identity).create(compte.capture());
            assertThat(compte.getValue().tenantId()).isEqualTo(TENANT_ID);
            assertThat(compte.getValue().email()).isEqualTo("bob@acme.fr");
            assertThat(compte.getValue().roles()).containsExactly("quality_manager");
            assertThat(r.user().keycloakId()).isEqualTo("kc-new");
            assertThat(r.user().tenantId()).isEqualTo(TENANT_ID);
            assertThat(r.temporaryPassword()).isEqualTo("xxxx-xxxx-xxxx");
            assertThat(r.invitationSent()).isFalse();

            // Le nom saisi à l'invitation devient le nom affiché dans l'annuaire (ADR 0091).
            ArgumentCaptor<AppUser> membre = ArgumentCaptor.forClass(AppUser.class);
            verify(userRepository).saveAndFlush(membre.capture());
            assertThat(membre.getValue().getDisplayName()).isEqualTo("Bob Martin");
        }

        @Test
        @DisplayName("Si le membre ne s'enregistre pas, le compte créé est supprimé")
        void compensation() {
            given(identity.create(any())).willReturn(new IdentityProvider.CreatedAccount("kc-new", null, true));
            given(userRepository.saveAndFlush(any(AppUser.class))).willThrow(new IllegalStateException("contrainte"));

            assertThatThrownBy(() -> userService.invite(new UserDto.InviteRequest("bob@acme.fr", null, null, Set.of("user"), null)))
                    .isInstanceOf(IllegalStateException.class);
            verify(identity).delete("kc-new");
        }

        @Test
        @DisplayName("Licence pleine : l'invitation d'un contributeur est refusée AVANT de créer le compte (ADR 0082, 0162)")
        void plafondDeLaLicence() {
            willThrow(new EditionExceptions.MemberLimitReached(25)).given(seats)
                    .ensureRoomFor(TENANT_ID, MemberSeat.NONE, new MemberSeat(Set.of("user"), true));

            assertThatThrownBy(() -> userService.invite(new UserDto.InviteRequest("bob@acme.fr", null, null,
                    Set.of("user"), null))).isInstanceOf(EditionExceptions.MemberLimitReached.class);
            verifyNoInteractions(identity);
        }

        @Test
        @DisplayName("Un lecteur invité est présenté comme lecteur aux places de la licence (ADR 0162)")
        void lecteurInvite() {
            given(identity.create(any())).willReturn(new IdentityProvider.CreatedAccount("kc-new", null, true));
            given(userRepository.saveAndFlush(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));

            userService.invite(new UserDto.InviteRequest("eve@acme.fr", null, null, Set.of("auditor"), null));

            verify(seats).ensureRoomFor(TENANT_ID, MemberSeat.NONE, new MemberSeat(Set.of("auditor"), true));
        }

        @Test
        @DisplayName("Créer un membre contributeur passe aussi par les places de la licence (ADR 0162)")
        void creationVerifieLesPlaces() {
            given(userRepository.existsByKeycloakId("kc-x")).willReturn(false);
            willThrow(new EditionExceptions.MemberLimitReached(25)).given(seats)
                    .ensureRoomFor(TENANT_ID, MemberSeat.NONE, new MemberSeat(Set.of("quality_manager"), true));

            assertThatThrownBy(() -> userService.create(new UserDto.CreateRequest("kc-x", "x@acme.fr",
                    Set.of("quality_manager")))).isInstanceOf(EditionExceptions.MemberLimitReached.class);
            verify(userRepository, never()).save(any(AppUser.class));
        }

        @Test
        @DisplayName("Réactiver un compte est présenté aux places de la licence, AVANT d'écrire")
        void reactiverCompteDansLePlafond() {
            sampleUser.setActive(false);
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            willThrow(new EditionExceptions.MemberLimitReached(25)).given(seats).ensureRoomFor(TENANT_ID,
                    new MemberSeat(Set.of("QUALITY_MANAGER"), false), new MemberSeat(Set.of("QUALITY_MANAGER"), true));

            assertThatThrownBy(() -> userService.update(USER_ID, new UserDto.UpdateRequest(null, true, null)))
                    .isInstanceOf(EditionExceptions.MemberLimitReached.class);
            verifyNoInteractions(identity);
        }

        @Test
        @DisplayName("Donner un rôle d'écriture à un lecteur, licence pleine : refusé avant de toucher au compte (ADR 0162)")
        void promotionDUnLecteur() {
            sampleUser.setRoles(new java.util.HashSet<>(Set.of("auditor")));
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            willThrow(new EditionExceptions.MemberLimitReached(25)).given(seats).ensureRoomFor(eq(TENANT_ID),
                    eq(new MemberSeat(Set.of("auditor"), true)), eq(new MemberSeat(Set.of("user"), true)));

            assertThatThrownBy(() -> userService.update(USER_ID, new UserDto.UpdateRequest(Set.of("user"), null, null)))
                    .isInstanceOf(EditionExceptions.MemberLimitReached.class);
            verifyNoInteractions(identity);
            verify(userRepository, never()).save(any(AppUser.class));
        }

        @Test
        @DisplayName("Changer seulement l'état ne touche pas aux rôles ; un état inchangé ne part pas")
        void etatSeul() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            given(userRepository.save(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));
            userService.update(USER_ID, new UserDto.UpdateRequest(null, true, null));
            verifyNoInteractions(identity);
        }
    }

    @Nested
    @DisplayName("échéance d'un auditeur externe (ADR 0159)")
    class EcheanceAuditeurExterne {

        private final java.time.Clock horloge =
                java.time.Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), java.time.ZoneOffset.UTC);
        private final Instant finDuMois = Instant.parse("2027-01-01T00:00:00Z");

        @BeforeEach
        void tenant() {
            TenantContext.setTenantId(TENANT_ID.toString());
            userService.useClock(horloge);
        }

        @Test
        @DisplayName("Inviter un auditeur externe sans date de fin, ou avec une date passée, est refusé avant de créer le compte")
        void inviteSansDate() {
            assertThatThrownBy(() -> userService.invite(new UserDto.InviteRequest("e@cabinet.fr", null, null,
                    Set.of("external_auditor"), null)))
                    .isInstanceOf(ExternalAccessDeadlineException.class);
            assertThatThrownBy(() -> userService.invite(new UserDto.InviteRequest("e@cabinet.fr", null, null,
                    Set.of("external_auditor"), LocalDate.parse("2026-12-11"))))
                    .isInstanceOf(ExternalAccessDeadlineException.class);
            verifyNoInteractions(identity);
        }

        @Test
        @DisplayName("Inviter un auditeur externe pose l'échéance sur le compte et sur le membre")
        void inviteAvecDate() {
            given(identity.create(any())).willReturn(new IdentityProvider.CreatedAccount("kc-e", null, true));
            given(userRepository.saveAndFlush(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));

            UserDto.InviteResponse r = userService.invite(new UserDto.InviteRequest("e@cabinet.fr", null, null,
                    Set.of("external_auditor"), LocalDate.parse("2026-12-31")));

            verify(identity).setAccessUntil("kc-e", finDuMois);
            assertThat(r.user().accessUntil()).isEqualTo(finDuMois);
        }

        @Test
        @DisplayName("Un autre rôle n'a pas d'échéance, même si une date est envoyée")
        void autreRoleSansEcheance() {
            given(identity.create(any())).willReturn(new IdentityProvider.CreatedAccount("kc-u", null, true));
            given(userRepository.saveAndFlush(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));

            UserDto.InviteResponse r = userService.invite(new UserDto.InviteRequest("u@acme.fr", null, null,
                    Set.of("user"), LocalDate.parse("2026-12-31")));

            verify(identity, never()).setAccessUntil(any(), any());
            assertThat(r.user().accessUntil()).isNull();
        }

        @Test
        @DisplayName("Donner le rôle sans date est refusé avant d'écrire ; avec une date, elle est posée")
        void donnerLeRole() {
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            assertThatThrownBy(() -> userService.update(USER_ID,
                    new UserDto.UpdateRequest(Set.of("external_auditor"), null, null)))
                    .isInstanceOf(ExternalAccessDeadlineException.class);
            verifyNoInteractions(identity);

            given(userRepository.save(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));
            UserDto.Response r = userService.update(USER_ID, new UserDto.UpdateRequest(Set.of("external_auditor"),
                    null, LocalDate.parse("2026-12-31")));
            verify(identity).setRoles("kc-user-abc", Set.of("external_auditor"));
            verify(identity).setAccessUntil("kc-user-abc", finDuMois);
            assertThat(r.accessUntil()).isEqualTo(finDuMois);
        }

        @Test
        @DisplayName("Sans nouvelle date, l'échéance en place est gardée ; retirer le rôle l'efface")
        void garderPuisEffacer() {
            sampleUser.setRoles(Set.of("external_auditor"));
            sampleUser.setAccessUntil(finDuMois);
            given(userRepository.findById(USER_ID)).willReturn(Optional.of(sampleUser));
            given(userRepository.save(any(AppUser.class))).willAnswer(inv -> inv.getArgument(0));

            userService.update(USER_ID, new UserDto.UpdateRequest(null, null, null));
            verifyNoInteractions(identity);

            UserDto.Response r = userService.update(USER_ID, new UserDto.UpdateRequest(Set.of("auditor"), null, null));
            verify(identity).setAccessUntil("kc-user-abc", null);
            assertThat(r.accessUntil()).isNull();
        }
    }
}
