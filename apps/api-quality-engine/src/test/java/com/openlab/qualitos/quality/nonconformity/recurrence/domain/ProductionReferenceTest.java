package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductionReferenceTest {

    @Test
    @DisplayName("un lot se range dans le numero de lot, pas dans l'ordre de fabrication")
    void unLotSeRangeDansLeLot() {
        ProductionReference r = ProductionReference.batch(" L2026-1187 ");

        assertThat(r.kind()).isEqualTo(ProductionReference.Kind.BATCH);
        assertThat(r.value()).isEqualTo("L2026-1187");
        assertThat(r.batchNumber()).isEqualTo("L2026-1187");
        assertThat(r.workOrder()).isNull();
    }

    @Test
    @DisplayName("un ordre de fabrication se range dans l'OF, pas dans le lot")
    void unOfSeRangeDansLOf() {
        ProductionReference r = ProductionReference.workOrder("OF-4471");

        assertThat(r.kind()).isEqualTo(ProductionReference.Kind.WORK_ORDER);
        assertThat(r.workOrder()).isEqualTo("OF-4471");
        assertThat(r.batchNumber()).isNull();
    }

    @Test
    @DisplayName("une reference vide n'est pas une reference : le bouton est optionnel")
    void uneReferenceVideEstRefusee() {
        assertThatThrownBy(() -> ProductionReference.batch("  "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ProductionReference.workOrder(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
