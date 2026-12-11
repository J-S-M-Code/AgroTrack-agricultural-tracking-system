package com.agrotrack.domain.port.in.iot;

import com.agrotrack.application.dto.TelemetryEventDto;

import java.util.Optional;
import java.util.UUID;

public interface GetLatestGPSPositionUseCase {
    Optional<TelemetryEventDto> executeGetLatestGPSPosition(UUID collarId);
}
