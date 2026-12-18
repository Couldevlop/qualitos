import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ProcEditableDirective } from './procedure-editable.directive';

@Component({
  template: '<p [qosProcEditable]="value" (edited)="got.push($event)"></p>',
  standalone: false
})
class HostComponent {
  value = '<i>texte</i>';
  got: string[] = [];
}

describe('ProcEditableDirective', () => {
  let fixture: ComponentFixture<HostComponent>;
  let p: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ declarations: [HostComponent, ProcEditableDirective] });
    fixture = TestBed.createComponent(HostComponent);
    fixture.detectChanges();
    p = fixture.nativeElement.querySelector('p');
  });

  it('pose le texte en texte, jamais en HTML, et rend l’élément modifiable', () => {
    expect(p.textContent).toBe('<i>texte</i>');
    expect(p.querySelector('i')).toBeNull();
    expect(p.getAttribute('contenteditable')).toBe('true');
  });

  it('n’émet qu’à la sortie du champ, et seulement si le texte a changé', () => {
    p.dispatchEvent(new Event('blur'));
    expect(fixture.componentInstance.got).toEqual([]);
    p.textContent = '  nouveau  ';
    p.dispatchEvent(new Event('blur'));
    expect(fixture.componentInstance.got).toEqual(['nouveau']);
    p.dispatchEvent(new Event('blur'));
    expect(fixture.componentInstance.got).toEqual(['nouveau']);
  });

  it('reprend la valeur reçue', () => {
    fixture.componentInstance.value = 'autre';
    fixture.detectChanges();
    expect(p.textContent).toBe('autre');
    fixture.componentInstance.value = null as unknown as string;
    fixture.detectChanges();
    expect(p.textContent).toBe('');
  });
});
