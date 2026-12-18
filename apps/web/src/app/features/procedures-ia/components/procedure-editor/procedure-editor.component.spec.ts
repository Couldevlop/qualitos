import { HttpHeaders, HttpResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subject, of, throwError } from 'rxjs';

import { ProcedureContentUpdate, ProcedureView } from '../../procedures-ia.types';
import { options, view } from '../../testing/procedure-fixture';
import { ServiceSpy, authSpy, configureProcedureTestBed, serviceSpy } from '../../testing/procedure-testbed';
import {
  ProcedureEditorComponent,
  exportFilename,
  formatDateTime,
  formatDay,
  mailtoHref
} from './procedure-editor.component';

describe('ProcedureEditorComponent', () => {
  let svc: ServiceSpy;
  let fixture: ComponentFixture<ProcedureEditorComponent>;
  let comp: ProcedureEditorComponent;
  let snack: jasmine.Spy;
  let undo$: Subject<void>;
  let emitted: ProcedureView[];

  function setup(v: ProcedureView = view()): void {
    configureProcedureTestBed(svc, authSpy());
    fixture = TestBed.createComponent(ProcedureEditorComponent);
    comp = fixture.componentInstance;
    undo$ = new Subject<void>();
    snack = spyOn(TestBed.inject(MatSnackBar), 'open').and.returnValue(
      { onAction: () => undo$ } as unknown as ReturnType<MatSnackBar['open']>);
    emitted = [];
    comp.viewChange.subscribe(x => emitted.push(x));
    fixture.componentRef.setInput('view', v);
    fixture.componentRef.setInput('options', options());
    fixture.detectChanges();
  }

  function el(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  function lastBody(): ProcedureContentUpdate {
    return svc.updateContent.calls.mostRecent().args[1];
  }

  beforeEach(() => {
    svc = serviceSpy();
    spyOn(HTMLAnchorElement.prototype, 'click');
  });

  it('rend le cartouche, les sections numérotées et la méta-ligne', () => {
    setup();
    expect(el().querySelector('.ph .pt b')?.textContent).toBe('Maîtrise des non-conformités');
    const titles = Array.from(el().querySelectorAll('.dh h3')).map(h => h.textContent?.trim());
    expect(titles[0]).toBe('1. Objet');
    expect(titles[8]).toBe('9. Approbation');
    expect(comp.metaLine).toBe('Version 0.1 · Brouillon · empreinte SHA-256 abcdef0123456789 · les textes du document sont modifiables en cliquant dessus');
    expect(comp.journalTitle).toBe('Journal d’audit (1)');
    expect(el().textContent).toContain('Valider le brouillon');
    expect(el().textContent).not.toContain('Valider et créer le processus');
  });

  it('calcule la criticité sans la rendre modifiable', () => {
    setup();
    const crit = el().querySelector('.crit.c3');
    expect(crit?.textContent).toBe('15');
    expect(crit?.closest('td')?.getAttribute('contenteditable')).toBeNull();
  });

  it('dessine les trois schémas', () => {
    setup();
    expect(el().querySelectorAll('.dg svg').length).toBe(3);
    expect(comp.decisionText(comp.doc.sections[5], 1)).toBe('Décision : en cas de réponse négative, retour à l’étape 1.');
  });

  it('montre les sources, et ne fait un lien que d’une adresse web', () => {
    setup();
    const links = Array.from(el().querySelectorAll('.procia-sources a')) as HTMLAnchorElement[];
    expect(links.length).toBe(1);
    expect(links[0].getAttribute('href')).toBe('https://example.test/page');
    expect(links[0].getAttribute('rel')).toBe('noopener noreferrer nofollow');
    expect(links[0].getAttribute('target')).toBe('_blank');
    expect(el().textContent).toContain('javascript:alert(1)');
    expect(el().textContent).toContain('Notes de l’IA à l’attention du relecteur');
    expect(comp.sourceKindLabel('NORME')).toBe('Norme');
    expect(comp.sourceKindLabel('GED')).toBe('GED');
  });

  it('enregistre un texte modifié avec la procédure entière', () => {
    svc.updateContent.and.returnValue(of(view({ status: 'BROUILLON', version: '0.1' })));
    setup();
    comp.editPara(comp.doc.sections[0], 1, 'Autre.');
    expect(svc.updateContent).toHaveBeenCalledTimes(1);
    expect(lastBody().motif).toBe('texte modifié');
    expect(lastBody().lockVersion).toBe(0);
    expect(lastBody().sections[0].paras).toEqual(['Premier paragraphe.', 'Autre.']);
    expect(emitted.length).toBe(1);
  });

  it('met les envois en file et garde la saisie suivante', () => {
    const first = new Subject<ProcedureView>();
    const second = new Subject<ProcedureView>();
    svc.updateContent.and.returnValues(first, second);
    setup();
    comp.editHeader('titre', 'Titre A');
    comp.editItem(comp.doc.sections[1], 0, 'ISO 14001');
    expect(svc.updateContent).toHaveBeenCalledTimes(1);
    expect(comp.saving).toBeTrue();
    expect(lastBody().lockVersion).toBe(0);
    first.next(view({ titre: 'Titre A', status: 'BROUILLON', lockVersion: 1 }));
    first.complete();
    expect(svc.updateContent).toHaveBeenCalledTimes(2);
    // L'envoi en file part avec la version que le précédent a rendue : pas de 409 contre soi-même.
    expect(lastBody().lockVersion).toBe(1);
    expect(lastBody().titre).toBe('Titre A');
    expect(lastBody().sections[1].items).toEqual(['ISO 14001']);
    expect(comp.doc.sections[1].items).toEqual(['ISO 14001']);
    second.next(view({ titre: 'Titre A', version: '0.1', contentHash: 'ffff' }));
    second.complete();
    expect(comp.saving).toBeFalse();
    expect(comp.doc.contentHash).toBe('ffff');
  });

  it('range une cellule à sa colonne stockée, criticité déduite', () => {
    svc.updateContent.and.returnValue(of(view()));
    setup();
    const risques = comp.rendered[2];
    comp.editCell(risques, 0, 4, 'Double contrôle');
    expect(lastBody().sections[2].rows![0]).toEqual(['Écart non détecté', '5', '3', 'Double contrôle']);
  });

  it('modifie une étape et son déclencheur', () => {
    svc.updateContent.and.returnValue(of(view()));
    setup();
    const etapes = comp.doc.sections[5];
    comp.editStep(etapes, 0, 'responsable', 'Technicien');
    expect(lastBody().sections[5].steps![0].responsable).toBe('Technicien');
    // La réponse du serveur a remplacé la copie de travail : on reprend la section affichée.
    comp.editTrigger(comp.doc.sections[5], 'Réclamation');
    expect(lastBody().sections[5].declencheur).toBe('Réclamation');
    comp.editStep(comp.doc.sections[5], 9, 'activite', 'x');
    expect(svc.updateContent).toHaveBeenCalledTimes(2);
  });

  it('supprime une section, et « Annuler » la remet à sa place', () => {
    svc.updateContent.and.returnValue(of(view()));
    setup();
    const refs = comp.doc.sections[1];
    comp.deleteSection(refs);
    expect(lastBody().motif).toBe('section supprimée : Références');
    expect(lastBody().sections.map(s => s.id)).not.toContain('references');
    expect(snack.calls.mostRecent().args[0]).toBe('Section « Références » supprimée.');
    expect(snack.calls.mostRecent().args[1]).toBe('Annuler');
    undo$.next();
    expect(lastBody().motif).toBe('suppression annulée : Références');
    expect(lastBody().sections[1].id).toBe('references');
  });

  it('recharge la procédure quand un enregistrement échoue', () => {
    svc.updateContent.and.returnValue(throwError(() => ({ status: 409 })));
    svc.get.and.returnValue(of(view({ titre: 'Serveur' })));
    setup();
    comp.editHeader('code', 'X');
    expect(snack.calls.mostRecent().args[0]).toBe('État incompatible — rechargez la page.');
    expect(svc.get).toHaveBeenCalledWith('proc-1');
    expect(comp.doc.titre).toBe('Serveur');
  });

  it('valide le brouillon', () => {
    svc.validate.and.returnValue(of(view({ status: 'VALIDE' })));
    setup();
    comp.validate();
    expect(comp.doc.status).toBe('VALIDE');
    expect(snack.calls.mostRecent().args[0]).toBe('Brouillon validé. Vous pouvez demander les signatures.');
    fixture.detectChanges();
    expect(el().textContent).toContain('Aller aux signatures ↓');
  });

  it('enregistre une demande de modification et prévient le créateur', () => {
    svc.requestModification.and.returnValue(of(view({ status: 'MODIF' })));
    setup();
    comp.openPanel('modif');
    comp.submitModification();
    expect(svc.requestModification).not.toHaveBeenCalled();
    comp.modifText = '  Revoir les durées  ';
    comp.submitModification();
    expect(svc.requestModification).toHaveBeenCalledWith('proc-1', 'Revoir les durées');
    expect(HTMLAnchorElement.prototype.click).toHaveBeenCalled();
    expect(comp.panel).toBeNull();
    expect(comp.statusText).toBe('Modification demandée');
  });

  it('ajoute une section rédigée par l’IA, ou décrite', () => {
    svc.addSection.and.returnValue(of(view()));
    setup();
    comp.openPanel('add');
    expect(comp.addChoice).toBe('GLOSSAIRE');
    expect(comp.addButtonText).toBe('Générer la section avec l’IA');
    comp.submitAddSection();
    expect(svc.addSection).toHaveBeenCalledWith('proc-1',
      { optionCode: 'GLOSSAIRE', name: 'Glossaire complémentaire', description: null, useAi: true });
    expect(snack.calls.mostRecent().args[0]).toBe('Section « Glossaire complémentaire » ajoutée avant l’historique.');
    comp.openPanel('add');
    comp.addChoice = comp.otherSection;
    comp.submitAddSection();
    expect(svc.addSection.calls.mostRecent().args[1]).toEqual(
      { optionCode: null, name: 'Nouvelle section', description: null, useAi: true });
  });

  it('en modèle local, ajoute une section vide et désactive l’IA', () => {
    svc.addSection.and.returnValue(throwError(() => ({ status: 500 })));
    setup(view({ mode: 'LOCAL' }));
    expect(comp.addButtonText).toBe('Ajouter une section vide');
    const aiButtons = Array.from(el().querySelectorAll('.dh button')).filter(b => b.textContent?.includes('Modifier avec l’IA')) as HTMLButtonElement[];
    expect(aiButtons.length).toBeGreaterThan(0);
    expect(aiButtons.every(b => b.disabled)).toBeTrue();
    expect(aiButtons[0].getAttribute('title')).toBe('IA indisponible dans cette vue : modifiez directement le texte');
    comp.openPanel('add');
    comp.addChoice = comp.otherSection;
    comp.addDescription = 'Annexe';
    comp.submitAddSection();
    expect(svc.addSection.calls.mostRecent().args[1]).toEqual(
      { optionCode: null, name: 'Annexe', description: 'Annexe', useAi: false });
    expect(comp.addFailed).toBeTrue();
  });

  it('modifie une section avec l’IA', () => {
    const answer = new Subject<ProcedureView>();
    svc.aiEditSection.and.returnValue(answer);
    setup();
    const objet = comp.doc.sections[0];
    comp.toggleAiEdit(objet);
    comp.applyAiEdit();
    expect(svc.aiEditSection).not.toHaveBeenCalled();
    comp.aiEdit!.text = 'plus court';
    comp.applyAiEdit();
    expect(svc.aiEditSection).toHaveBeenCalledWith('proc-1', 'objet', 'plus court');
    expect(comp.aiApplyText).toBe('L’IA modifie…');
    answer.error({ status: 429 });
    expect(comp.aiApplyText).toBe('Réessayer');
    expect(snack.calls.mostRecent().args[0]).toBe('Trop de requêtes — réessayez dans un instant.');
    svc.aiEditSection.and.returnValue(of(view()));
    comp.applyAiEdit();
    expect(comp.aiEdit).toBeNull();
    expect(snack.calls.mostRecent().args[0]).toBe('Section modifiée.');
    comp.toggleAiEdit(objet);
    comp.toggleAiEdit(objet);
    expect(comp.aiEdit).toBeNull();
  });

  it('télécharge l’export sous le nom donné par le serveur', () => {
    spyOn(URL, 'createObjectURL').and.returnValue('blob:x');
    spyOn(URL, 'revokeObjectURL');
    svc.export.and.returnValue(of(new HttpResponse({
      body: new Blob(['x']),
      headers: new HttpHeaders({ 'Content-Disposition': 'attachment; filename="pr-qua-001.docx"' })
    })));
    setup();
    comp.exportAs('docx');
    expect(svc.export).toHaveBeenCalledWith('proc-1', 'docx');
    expect(snack.calls.mostRecent().args[0]).toBe('Export prêt : pr-qua-001.docx');
  });

  it('propose les solutions de repli quand l’export échoue', () => {
    svc.export.and.returnValue(throwError(() => ({ status: 500 })));
    setup();
    comp.exportAs('pdf');
    expect(comp.panel).toBe('fallback');
    expect(comp.fallbackTitle).toBe('L’export PDF direct n’a pas abouti : Erreur serveur — réessayez dans un instant.');
    fixture.detectChanges();
    expect(el().textContent).toContain('Solutions équivalentes');
    let solo = false;
    comp.soloChange.subscribe(x => { solo = x; });
    comp.preview();
    expect(solo).toBeTrue();
    expect(comp.panel).toBeNull();
  });

  it('après approbation, verse la procédure à la GED puis montre le lien', () => {
    setup(view({ status: 'APPROUVE', version: '1.0' }));
    const dialog = TestBed.inject(MatDialog);
    spyOn(dialog, 'open').and.returnValue({
      afterClosed: () => of(view({ status: 'APPROUVE', gedDocumentId: 'doc-9', gedDocumentCode: 'PR-QUA-001' }))
    } as unknown as ReturnType<MatDialog['open']>);
    fixture.detectChanges();
    expect(el().textContent).toContain('Valider et créer le processus');
    comp.openPublish();
    expect(snack.calls.mostRecent().args[0]).toBe('Document créé dans la GED : PR-QUA-001.');
    fixture.detectChanges();
    const link = el().querySelector('a[href="/documents/doc-9"]');
    expect(link?.textContent?.trim()).toBe('Document GED : PR-QUA-001');
  });

  it('reprend la procédure rendue par les signatures', () => {
    setup();
    comp.onServerView(view({ status: 'SIGNATURE' }));
    expect(comp.statusText).toBe('En signature');
    expect(emitted.length).toBe(1);
  });

  it('nomme les fichiers, les dates et les courriels comme la maquette', () => {
    expect(exportFilename(view(), 'pdf')).toBe('pr-qua-001-maitrise-des-non-conformites-v0.1-brouillon.pdf');
    expect(exportFilename(view({ status: 'APPROUVE', version: '1.0' }), 'docx')).toBe('pr-qua-001-maitrise-des-non-conformites-v1.0.docx');
    expect(formatDay('pas une date', 'fr-FR')).toBe('pas une date');
    expect(formatDay(null, 'fr-FR')).toBe('—');
    expect(formatDateTime('x', 'fr-FR')).toBe('x');
    expect(formatDateTime(undefined, 'fr-FR')).toBe('—');
    expect(mailtoHref('a@b.fr', 'S', 'B')).toBe('mailto:a@b.fr?subject=S&body=B');
    expect(mailtoHref('a@b.fr?cc=x@y.z', 'S', 'B')).toBe('mailto:?subject=S&body=B');
  });

  describe('presse-papiers', () => {
    let clipboard: { writeText: jasmine.Spy; write: jasmine.Spy };

    beforeEach(() => {
      clipboard = { writeText: jasmine.createSpy('writeText'), write: jasmine.createSpy('write') };
      spyOnProperty(navigator, 'clipboard', 'get').and.returnValue(clipboard as unknown as Clipboard);
    });

    it('copie le texte brut', async () => {
      clipboard.writeText.and.resolveTo();
      setup();
      await comp.copyText();
      expect(clipboard.writeText.calls.mostRecent().args[0]).toContain('1. OBJET');
      expect(snack.calls.mostRecent().args[0]).toBe('Texte du document copié.');
      clipboard.writeText.and.rejectWith(new Error('refus'));
      await comp.copyText();
      expect(snack.calls.mostRecent().args[0]).toBe('Copie impossible dans cette vue.');
    });

    it('copie pour Word en HTML, schémas compris', async () => {
      clipboard.write.and.resolveTo();
      setup();
      await comp.copyForWord();
      expect(clipboard.write).toHaveBeenCalled();
      expect(snack.calls.mostRecent().args[0]).toBe('Document copié : collez-le dans Word (Ctrl+V), tableaux et schémas inclus.');
    });

    it('ouvre l’aperçu quand la copie riche est refusée', async () => {
      clipboard.write.and.rejectWith(new Error('refus'));
      setup();
      let solo = false;
      comp.soloChange.subscribe(x => { solo = x; });
      await comp.copyForWord();
      expect(snack.calls.mostRecent().args[0]).toBe('Copie impossible (refus). L’aperçu s’ouvre : sélectionnez tout (Ctrl+A) puis copiez.');
      expect(solo).toBeTrue();
    });
  });

  it('descend jusqu’aux signatures', () => {
    const scroll = spyOn(Element.prototype, 'scrollIntoView');
    setup(view({ status: 'VALIDE' }));
    comp.goToSignatures();
    expect(scroll).toHaveBeenCalled();
  });

  it('referme un panneau', () => {
    setup();
    comp.openPanel('modif');
    expect(comp.panel).toBe('modif');
    comp.closePanel();
    expect(comp.panel).toBeNull();
  });
});
