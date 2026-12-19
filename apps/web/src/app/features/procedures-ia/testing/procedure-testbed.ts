import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { Provider } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { NEVER, of } from 'rxjs';

import { AuthService } from '../../../core/auth/auth.service';
import { ProceduresIaModule } from '../procedures-ia.module';
import { ProceduresIaService } from '../procedures-ia.service';
import { options } from './procedure-fixture';

export type ServiceSpy = jasmine.SpyObj<ProceduresIaService>;
export type AuthSpy = jasmine.SpyObj<AuthService>;

const METHODS: (keyof ProceduresIaService)[] = [
  'options', 'list', 'get', 'generate', 'startGeneration', 'generation', 'draftWithAi', 'updateContent',
  'aiEditSection', 'addSection', 'validate',
  'requestModification', 'updateSignatories', 'requestSignatures', 'sign', 'export', 'publish', 'documentProcesses'
];

/** Le service simulé : les listes répondent, le reste n'aboutit jamais tant qu'un test ne le règle pas. */
export function serviceSpy(): ServiceSpy {
  const svc = jasmine.createSpyObj<ProceduresIaService>('ProceduresIaService', METHODS);
  METHODS.forEach(m => (svc[m] as jasmine.Spy).and.returnValue(NEVER));
  svc.options.and.returnValue(of(options()));
  return svc;
}

export function authSpy(userId = 'acc-pilot'): AuthSpy {
  const auth = jasmine.createSpyObj<AuthService>('AuthService', ['snapshot', 'stepUp', 'user', 'hasAnyRole']);
  auth.snapshot.and.returnValue({ userId, tenantId: 't', displayName: 'Paule Pilote', roles: [] });
  auth.stepUp.and.returnValue(true);
  auth.user.and.returnValue(of(null));
  auth.hasAnyRole.and.returnValue(false);
  return auth;
}

/** Le module réel de l'écran, ses dépendances externes simulées. */
export function configureProcedureTestBed(svc: ServiceSpy, auth: AuthSpy, extra: Provider[] = []): void {
  TestBed.configureTestingModule({
    imports: [ProceduresIaModule, NoopAnimationsModule],
    providers: [
      provideRouter([]),
      provideHttpClient(),
      provideHttpClientTesting(),
      { provide: ProceduresIaService, useValue: svc },
      { provide: AuthService, useValue: auth },
      { provide: MatDialogRef, useValue: jasmine.createSpyObj('MatDialogRef', ['close']) },
      ...extra
    ]
  });
}
