import { Directive, ElementRef, EventEmitter, HostListener, Input, OnChanges, Output } from '@angular/core';

/**
 * Rend un texte du document modifiable en cliquant dessus, comme la maquette.
 *
 * <p>Le texte est posé par `textContent` — jamais par `innerHTML` — et sans
 * liaison d'interpolation Angular : une interpolation dans un élément
 * `contenteditable` se battrait avec la saisie de l'utilisateur. La valeur
 * modifiée ne sort qu'à la perte du focus, et seulement si elle a changé.
 */
@Directive({
  selector: '[qosProcEditable]',
  standalone: false,
  host: { 'contenteditable': 'true', 'spellcheck': 'true' }
})
export class ProcEditableDirective implements OnChanges {

  @Input('qosProcEditable') value: string | null | undefined = '';

  @Output() readonly edited = new EventEmitter<string>();

  private original = '';

  constructor(private readonly el: ElementRef<HTMLElement>) {}

  ngOnChanges(): void {
    this.original = this.value ?? '';
    this.el.nativeElement.textContent = this.original;
  }

  @HostListener('blur')
  onBlur(): void {
    const text = (this.el.nativeElement.textContent ?? '').trim();
    if (text === this.original.trim()) {
      return;
    }
    this.original = text;
    this.edited.emit(text);
  }
}
