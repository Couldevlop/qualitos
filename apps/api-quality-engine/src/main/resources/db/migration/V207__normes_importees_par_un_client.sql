-- Une norme importée par un client (ADR 0182) est un référentiel qui lui appartient
-- (owner_tenant_id, V108), né d'un classeur et non d'un document de la GED.
--
-- imported_by / imported_at : qui a attesté, à l'import, que l'organisation a le droit
-- d'utiliser ce texte, et quand. NULL pour tout ce qui n'est pas une norme importée.
ALTER TABLE standards ADD COLUMN imported_by UUID;
ALTER TABLE standards ADD COLUMN imported_at TIMESTAMP WITH TIME ZONE;

-- Le texte de ce référentiel peut-il être envoyé à l'IA ? TRUE par défaut : les normes
-- livrées et les procédures internes gardent le comportement qu'elles avaient. L'import
-- pose FALSE, sauf attestation contraire.
ALTER TABLE standards ADD COLUMN ai_text_allowed BOOLEAN NOT NULL DEFAULT TRUE;
