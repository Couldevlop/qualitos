package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.authz.application.RecordScope;
import com.openlab.qualitos.quality.nonconformity.NcScope;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceScopeProvider;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;

/**
 * La portée du lecteur, lue là où le reste de l'application la lit.
 *
 * <p>{@link NcScope} est la SEULE définition de « quelles non-conformités me
 * concernent » (ADR 0081). La reprendre ici autrement ferait deux règles pour
 * une seule question, et elles divergeraient au premier changement de droit.
 */
public class RecordScopeRecurrenceProvider implements RecurrenceScopeProvider {

    private final RecordScope scope;

    public RecordScopeRecurrenceProvider(RecordScope scope) {
        this.scope = scope;
    }

    @Override
    public ReaderScope current() {
        return NcScope.restriction(scope)
                .map(ReaderScope::onlyReportedBy)
                .orElseGet(ReaderScope::all);
    }
}
