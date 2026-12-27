package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.pdca.domain.ActDecision;
import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "pdca_steps")
@Getter
@Setter
@NoArgsConstructor
public class PdcaStepJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cycle_id", nullable = false, updatable = false)
    private PdcaCycleJpaEntity cycle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PdcaPhase phase;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StepStatus status;

    @Column(name = "assignee_id")
    private UUID assigneeId;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "main_cause", columnDefinition = "TEXT")
    private String mainCause;

    @Column(columnDefinition = "TEXT")
    private String comments;

    @Column(name = "action_taken", columnDefinition = "TEXT")
    private String actionTaken;

    @Column(name = "implemented_on")
    private LocalDate implementedOn;

    @Column(name = "baseline_value", precision = 18, scale = 4)
    private BigDecimal baselineValue;

    @Column(name = "target_value", precision = 18, scale = 4)
    private BigDecimal targetValue;

    @Column(name = "measured_value", precision = 18, scale = 4)
    private BigDecimal measuredValue;

    @Column(name = "measure_unit", length = 20)
    private String measureUnit;

    @Enumerated(EnumType.STRING)
    @Column(name = "act_decision", length = 20)
    private ActDecision actDecision;

    @Column(name = "follow_up", columnDefinition = "TEXT")
    private String followUp;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
