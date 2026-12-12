import { Component, OnInit } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MatSnackBar } from '@angular/material/snack-bar';
import { finalize } from 'rxjs/operators';

import { safeErrorMessage } from '../../../../core/http/error-message';
import { ASSIGNABLE_ROLES, InviteResponse, TenantUser } from '../../admin.types';
import { TenantTeamService } from '../../tenant-team.service';

/**
 * Équipe & habilitations du tenant (§16).
 *
 * L'administrateur du tenant compose ici son équipe : qui a accès, avec quels
 * rôles. Jusqu'à cet écran, la table des utilisateurs n'était pilotable que par
 * appel HTTP — et l'API elle-même était fermée à l'administrateur de tenant.
 *
 * L'autorisation réelle reste au serveur : cet écran ne fait que rendre visible
 * ce que l'API accepte déjà, et n'affiche jamais `super_admin`, qui appartient à
 * l'éditeur de la plateforme.
 */
@Component({
  selector: 'qos-tenant-team',
  templateUrl: './tenant-team.component.html',
  styleUrls: ['./tenant-team.component.scss'],
  standalone: false
})
export class TenantTeamComponent implements OnInit {

  readonly assignableRoles = ASSIGNABLE_ROLES;
  readonly columns = ['email', 'roles', 'status', 'actions'];

  members: TenantUser[] = [];
  loading = false;
  /** Identifiant du membre dont une modification est en vol (désactive sa ligne). */
  pendingUserId: string | null = null;
  search = '';

  /** Le panneau d'invitation est ouvert. */
  inviting = false;
  sending = false;
  /** Le dernier membre invité : ses identifiants, à transmettre une fois. */
  invited: InviteResponse | null = null;
  /** Les rôles cochés dans le panneau d'invitation ; « Utilisateur » d'office. */
  inviteRoles = new Set<string>(['user']);

  readonly inviteForm = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    firstName: ['', Validators.maxLength(100)],
    lastName: ['', Validators.maxLength(100)],
    /** Dernier jour d'accès d'un auditeur externe (ADR 0159). */
    accessEndsOn: ['']
  });

  /** Le rôle dont l'accès est borné dans le temps (ADR 0159). */
  readonly externalAuditor = 'external_auditor';
  /** Le membre à qui l'on donne le rôle d'auditeur externe : sa date de fin est attendue. */
  awaitingEndFor: string | null = null;

  constructor(
    private readonly service: TenantTeamService,
    private readonly snack: MatSnackBar,
    private readonly fb: FormBuilder
  ) {}

  ngOnInit(): void {
    this.reload();
  }

  reload(): void {
    this.loading = true;
    this.service.list().subscribe({
      next: page => {
        this.members = page.content;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.snack.open(
          $localize`:@@admin.team.load-failed:Impossible de charger l'équipe.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }

  onSearch(event: Event): void {
    this.search = (event.target as HTMLInputElement).value;
  }

  /** Filtre local : la liste d'une organisation tient dans une page. */
  get visibleMembers(): TenantUser[] {
    const needle = this.search.trim().toLowerCase();
    if (!needle) {
      return this.members;
    }
    return this.members.filter(m =>
      m.email.toLowerCase().includes(needle)
      || m.roles.some(r => r.toLowerCase().includes(needle)));
  }

  hasRole(member: TenantUser, role: string): boolean {
    return member.roles.includes(role);
  }

  /**
   * Ajoute ou retire un rôle. L'API attend l'ensemble complet : on recompose la
   * liste plutôt que d'envoyer un écart, et l'on refuse de laisser un membre sans
   * aucun rôle — un compte sans rôle est un compte qui ouvre une session pour
   * rencontrer un refus à chaque écran.
   */
  toggleRole(member: TenantUser, role: string): void {
    // Un auditeur externe a une date de fin : elle est demandée avant de donner le rôle.
    if (role === this.externalAuditor && !this.hasRole(member, role) && !member.accessUntil) {
      this.awaitingEndFor = member.id;
      return;
    }
    const roles = this.hasRole(member, role)
      ? member.roles.filter(r => r !== role)
      : [...member.roles, role];
    if (roles.length === 0) {
      this.snack.open(
        $localize`:@@admin.team.needs-a-role:Un membre doit conserver au moins un rôle.`,
        $localize`:@@common.ok:OK`, { duration: 4000 });
      return;
    }
    this.apply(member, roles, member.active);
  }

  setActive(member: TenantUser, active: boolean): void {
    this.apply(member, member.roles, active);
  }

  /**
   * Le dernier jour d'accès d'un auditeur externe (AAAA-MM-JJ) : l'échéance
   * est le lendemain à 00:00 UTC, l'accès valant toute la journée indiquée.
   */
  accessEndsOnOf(member: TenantUser): string {
    if (!member.accessUntil) {
      return '';
    }
    return new Date(Date.parse(member.accessUntil) - 86_400_000).toISOString().slice(0, 10);
  }

  /** Fixe la date de fin ; donne le rôle d'auditeur externe s'il était en attente de cette date. */
  setAccessEnd(member: TenantUser, event: Event): void {
    const endsOn = (event.target as HTMLInputElement).value;
    if (!endsOn) {
      return;
    }
    const roles = this.hasRole(member, this.externalAuditor)
      ? member.roles
      : [...member.roles, this.externalAuditor];
    this.awaitingEndFor = null;
    this.apply(member, roles, member.active, endsOn);
  }

  private apply(member: TenantUser, roles: string[], active: boolean, accessEndsOn?: string): void {
    this.pendingUserId = member.id;
    const appel = accessEndsOn
      ? this.service.setRoles(member.id, roles, active, accessEndsOn)
      : this.service.setRoles(member.id, roles, active);
    appel.subscribe({
      next: updated => {
        this.members = this.members.map(m => (m.id === updated.id ? updated : m));
        this.pendingUserId = null;
        this.snack.open(
          $localize`:@@admin.team.saved:Habilitations mises à jour.`,
          $localize`:@@common.ok:OK`, { duration: 2500 });
      },
      error: err => {
        this.pendingUserId = null;
        this.snack.open(
          safeErrorMessage(err, $localize`:@@admin.team.save-failed:Modification refusée.`),
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }

  // ---------- invitation (ADR 0079) ----------

  openInvite(): void {
    this.inviting = true;
    this.invited = null;
    this.inviteForm.reset();
    this.inviteRoles = new Set(['user']);
  }

  toggleInviteRole(role: string): void {
    const roles = new Set(this.inviteRoles);
    if (roles.has(role)) {
      roles.delete(role);
    } else {
      roles.add(role);
    }
    this.inviteRoles = roles;
  }

  /**
   * Crée le compte du membre dans l'organisation : il apparaît dans la liste,
   * et ses identifiants s'affichent une fois.
   */
  sendInvite(): void {
    const v = this.inviteForm.getRawValue();
    const externe = this.inviteRoles.has(this.externalAuditor);
    if (this.inviteForm.invalid || this.inviteRoles.size === 0 || this.sending || (externe && !v.accessEndsOn)) {
      this.inviteForm.markAllAsTouched();
      return;
    }
    this.sending = true;
    this.service.invite({
      email: v.email.trim(), firstName: v.firstName.trim() || null, lastName: v.lastName.trim() || null,
      roles: [...this.inviteRoles],
      ...(externe ? { accessEndsOn: v.accessEndsOn } : {})
    }).pipe(finalize(() => this.sending = false)).subscribe({
      next: r => {
        this.invited = r;
        this.inviting = false;
        this.members = [r.user, ...this.members];
      },
      error: err => this.snack.open(
        safeErrorMessage(err, $localize`:@@admin.team.invite-failed:L'invitation a échoué.`),
        $localize`:@@common.ok:OK`, { duration: 5000 })
    });
  }

  /** Libellé lisible d'un rôle technique. */
  roleLabel(role: string): string {
    return this.roleLabels[role] ?? role;
  }

  private readonly roleLabels: Record<string, string> = {
    admin_tenant: $localize`:@@role.admin-tenant:Administrateur du tenant`,
    quality_director: $localize`:@@role.quality-director:Directeur qualité`,
    quality_manager: $localize`:@@role.quality-manager:Manager qualité`,
    auditor: $localize`:@@role.auditor:Auditeur`,
    user: $localize`:@@role.user:Utilisateur`,
    external_auditor: $localize`:@@role.external-auditor:Auditeur externe`,
    super_admin: $localize`:@@role.super-admin:Super administrateur`
  };
}
