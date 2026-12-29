package com.openlab.qualitos.quality.standards.normimport.domain;

import com.openlab.qualitos.quality.standards.normimport.domain.ImportIssue.Code;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.Column;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.IdentityField;
import com.openlab.qualitos.quality.standards.ObligationLevel;
import com.openlab.qualitos.quality.standards.RiskLevel;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.openlab.qualitos.quality.standards.normimport.domain.ImportIssue.error;
import static com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.IDENTITY_SHEET;
import static com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.REQUIREMENTS_SHEET;
import static com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout.normalize;

/**
 * Lit la norme dans les deux feuilles du classeur.
 *
 * <p>Tous les défauts sont relevés en une fois, chacun à sa ligne : corriger un fichier de
 * deux cents lignes une erreur à la fois serait un supplice. Rien n'est deviné : une
 * obligation absente ou inconnue est une erreur, pas un « obligatoire » par défaut.
 */
public final class NormWorkbookParser {

    private static final Map<String, ObligationLevel> OBLIGATIONS = Map.of(
            "obligatoire", ObligationLevel.MUST, "must", ObligationLevel.MUST,
            "recommande", ObligationLevel.SHOULD, "should", ObligationLevel.SHOULD,
            "facultatif", ObligationLevel.MAY, "may", ObligationLevel.MAY);
    private static final Map<String, RiskLevel> RISKS = Map.of(
            "faible", RiskLevel.LOW, "low", RiskLevel.LOW,
            "moyen", RiskLevel.MEDIUM, "medium", RiskLevel.MEDIUM,
            "eleve", RiskLevel.HIGH, "high", RiskLevel.HIGH,
            "critique", RiskLevel.CRITICAL, "critical", RiskLevel.CRITICAL);

    private final List<ImportIssue> issues = new ArrayList<>();
    private long totalText;

    private NormWorkbookParser() {
    }

    public static ParsedNorm parse(RawWorkbook workbook) {
        return new NormWorkbookParser().read(workbook);
    }

    private ParsedNorm read(RawWorkbook workbook) {
        Map<IdentityField, String> identity = identity(workbook.identity());
        List<ImportedNorm.Section> sections = sections(workbook.requirements());
        if (totalText > WorkbookLayout.MAX_TOTAL_TEXT) {
            issues.add(error(Code.TEXT_TOO_LARGE, REQUIREMENTS_SHEET, 0, "",
                    String.valueOf(WorkbookLayout.MAX_TOTAL_TEXT)));
        }
        return new ParsedNorm(new ImportedNorm(identity.get(IdentityField.CODE), identity.get(IdentityField.NAME),
                identity.get(IdentityField.VERSION), identity.get(IdentityField.PUBLISHER), sections), issues);
    }

    // ---------------------------------------------------------------- la feuille « Norme »

    private Map<IdentityField, String> identity(List<RawRow> rows) {
        Map<IdentityField, String> values = new EnumMap<>(IdentityField.class);
        for (RawRow row : rows) {
            for (IdentityField field : IdentityField.values()) {
                if (normalize(field.label()).equals(normalize(row.at(0).text())) && !values.containsKey(field)) {
                    values.put(field, text(row.at(1), IDENTITY_SHEET, row.line(), field.label(), field.maxLength()));
                    if (field.required() && row.at(1).isBlank()) {
                        issues.add(error(Code.VALUE_REQUIRED, IDENTITY_SHEET, row.line(), field.label(), ""));
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            issues.add(error(Code.SHEET_MISSING, IDENTITY_SHEET, 0, "", ""));
        }
        for (IdentityField field : IdentityField.values()) {
            if (values.putIfAbsent(field, "") == null && field.required() && !rows.isEmpty()) {
                issues.add(error(Code.VALUE_REQUIRED, IDENTITY_SHEET, 0, field.label(), ""));
            }
        }
        return values;
    }

    // ---------------------------------------------------------------- la feuille « Exigences »

    private static final class SectionNode {
        private String title = "";
        private final Map<String, ClauseNode> clauses = new LinkedHashMap<>();
    }

    private static final class ClauseNode {
        private String title = "";
        private final Map<String, ImportedNorm.Requirement> requirements = new LinkedHashMap<>();
    }

    private List<ImportedNorm.Section> sections(List<RawRow> rows) {
        if (rows.isEmpty()) {
            issues.add(error(Code.SHEET_MISSING, REQUIREMENTS_SHEET, 0, "", ""));
            return List.of();
        }
        Map<Column, Integer> columns = columns(rows.getFirst());
        if (columns.size() < Column.values().length) {
            return List.of();
        }
        List<RawRow> lines = rows.subList(1, rows.size());
        if (lines.isEmpty()) {
            issues.add(error(Code.NO_REQUIREMENT, REQUIREMENTS_SHEET, 0, "", ""));
        }
        if (lines.size() > WorkbookLayout.MAX_REQUIREMENTS) {
            issues.add(error(Code.TOO_MANY_REQUIREMENTS, REQUIREMENTS_SHEET, 0, "",
                    String.valueOf(WorkbookLayout.MAX_REQUIREMENTS)));
            lines = lines.subList(0, WorkbookLayout.MAX_REQUIREMENTS);
        }
        Map<String, SectionNode> sections = new LinkedHashMap<>();
        lines.forEach(line -> read(line, columns, sections));
        return sections.entrySet().stream().map(s -> new ImportedNorm.Section(s.getKey(), s.getValue().title,
                s.getValue().clauses.entrySet().stream().map(c -> new ImportedNorm.Clause(c.getKey(),
                        c.getValue().title, List.copyOf(c.getValue().requirements.values()))).toList())).toList();
    }

    private Map<Column, Integer> columns(RawRow header) {
        Map<Column, Integer> found = new EnumMap<>(Column.class);
        for (int i = 0; i < header.cells().size(); i++) {
            String label = normalize(header.at(i).text());
            for (Column column : Column.values()) {
                if (normalize(column.label()).equals(label)) {
                    found.putIfAbsent(column, i);
                }
            }
        }
        Set<Column> missing = new LinkedHashSet<>(List.of(Column.values()));
        missing.removeAll(found.keySet());
        missing.forEach(c -> issues.add(error(Code.COLUMN_MISSING, REQUIREMENTS_SHEET, header.line(), c.label(), "")));
        return found;
    }

    private void read(RawRow row, Map<Column, Integer> columns, Map<String, SectionNode> sections) {
        Map<Column, String> values = new EnumMap<>(Column.class);
        for (Column column : Column.values()) {
            values.put(column, text(row.at(columns.get(column)), REQUIREMENTS_SHEET, row.line(), column.label(),
                    column.maxLength()));
        }
        String sectionCode = code(row, columns, values, Column.SECTION_CODE);
        String clauseCode = code(row, columns, values, Column.CLAUSE_CODE);
        String requirementCode = code(row, columns, values, Column.REQUIREMENT_CODE);
        required(row, values, Column.REQUIREMENT_TEXT);
        ObligationLevel obligation = level(row, values, Column.OBLIGATION, OBLIGATIONS);
        required(row, values, Column.OBLIGATION);
        RiskLevel risk = level(row, values, Column.RISK, RISKS);
        if (sectionCode.isEmpty() || clauseCode.isEmpty() || requirementCode.isEmpty()) {
            return;
        }
        SectionNode section = sections.computeIfAbsent(sectionCode, c -> new SectionNode());
        section.title = title(row, values, Column.SECTION_TITLE, section.title);
        ClauseNode clause = section.clauses.computeIfAbsent(clauseCode, c -> new ClauseNode());
        clause.title = title(row, values, Column.CLAUSE_TITLE, clause.title);
        ImportedNorm.Requirement requirement = new ImportedNorm.Requirement(requirementCode,
                values.get(Column.REQUIREMENT_TEXT), obligation, values.get(Column.EVIDENCE), risk);
        if (clause.requirements.putIfAbsent(requirementCode, requirement) != null) {
            issues.add(error(Code.DUPLICATE_REQUIREMENT, REQUIREMENTS_SHEET, row.line(),
                    Column.REQUIREMENT_CODE.label(), requirementCode));
        }
    }

    /** Le titre s'écrit à la première ligne ; les suivantes peuvent le laisser vide, pas en donner un autre. */
    private String title(RawRow row, Map<Column, String> values, Column column, String known) {
        String title = values.get(column);
        if (known.isEmpty()) {
            required(row, values, column);
            return title;
        }
        if (!title.isEmpty() && !title.equals(known)) {
            issues.add(error(Code.TITLE_MISMATCH, REQUIREMENTS_SHEET, row.line(), column.label(), title));
        }
        return known;
    }

    private String code(RawRow row, Map<Column, Integer> columns, Map<Column, String> values, Column column) {
        required(row, values, column);
        String code = values.get(column);
        if (row.at(columns.get(column)).kind() == RawCell.Kind.NUMBER && !isPlainInteger(code)) {
            issues.add(new ImportIssue(ImportIssue.Severity.WARNING, Code.NUMERIC_CODE, REQUIREMENTS_SHEET,
                    row.line(), column.label(), code));
        }
        return code;
    }

    /** Au-delà de trois chiffres, un code saisi en nombre est plus sûrement une date qu'Excel a convertie. */
    private static boolean isPlainInteger(String code) {
        return code.matches("\\d{1,3}");
    }

    private void required(RawRow row, Map<Column, String> values, Column column) {
        if (values.get(column).isEmpty()) {
            issues.add(error(Code.VALUE_REQUIRED, REQUIREMENTS_SHEET, row.line(), column.label(), ""));
        }
    }

    private <T> T level(RawRow row, Map<Column, String> values, Column column, Map<String, T> known) {
        String value = values.get(column);
        T level = known.get(normalize(value));
        if (level == null && !value.isEmpty()) {
            issues.add(error(Code.VALUE_UNKNOWN, REQUIREMENTS_SHEET, row.line(), column.label(), value));
        }
        return level;
    }

    private String text(RawCell cell, String sheet, int line, String column, int maxLength) {
        String value = cell.text().strip();
        totalText += value.length();
        if (cell.kind() == RawCell.Kind.ERROR) {
            issues.add(error(Code.CELL_IN_ERROR, sheet, line, column, value));
        }
        if (value.length() > maxLength) {
            issues.add(error(Code.VALUE_TOO_LONG, sheet, line, column, String.valueOf(maxLength)));
            return value.substring(0, maxLength);
        }
        return value;
    }
}
