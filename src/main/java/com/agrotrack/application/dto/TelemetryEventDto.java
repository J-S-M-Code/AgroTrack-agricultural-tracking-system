package com.agrotrack.application.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record TelemetryEventDto(
        UUID collarId,
        UUID animalId,
        String visualCaravan,
        UUID farmId,
        UUID lotId,
        String lotName,
        Double latitude,
        Double longitude,
        LocalDateTime timestamp,
        boolean outOfBounds
) {}
