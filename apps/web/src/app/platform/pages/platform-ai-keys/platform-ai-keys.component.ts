import { Component } from '@angular/core';

/**
 * « Clés d'IA » de la console de l'éditeur (ADR 0169) : la clé de la plateforme
 * pour chaque fournisseur externe. L'écran des clés est celui de la console du
 * client ; seule la portée change, et le serveur garde chacune par son rôle.
 */
@Component({
  selector: 'qos-platform-ai-keys',
  templateUrl: './platform-ai-keys.component.html',
  styleUrls: ['./platform-ai-keys.component.scss'],
  standalone: false
})
export class PlatformAiKeysComponent {}
