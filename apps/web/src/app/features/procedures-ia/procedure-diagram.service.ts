import { Injectable } from '@angular/core';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';

import { diagramInput } from './procedure-document';
import { DiagramKind, svgFor } from './procedure-svg';
import { ProcedureView } from './procedures-ia.types';

/**
 * Les schémas du document, prêts à être insérés dans la page.
 *
 * <p>Le nettoyeur d'Angular supprimerait le SVG : on le contourne, et c'est
 * permis ici seulement parce que {@link svgFor} échappe TOUT texte venu du
 * document (de l'IA comme d'une saisie) avant de l'écrire. Aucun autre appelant
 * ne doit contourner le nettoyeur avec un texte qui n'est pas passé par là.
 */
@Injectable({ providedIn: 'root' })
export class ProcedureDiagramService {

  constructor(private readonly sanitizer: DomSanitizer) {}

  svg(kind: DiagramKind, view: ProcedureView): string {
    return svgFor(kind, diagramInput(view));
  }

  /** Le schéma à lier par `[innerHTML]`, à la largeur de son cadre. */
  safe(kind: DiagramKind, view: ProcedureView): SafeHtml {
    const svg = this.svg(kind, view).replace('<svg ', '<svg style="max-width:100%;height:auto" ');
    return this.sanitizer.bypassSecurityTrustHtml(svg);
  }
}
