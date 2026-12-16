package com.openlab.qualitos.footprint;

import java.util.List;
import java.util.Objects;

/**
 * Les lignes d'une table qui appartiennent au client.
 *
 * <p>{@link #predicate()} est une condition SQL sur l'alias {@link #ALIAS},
 * dont chacun des {@link #parameterCount()} marqueurs {@code ?} reçoit
 * l'identifiant du client sous forme de texte. Les noms y sont entre guillemets
 * et viennent du catalogue, filtrés par {@link Catalog#requireIdentifier} :
 * aucune donnée n'y est jamais concaténée.
 *
 * @param reach     comment la table se rattache au client
 * @param retained  exportée mais pas effacée par le plan générique
 * @param preNulls  clés étrangères à remettre à NULL avant l'effacement, pour
 *                  qu'un renvoi en RESTRICT ou un cycle ne bloque pas la
 *                  suppression
 */
public record TableScope(String table, Reach reach, String predicate, int parameterCount,
                         boolean retained, List<Catalog.ForeignKey> preNulls, List<CascadeGuard> guards) {

    /** L'alias sous lequel {@link #predicate()} désigne la table. */
    public static final String ALIAS = "f0";

    public TableScope {
        Catalog.requireIdentifier(table);
        Objects.requireNonNull(reach, "reach");
        Objects.requireNonNull(predicate, "predicate");
        preNulls = List.copyOf(preNulls);
        guards = List.copyOf(guards);
    }

    /**
     * Vérification faite juste avant d'effacer la table : aucune ligne HORS de
     * l'empreinte du client ne doit encore désigner une de ses lignes par une
     * clé à effet ({@code CASCADE}, {@code SET NULL}, {@code SET DEFAULT}).
     * Les lignes du client qui la désignaient sont déjà effacées (les enfants
     * passent avant) ; s'il en reste, ce sont celles d'un autre client ou de la
     * plateforme, que la cascade effacerait ou modifierait. {@link #sql()}
     * compte ces lignes ; le compte doit être nul, sinon l'effacement s'arrête.
     */
    public record CascadeGuard(String foreignKey, String child, String sql, int parameterCount) {
        public CascadeGuard {
            Objects.requireNonNull(foreignKey, "foreignKey");
            Catalog.requireIdentifier(child);
            Objects.requireNonNull(sql, "sql");
        }
    }

    /** Comment une table se rattache au client. */
    public enum Reach {
        /** Elle porte {@code tenant_id}. */
        TENANT_COLUMN,
        /** Elle est partagée, et une colonne désigne le client propriétaire. */
        OWNER_COLUMN,
        /** Elle n'a pas de colonne client : ses lignes suivent leur parent. */
        PARENT
    }

    /** Les lignes du client, chacune en un objet JSON (texte). */
    public String selectJsonSql() {
        return "SELECT row_to_json(" + ALIAS + ")::text FROM \"" + table + "\" " + ALIAS
                + " WHERE " + predicate + " ORDER BY 1";
    }

    /** Le nombre de lignes du client. */
    public String countSql() {
        return "SELECT count(*) FROM \"" + table + "\" " + ALIAS + " WHERE " + predicate;
    }

    /** L'effacement des lignes du client. */
    public String deleteSql() {
        return "DELETE FROM \"" + table + "\" " + ALIAS + " WHERE " + predicate;
    }

    /** La remise à NULL d'une clé étrangère de la table, sur les lignes du client. */
    public String preNullSql(Catalog.ForeignKey fk) {
        StringBuilder set = new StringBuilder();
        for (String column : fk.childColumns()) {
            if (!set.isEmpty()) {
                set.append(", ");
            }
            set.append('"').append(column).append("\" = NULL");
        }
        return "UPDATE \"" + table + "\" " + ALIAS + " SET " + set + " WHERE " + predicate;
    }
}
