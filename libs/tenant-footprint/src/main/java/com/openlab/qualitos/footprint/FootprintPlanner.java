package com.openlab.qualitos.footprint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Calcule l'empreinte d'un client dans une base : quelles tables, quelles
 * lignes, et dans quel ordre les effacer.
 *
 * <p><b>Quelles tables.</b> Trois rattachements, dans cet ordre de priorité :
 * <ol>
 *   <li>la table porte {@code tenant_id} : ses lignes au client ;</li>
 *   <li>la table est partagée et déclarée avec une colonne propriétaire
 *       ({@link FootprintRules#ownerColumns()}) : les seules lignes dont cette
 *       colonne désigne le client — les lignes de la plateforme (NULL) ne sont
 *       jamais touchées ;</li>
 *   <li>la table n'a pas de colonne client et désigne, par clé étrangère, une
 *       table déjà dans l'empreinte : ses lignes qui désignent une ligne du
 *       client. Le rattachement se propage par niveaux, du plus proche au plus
 *       lointain.</li>
 * </ol>
 * Une table partagée sans colonne propriétaire n'entre dans l'empreinte que par
 * le troisième cas : une permission attachée à un rôle du client est au client,
 * une permission attachée à un rôle de la plateforme ne l'est pas.
 *
 * <p><b>Dans quel ordre.</b> Une ligne ne s'efface qu'une fois effacées les
 * lignes qui la désignent : les enfants avant les parents, sans s'en remettre
 * aux {@code ON DELETE CASCADE} — une ligne emportée par cascade n'est comptée
 * nulle part, et le certificat d'effacement compte table par table. À égalité,
 * l'ordre alphabétique : deux calculs sur le même schéma rendent le même plan.
 *
 * <p>Une clé qui renvoie à sa propre table en RESTRICT, ou un cycle entre
 * tables, se dénoue en remettant d'abord la clé à NULL quand elle l'accepte.
 * Sinon le calcul échoue en nommant les tables : un effacement qui
 * échouerait au milieu de la transaction ne vaut pas mieux.
 */
public final class FootprintPlanner {

    private FootprintPlanner() {
    }

    public static Footprint plan(Catalog catalog, FootprintRules rules) {
        Map<String, Catalog.Table> tables = new TreeMap<>();
        for (Catalog.Table t : catalog.tables()) {
            if (!rules.ignored().contains(t.name())) {
                tables.put(t.name(), t);
            }
        }
        List<Catalog.ForeignKey> fks = catalog.foreignKeys().stream()
                .filter(fk -> tables.containsKey(fk.child()) && tables.containsKey(fk.parent()))
                .sorted(Comparator.comparing(Catalog.ForeignKey::child)
                        .thenComparing(Catalog.ForeignKey::parent)
                        .thenComparing(Catalog.ForeignKey::name))
                .toList();

        Map<String, Node> nodes = new TreeMap<>();
        for (Catalog.Table t : tables.values()) {
            if (t.hasTenantColumn()) {
                nodes.put(t.name(), Node.tenant(t.tenantColumnType(), rules.retained().contains(t.name())));
            } else if (rules.ownerColumns().containsKey(t.name())) {
                nodes.put(t.name(), Node.owner(rules.ownerColumns().get(t.name()),
                        rules.retained().contains(t.name())));
            }
        }
        attachDependents(tables, fks, nodes, rules);

        Map<String, TableScope> scopes = new TreeMap<>();
        for (Map.Entry<String, Node> e : nodes.entrySet()) {
            Counter params = new Counter();
            String predicate = predicate(e.getKey(), nodes, 0, params);
            scopes.put(e.getKey(), new TableScope(e.getKey(), e.getValue().reach, predicate,
                    params.value, e.getValue().retained, List.of(), List.of()));
        }
        return order(scopes, fks, catalog.foreignKeys());
    }

    // ------------------------------------------------------------ rattachement

    private static void attachDependents(Map<String, Catalog.Table> tables, List<Catalog.ForeignKey> fks,
                                         Map<String, Node> nodes, FootprintRules rules) {
        boolean grew = true;
        while (grew) {
            grew = false;
            Map<String, List<Catalog.ForeignKey>> level = new TreeMap<>();
            for (Catalog.ForeignKey fk : fks) {
                Catalog.Table child = tables.get(fk.child());
                if (child.hasTenantColumn() || nodes.containsKey(fk.child())
                        || !nodes.containsKey(fk.parent())) {
                    continue;
                }
                level.computeIfAbsent(fk.child(), k -> new ArrayList<>()).add(fk);
            }
            for (Map.Entry<String, List<Catalog.ForeignKey>> e : level.entrySet()) {
                boolean retained = rules.retained().contains(e.getKey())
                        || e.getValue().stream().allMatch(fk -> nodes.get(fk.parent()).retained);
                nodes.put(e.getKey(), Node.dependent(e.getValue(), retained));
                grew = true;
            }
        }
    }

    private static String predicate(String table, Map<String, Node> nodes, int depth, Counter params) {
        Node node = nodes.get(table);
        String alias = "f" + depth;
        return switch (node.reach) {
            case TENANT_COLUMN -> {
                params.value++;
                yield alias + ".\"tenant_id\"" + comparison(node.columnType);
            }
            case OWNER_COLUMN -> {
                params.value++;
                yield alias + ".\"" + node.ownerColumn + "\"::text = ?";
            }
            case PARENT -> {
                StringBuilder or = new StringBuilder();
                String inner = "f" + (depth + 1);
                for (Catalog.ForeignKey fk : node.parents) {
                    if (!or.isEmpty()) {
                        or.append(" OR ");
                    }
                    or.append('(').append(columns(alias, fk.childColumns())).append(" IN (SELECT ")
                            .append(columnList(inner, fk.parentColumns()))
                            .append(" FROM \"").append(fk.parent()).append("\" ").append(inner)
                            .append(" WHERE ").append(predicate(fk.parent(), nodes, depth + 1, params))
                            .append("))");
                }
                yield nodes.get(table).parents.size() == 1 ? or.toString() : "(" + or + ")";
            }
        };
    }

    /** La comparaison au client selon le type de la colonne, sur le modèle de la politique RLS. */
    static String comparison(String type) {
        if ("uuid".equals(type)) {
            return " = CAST(? AS uuid)";
        }
        if ("text".equals(type) || type.startsWith("character varying")) {
            return " = ?";
        }
        return "::text = ?";
    }

    private static String columns(String alias, List<String> columns) {
        String list = columnList(alias, columns);
        return columns.size() == 1 ? list : "(" + list + ")";
    }

    private static String columnList(String alias, List<String> columns) {
        StringBuilder out = new StringBuilder();
        for (String c : columns) {
            if (!out.isEmpty()) {
                out.append(", ");
            }
            out.append(alias).append(".\"").append(c).append('"');
        }
        return out.toString();
    }

    // ------------------------------------------------------------ ordre

    private static Footprint order(Map<String, TableScope> scopes, List<Catalog.ForeignKey> fks,
                                   List<Catalog.ForeignKey> allFks) {
        Set<String> erased = new TreeSet<>();
        scopes.values().stream().filter(s -> !s.retained()).forEach(s -> erased.add(s.table()));

        for (Catalog.ForeignKey fk : fks) {
            if (scopes.containsKey(fk.child()) && scopes.get(fk.child()).retained()
                    && erased.contains(fk.parent())) {
                throw new FootprintException("la table conservée " + fk.child()
                        + " désigne la table effacée " + fk.parent() + " (" + fk.name() + ")");
            }
        }

        // Une clé à effet venant d'une table que le plan n'efface pas (ignorée,
        // conservée, hors empreinte) emporterait ou modifierait, par cascade,
        // des lignes qui ne sont pas au client : on refuse le plan.
        for (Catalog.ForeignKey fk : allFks) {
            if (erased.contains(fk.parent()) && !erased.contains(fk.child()) && effectful(fk)) {
                throw new FootprintException("la table " + fk.child() + ", hors de l'effacement, suit la table effacée "
                        + fk.parent() + " par " + fk.onDelete() + " (" + fk.name()
                        + ") : l'effacement toucherait des lignes qui ne sont pas au client");
            }
        }

        Map<String, List<TableScope.CascadeGuard>> guards = new HashMap<>();
        for (Catalog.ForeignKey fk : fks) {
            if (erased.contains(fk.parent()) && erased.contains(fk.child()) && effectful(fk)) {
                guards.computeIfAbsent(fk.parent(), k -> new ArrayList<>()).add(guard(fk, scopes));
            }
        }

        Map<String, List<Catalog.ForeignKey>> preNulls = new HashMap<>();
        // Arêtes enfant -> parent entre tables effacées : l'enfant passe avant.
        List<Catalog.ForeignKey> edges = new ArrayList<>();
        for (Catalog.ForeignKey fk : fks) {
            if (!erased.contains(fk.child()) || !erased.contains(fk.parent())) {
                continue;
            }
            if (fk.selfReference()) {
                if (fk.onDelete() == Catalog.OnDelete.RESTRICT) {
                    requireNullable(fk, "renvoie à sa propre table en RESTRICT");
                    preNulls.computeIfAbsent(fk.child(), k -> new ArrayList<>()).add(fk);
                }
                continue;
            }
            edges.add(fk);
        }

        List<String> sequence = new ArrayList<>();
        Set<String> remaining = new TreeSet<>(erased);
        while (!remaining.isEmpty()) {
            String next = null;
            for (String candidate : remaining) {
                if (edges.stream().noneMatch(e -> e.parent().equals(candidate) && remaining.contains(e.child()))) {
                    next = candidate;
                    break;
                }
            }
            if (next == null) {
                Catalog.ForeignKey cut = breakCycle(edges, remaining, scopes);
                edges.remove(cut);
                preNulls.computeIfAbsent(cut.child(), k -> new ArrayList<>()).add(cut);
                continue;
            }
            sequence.add(next);
            remaining.remove(next);
        }

        List<TableScope> all = new ArrayList<>();
        for (TableScope s : scopes.values()) {
            all.add(new TableScope(s.table(), s.reach(), s.predicate(), s.parameterCount(), s.retained(),
                    preNulls.getOrDefault(s.table(), List.of()), guards.getOrDefault(s.table(), List.of())));
        }
        Map<String, TableScope> byName = new LinkedHashMap<>();
        all.forEach(s -> byName.put(s.table(), s));
        List<TableScope> erasure = sequence.stream().map(byName::get).toList();
        return new Footprint(all, erasure);
    }

    /**
     * Dénoue un cycle : la première clé (dans l'ordre stable des clés) entre
     * tables restantes dont l'enfant se rattache au client par sa propre
     * colonne — sa remise à NULL ne lui fait pas perdre ses lignes — et qui
     * accepte NULL.
     */
    private static Catalog.ForeignKey breakCycle(List<Catalog.ForeignKey> edges, Set<String> remaining,
                                                 Map<String, TableScope> scopes) {
        for (Catalog.ForeignKey e : edges) {
            if (remaining.contains(e.child()) && remaining.contains(e.parent())
                    && scopes.get(e.child()).reach() != TableScope.Reach.PARENT && e.nullable()) {
                return e;
            }
        }
        throw new FootprintException("cycle de clés étrangères impossible à dénouer entre " + remaining);
    }

    private static boolean effectful(Catalog.ForeignKey fk) {
        return fk.onDelete() == Catalog.OnDelete.CASCADE || fk.onDelete() == Catalog.OnDelete.SET_NULL
                || fk.onDelete() == Catalog.OnDelete.SET_DEFAULT;
    }

    /**
     * Compte les lignes de l'enfant qui désignent encore une ligne du client
     * au moment d'effacer le parent. Les lignes de l'enfant qui sont au client
     * sont déjà effacées ; pour une clé vers sa propre table, on écarte les
     * lignes du client, effacées dans la même instruction.
     */
    private static TableScope.CascadeGuard guard(Catalog.ForeignKey fk, Map<String, TableScope> scopes) {
        TableScope parent = scopes.get(fk.parent());
        String sql = "SELECT count(*) FROM \"" + fk.child() + "\" g WHERE " + columns("g", fk.childColumns())
                + " IN (SELECT " + columnList(TableScope.ALIAS, fk.parentColumns()) + " FROM \"" + fk.parent()
                + "\" " + TableScope.ALIAS + " WHERE " + parent.predicate() + ")";
        int params = parent.parameterCount();
        if (fk.selfReference()) {
            sql += " AND NOT COALESCE((" + parent.predicate().replace(TableScope.ALIAS + ".", "g.") + "), false)";
            params *= 2;
        }
        return new TableScope.CascadeGuard(fk.name(), fk.child(), sql, params);
    }

    private static void requireNullable(Catalog.ForeignKey fk, String why) {
        if (!fk.nullable()) {
            throw new FootprintException("la clé " + fk.name() + " de " + fk.child() + " " + why
                    + " et n'accepte pas NULL : impossible d'effacer la table d'un seul tenant");
        }
    }

    // ------------------------------------------------------------ interne

    private static final class Counter {
        int value;
    }

    private static final class Node {
        final TableScope.Reach reach;
        final String columnType;
        final String ownerColumn;
        final List<Catalog.ForeignKey> parents;
        final boolean retained;

        private Node(TableScope.Reach reach, String columnType, String ownerColumn,
                     List<Catalog.ForeignKey> parents, boolean retained) {
            this.reach = reach;
            this.columnType = columnType;
            this.ownerColumn = ownerColumn;
            this.parents = parents;
            this.retained = retained;
        }

        static Node tenant(String type, boolean retained) {
            return new Node(TableScope.Reach.TENANT_COLUMN, type, null, List.of(), retained);
        }

        static Node owner(String column, boolean retained) {
            return new Node(TableScope.Reach.OWNER_COLUMN, null, column, List.of(), retained);
        }

        static Node dependent(List<Catalog.ForeignKey> parents, boolean retained) {
            return new Node(TableScope.Reach.PARENT, null, null, List.copyOf(parents), retained);
        }
    }
}
