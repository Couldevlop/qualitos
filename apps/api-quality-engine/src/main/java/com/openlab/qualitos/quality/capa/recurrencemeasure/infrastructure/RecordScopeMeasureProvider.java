package com.openlab.qualitos.quality.capa.recurrencemeasure.infrastructure;

import com.openlab.qualitos.quality.authz.application.RecordScope;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.MeasureScopeProvider;
import com.openlab.qualitos.quality.nonconformity.NcScope;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;
import org.springframework.stereotype.Component;

/**
 * La portée du lecteur, lue là où le reste de l'application la lit.
 *
 * <p>{@link NcScope} est la SEULE définition de « quelles non-conformités me
 * concernent » (ADR 0081). La reprendre ici autrement ferait deux règles pour
 * une seule question, et elles divergeraient au premier changement de droit.
 */
@Component
public class RecordScopeMeasureProvider implements MeasureScopeProvider {

    private final RecordScope scope;

    public RecordScopeMeasureProvider(RecordScope scope) {
        this.scope = scope;
    }

    @Override
    public ReaderScope current() {
        return NcScope.restriction(scope)
                .map(ReaderScope::onlyReportedBy)
                .orElseGet(ReaderScope::all);
    }
}
