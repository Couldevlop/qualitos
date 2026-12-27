package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
