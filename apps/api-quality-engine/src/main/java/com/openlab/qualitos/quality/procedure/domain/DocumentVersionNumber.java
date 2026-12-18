package com.openlab.qualitos.quality.procedure.domain;

/**
 * Le numéro de version du document : « majeur.mineur ».
 *
 * <p>Le premier brouillon est en 0.1. L'approbation passe à la version majeure
 * suivante (0.1 → 1.0, 1.1 → 2.0) ; une modification après approbation ouvre la
 * mineure suivante en brouillon (1.0 → 1.1), comme la maquette.
 */
final class DocumentVersionNumber {

    static final String FIRST = "0.1";

    private DocumentVersionNumber() {
    }

    static String nextMinor(String v) {
        int[] p = parse(v);
        return p[0] + "." + (p[1] + 1);
    }

    static String nextMajor(String v) {
        int[] p = parse(v);
        return (p[0] + 1) + ".0";
    }

    private static int[] parse(String v) {
        if (v == null || !v.matches("\\d{1,4}\\.\\d{1,4}")) {
            throw new ProcedureStateException("Numéro de version illisible : " + v);
        }
        String[] parts = v.split("\\.");
        return new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
    }
}
