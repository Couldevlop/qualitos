package com.openlab.qualitos.quality.storyboard.domain;

import java.math.BigDecimal;
import java.time.Instant;

/** Un relevé de KPI : le début de sa période et la valeur relevée. */
public record KpiReading(Instant periodStart, BigDecimal value) {}
