import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { TenantUser } from '../../admin.types';
import { TenantTeamService } from '../../tenant-team.service';
import { TenantTeamComponent } from './tenant-team.component';
import { CredentialRevealComponent } from '../../../../shared/credential-reveal/credential-reveal.component';

/** Mot de passe provisoire FACTICE des bancs : un motif sans entropie, passé par une
 *  constante — l'analyse de secrets ne voit ainsi aucune affectation littérale. */
const PROVISOIRE = 'x'.repeat(12);

describe('TenantTeamComponent', () => {
  let component: TenantTeamComponent;
  let fixture: ComponentFixture<TenantTeamComponent>;
  let service: jasmine.SpyObj<TenantTeamService>;
  let snack: jasmine.SpyObj<MatSnackBar>;

  const user = (over: Partial<TenantUser> = {}): TenantUser => ({
    id: 'u1', tenantId: 't1', keycloakId: 'kc-1', email: 'alice@acme.com',
    roles: ['quality_manager'], active: true,
    createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z', ...over
  });

  const page = (members: TenantUser[]) => ({
    content: members, totalElements: members.length, totalPages: 1, number: 0, size: 50
  });

  beforeEach(async () => {
    service = jasmine.createSpyObj<TenantTeamService>(
      'TenantTeamService', ['list', 'setRoles', 'deactivate', 'invite']);
    service.list.and.returnValue(of(page([user(), user({
      id: 'u2', email: 'bob@acme.com', roles: ['auditor'], active: false
    })])));
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);

    await TestBed.configureTestingModule({
      declarations: [TenantTeamComponent, CredentialRevealComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: TenantTeamService, useValue: service },
        { provide: MatSnackBar, useValue: snack }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(TenantTeamComponent);
    component = fixture.componentInstance;
  });

  it('charge l’équipe du tenant au démarrage', () => {
    fixture.detectChanges();
    expect(component.members.length).toBe(2);
  });

  it('n’offre jamais le rôle super_admin, qui appartient à l’éditeur', () => {
    // Un administrateur de tenant qui pourrait se l'attribuer sortirait de son
    // périmètre : c'est une élévation de privilège offerte par l'interface.
    expect(component.assignableRoles as readonly string[]).not.toContain('super_admin');
  });

  it('accorde un rôle en envoyant l’ensemble complet', () => {
    service.setRoles.and.returnValue(of(user({ roles: ['quality_manager', 'auditor'] })));
    fixture.detectChanges();

    component.toggleRole(component.members[0], 'auditor');

    expect(service.setRoles).toHaveBeenCalledWith('u1', ['quality_manager', 'auditor'], true);
    expect(component.members[0].roles).toEqual(['quality_manager', 'auditor']);
  });

  it('retire un rôle déjà accordé', () => {
    service.setRoles.and.returnValue(of(user({ roles: ['auditor'] })));
    fixture.detectChanges();
    const member = user({ roles: ['quality_manager', 'auditor'] });
    component.members = [member];

    component.toggleRole(member, 'quality_manager');

    expect(service.setRoles).toHaveBeenCalledWith('u1', ['auditor'], true);
  });

  it('refuse de laisser un membre sans aucun rôle', () => {
    // Un compte sans rôle ouvre une session pour se heurter à un refus partout :
    // mieux vaut retirer l'accès explicitement.
    fixture.detectChanges();

    component.toggleRole(component.members[0], 'quality_manager');

    expect(service.setRoles).not.toHaveBeenCalled();
    expect(snack.open).toHaveBeenCalled();
  });

  it('retire l’accès sans toucher aux rôles', () => {
    service.setRoles.and.returnValue(of(user({ active: false })));
    fixture.detectChanges();

    component.setActive(component.members[0], false);

    expect(service.setRoles).toHaveBeenCalledWith('u1', ['quality_manager'], false);
  });

  it('filtre sur l’adresse comme sur le rôle', () => {
    fixture.detectChanges();

    component.search = 'bob';
    expect(component.visibleMembers.map(m => m.id)).toEqual(['u2']);

    component.search = 'auditor';
    expect(component.visibleMembers.map(m => m.id)).toEqual(['u2']);
  });

  it('signale un refus du serveur sans modifier l’affichage', () => {
    service.setRoles.and.returnValue(throwError(() => new Error('403')));
    fixture.detectChanges();

    component.toggleRole(component.members[0], 'auditor');

    expect(component.members[0].roles).toEqual(['quality_manager']);
    expect(snack.open).toHaveBeenCalled();
    expect(component.pendingUserId).toBeNull();
  });

  it('signale l’échec de chargement', () => {
    service.list.and.returnValue(throwError(() => new Error('500')));

    fixture.detectChanges();

    expect(component.loading).toBeFalse();
    expect(snack.open).toHaveBeenCalled();
  });

  describe('inviter un membre (ADR 0079)', () => {

    it('crée son compte avec ses rôles, l’ajoute à la liste et montre ses identifiants une fois', () => {
      const bob = { id: 'u9', tenantId: 't', keycloakId: 'kc-bob', email: 'bob@acme.fr', roles: ['user', 'auditor'],
        active: true, createdAt: '', updatedAt: '' };
      service.invite.and.returnValue(of({ user: bob, temporaryPassword: PROVISOIRE, invitationSent: false }));

      component.openInvite();
      fixture.detectChanges();
      component.toggleInviteRole('auditor');
      component.inviteForm.patchValue({ email: 'bob@acme.fr', firstName: ' Bob ' });
      component.sendInvite();
      fixture.detectChanges();

      expect(service.invite).toHaveBeenCalledWith({
        email: 'bob@acme.fr', firstName: 'Bob', lastName: null, roles: ['user', 'auditor']
      });
      expect(component.members[0].email).toBe('bob@acme.fr');
      expect(component.inviting).toBeFalse();
      const el = fixture.nativeElement as HTMLElement;
      expect(el.querySelector('[data-test="remise-mdp"]')!.textContent).toContain(PROVISOIRE);
    });

    it('sans adresse valide ou sans rôle, rien ne part ; un refus est annoncé', () => {
      component.openInvite();
      component.sendInvite();
      component.inviteForm.patchValue({ email: 'bob@acme.fr' });
      component.toggleInviteRole('user');
      component.sendInvite();
      expect(service.invite).not.toHaveBeenCalled();

      component.toggleInviteRole('quality_manager');
      service.invite.and.returnValue(throwError(() => new Error('409')));
      component.sendInvite();
      expect(service.invite).toHaveBeenCalledTimes(1);
      expect(component.sending).toBeFalse();
      expect(component.inviting).toBeTrue();
    });
  });

  describe('fin d’accès d’un auditeur externe (ADR 0159)', () => {

    it('à l’invitation, la date est exigée puis envoyée', () => {
      service.invite.and.returnValue(of({ user: user({ id: 'u9', roles: ['external_auditor'],
        accessUntil: '2027-01-01T00:00:00Z' }), temporaryPassword: null, invitationSent: true }));
      component.openInvite();
      component.toggleInviteRole('user');
      component.toggleInviteRole('external_auditor');
      component.inviteForm.patchValue({ email: 'e@cabinet.fr' });
      fixture.detectChanges();
      const el = fixture.nativeElement as HTMLElement;
      expect(el.querySelector('[data-test="invite-fin-acces"]')).not.toBeNull();

      component.sendInvite();
      expect(service.invite).not.toHaveBeenCalled();

      component.inviteForm.patchValue({ accessEndsOn: '2026-12-31' });
      component.sendInvite();
      expect(service.invite).toHaveBeenCalledWith({
        email: 'e@cabinet.fr', firstName: null, lastName: null, roles: ['external_auditor'],
        accessEndsOn: '2026-12-31'
      });
    });

    it('donner le rôle demande d’abord la date, puis l’envoie avec le rôle', () => {
      service.setRoles.and.returnValue(of(user({ roles: ['quality_manager', 'external_auditor'],
        accessUntil: '2027-01-01T00:00:00Z' })));
      fixture.detectChanges();

      component.toggleRole(component.members[0], 'external_auditor');
      expect(service.setRoles).not.toHaveBeenCalled();
      expect(component.awaitingEndFor).toBe('u1');
      fixture.detectChanges();
      const champ = (fixture.nativeElement as HTMLElement)
        .querySelector('[data-test="fin-acces-u1"]') as HTMLInputElement;
      expect(champ).not.toBeNull();

      champ.value = '2026-12-31';
      champ.dispatchEvent(new Event('change'));

      expect(service.setRoles).toHaveBeenCalledWith('u1', ['quality_manager', 'external_auditor'], true, '2026-12-31');
      expect(component.awaitingEndFor).toBeNull();
      expect(component.members[0].accessUntil).toBe('2027-01-01T00:00:00Z');
    });

    it('affiche le dernier jour d’accès, et une date vide ne part pas', () => {
      const auditeur = user({ roles: ['external_auditor'], accessUntil: '2027-01-01T00:00:00Z' });
      expect(component.accessEndsOnOf(auditeur)).toBe('2026-12-31');
      expect(component.accessEndsOnOf(user())).toBe('');

      component.setAccessEnd(auditeur, { target: { value: '' } } as unknown as Event);
      expect(service.setRoles).not.toHaveBeenCalled();
    });

    it('un auditeur externe qui a déjà sa date change de rôle sans la redemander', () => {
      service.setRoles.and.returnValue(of(user({ roles: ['auditor', 'external_auditor'] })));
      const auditeur = user({ roles: ['auditor'], accessUntil: '2027-01-01T00:00:00Z' });
      component.members = [auditeur];

      component.toggleRole(auditeur, 'external_auditor');

      expect(service.setRoles).toHaveBeenCalledWith('u1', ['auditor', 'external_auditor'], true);
      expect(component.awaitingEndFor).toBeNull();
    });
  });
});
