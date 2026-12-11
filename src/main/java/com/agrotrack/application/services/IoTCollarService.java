package com.agrotrack.application.services;

import com.agrotrack.application.dto.AlertDto;
import com.agrotrack.application.dto.TelemetryEventDto;
import com.agrotrack.application.mapper.ApplicationDtoMapper;
import com.agrotrack.domain.exception.BusinessRuleViolationsException;
import com.agrotrack.domain.model.entities.Alert;
import com.agrotrack.domain.model.entities.Animal;
import com.agrotrack.domain.model.entities.GPSPosition;
import com.agrotrack.domain.model.entities.IoTCollar;
import com.agrotrack.domain.model.entities.Lot;
import com.agrotrack.domain.model.entities.User;
import com.agrotrack.domain.model.enums.AlertType;
import com.agrotrack.domain.model.enums.Priority;
import com.agrotrack.domain.model.enums.RecordType;
import com.agrotrack.domain.model.enums.State;
import com.agrotrack.domain.model.enums.UserRole;
import com.agrotrack.domain.port.in.iot.DeleteIoTCollarUseCase;
import com.agrotrack.domain.port.in.iot.GetCollarsByFarmUseCase;
import com.agrotrack.domain.port.in.iot.GetLatestGPSPositionUseCase;
import com.agrotrack.domain.port.in.iot.RegisterGPSPositionUseCase;
import com.agrotrack.domain.port.in.iot.RegisterIoTCollarUseCase;
import com.agrotrack.domain.port.in.iot.UpdateCollarBatteryUseCase;
import com.agrotrack.domain.port.in.iot.UpdateCollarStateUseCase;
import com.agrotrack.domain.port.in.iot.UpdateIoTCollarUseCase;
import com.agrotrack.domain.port.out.alert.AlertRepositoryPort;
import com.agrotrack.domain.port.out.animal.AnimalRepositoryPort;
import com.agrotrack.domain.port.out.iot.IoTCollarRepositoryPort;
import com.agrotrack.domain.port.out.user.UserRepositoryPort;
import org.locationtech.jts.geom.Point;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class IoTCollarService implements
        RegisterIoTCollarUseCase,
        RegisterGPSPositionUseCase,
        GetLatestGPSPositionUseCase,
        UpdateCollarBatteryUseCase,
        UpdateCollarStateUseCase,
        GetCollarsByFarmUseCase,
        DeleteIoTCollarUseCase,
        UpdateIoTCollarUseCase {

    private final IoTCollarRepositoryPort ioTCollarRepositoryPort;
    private final AnimalRepositoryPort animalRepositoryPort;
    private final AlertRepositoryPort alertRepositoryPort;
    private final UserRepositoryPort userRepositoryPort;
    private final ApplicationDtoMapper mapper;
    private final SimpMessagingTemplate messagingTemplate;

    public IoTCollarService(IoTCollarRepositoryPort ioTCollarRepositoryPort,
                            AnimalRepositoryPort animalRepositoryPort) {
        this(ioTCollarRepositoryPort, animalRepositoryPort, null, null, null, null);
    }

    @Autowired
    public IoTCollarService(IoTCollarRepositoryPort ioTCollarRepositoryPort,
                            AnimalRepositoryPort animalRepositoryPort,
                            AlertRepositoryPort alertRepositoryPort,
                            UserRepositoryPort userRepositoryPort,
                            ApplicationDtoMapper mapper,
                            SimpMessagingTemplate messagingTemplate) {
        this.ioTCollarRepositoryPort = ioTCollarRepositoryPort;
        this.animalRepositoryPort = animalRepositoryPort;
        this.alertRepositoryPort = alertRepositoryPort;
        this.userRepositoryPort = userRepositoryPort;
        this.mapper = mapper;
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    @Transactional
    public IoTCollar executeRegisterIoTCollar(String codeRFID, String model, State state, Double batteryLevel, UUID farmId) {
        if (ioTCollarRepositoryPort.findByCodeRFID(codeRFID).isPresent()) {
            throw new BusinessRuleViolationsException("Ya existe un collar con el código RFID: " + codeRFID);
        }

        IoTCollar newCollar = IoTCollar.create(codeRFID, model, state, batteryLevel, farmId);
        return ioTCollarRepositoryPort.save(newCollar);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IoTCollar> executeGetCollarsByFarm(UUID farmId) {
        return ioTCollarRepositoryPort.findByFarmId(farmId);
    }

    @Override
    @Transactional
    public void executeDeleteIoTCollar(UUID collarId, String deletionReason) {
        IoTCollar collar = ioTCollarRepositoryPort.findById(collarId)
                .orElseThrow(() -> new BusinessRuleViolationsException("Collar IoT no encontrado"));

        Optional<Animal> animalOpt = animalRepositoryPort.findByCollarId(collarId);
        if (animalOpt.isPresent()) {
            Animal animal = animalOpt.get();
            animal.assignCollar(null);
            animalRepositoryPort.save(animal);
        }

        collar.markAsDeleted(deletionReason);
        ioTCollarRepositoryPort.save(collar);
    }

    @Override
    @Transactional
    public void executeRegisterGPSPosition(UUID collarId, LocalDateTime timestamp, Point coordinate) {
        IoTCollar collar = ioTCollarRepositoryPort.findById(collarId)
                .orElseThrow(() -> new BusinessRuleViolationsException("Collar IoT no encontrado"));

        LocalDateTime effectiveTimestamp = (timestamp != null) ? timestamp : LocalDateTime.now().minusSeconds(1);
        Optional<Animal> animalOpt = animalRepositoryPort.findByCollarId(collarId);

        boolean isOutOfBounds = false;
        Animal animal = animalOpt.orElse(null);
        Lot assignedLot = (animal != null) ? animal.getAssignedLot() : null;

        if (assignedLot != null && assignedLot.getPolygonLimit() != null && coordinate != null) {
            isOutOfBounds = !assignedLot.getPolygonLimit().contains(coordinate);
        }

        GPSPosition position = GPSPosition.create(effectiveTimestamp, coordinate, isOutOfBounds);
        collar.addGpsPosition(position);

        ioTCollarRepositoryPort.save(collar);

        UUID farmId = collar.getFarmId();
        if (farmId == null && assignedLot != null && assignedLot.getFarm() != null) {
            farmId = assignedLot.getFarm().getIdFarm();
        }

        TelemetryEventDto telemetry = buildTelemetryDto(collar, animal, assignedLot, farmId, position);
        if (messagingTemplate != null && farmId != null) {
            try {
                messagingTemplate.convertAndSend("/topic/farms/" + farmId + "/telemetry", telemetry);
            } catch (Exception e) {
                System.err.println("Error emitiendo telemetría WebSocket: " + e.getMessage());
            }
        }

        if (isOutOfBounds && animal != null && farmId != null && alertRepositoryPort != null && userRepositoryPort != null) {
            createAndBroadcastGeofenceAlert(collar, animal, assignedLot, farmId, coordinate, effectiveTimestamp);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TelemetryEventDto> executeGetLatestGPSPosition(UUID collarId) {
        IoTCollar collar = ioTCollarRepositoryPort.findById(collarId)
                .orElseThrow(() -> new BusinessRuleViolationsException("Collar IoT no encontrado"));

        if (collar.getGpsHistory() == null || collar.getGpsHistory().isEmpty()) {
            return Optional.empty();
        }

        GPSPosition latest = collar.getGpsHistory().stream()
                .max(Comparator.comparing(GPSPosition::getTimestamp))
                .orElse(collar.getGpsHistory().get(collar.getGpsHistory().size() - 1));

        Animal animal = animalRepositoryPort.findByCollarId(collarId).orElse(null);
        Lot assignedLot = (animal != null) ? animal.getAssignedLot() : null;

        return Optional.of(buildTelemetryDto(collar, animal, assignedLot, collar.getFarmId(), latest));
    }

    private TelemetryEventDto buildTelemetryDto(IoTCollar collar, Animal animal, Lot assignedLot, UUID farmId, GPSPosition position) {
        Point coord = position.getCoordinate();
        return new TelemetryEventDto(
                collar.getIdCollar(),
                animal != null ? animal.getIdAnimal() : null,
                animal != null ? animal.getVisualCaravan() : null,
                farmId,
                assignedLot != null ? assignedLot.getIdLot() : null,
                assignedLot != null ? assignedLot.getName() : null,
                coord != null ? coord.getY() : null,
                coord != null ? coord.getX() : null,
                position.getTimestamp(),
                position.isOutOfBounds()
        );
    }

    private void createAndBroadcastGeofenceAlert(IoTCollar collar, Animal animal, Lot assignedLot,
                                                 UUID farmId, Point coordinate, LocalDateTime timestamp) {
        List<User> farmUsers = userRepositoryPort.findByFarmId(farmId);
        if (farmUsers == null || farmUsers.isEmpty()) {
            return;
        }

        User author = farmUsers.stream()
                .filter(u -> u.getRoleForFarm(farmId).map(r -> r == UserRole.OWNER).orElse(false))
                .findFirst()
                .orElse(farmUsers.get(0));

        String caravan = (animal.getVisualCaravan() != null && !animal.getVisualCaravan().isBlank())
                ? animal.getVisualCaravan()
                : animal.getCaravanSenasa();
        String lotName = (assignedLot != null && assignedLot.getName() != null)
                ? assignedLot.getName()
                : "potrero asignado";

        String title = "Animal fuera de geocerca: " + caravan;
        String description = String.format(
                "El ejemplar %s (Collar %s) salió de los límites del lote %s.",
                caravan, collar.getCodeRFID(), lotName
        );

        Alert geofenceAlert = Alert.create(
                title,
                AlertType.SYSTEM_AUTOMATIC,
                Priority.CRITICAL,
                RecordType.ALERT,
                description,
                timestamp,
                author,
                List.of(),
                assignedLot,
                null,
                animal,
                assignedLot != null ? assignedLot.getPolygonLimit() : null,
                coordinate
        );

        Alert savedAlert = alertRepositoryPort.save(geofenceAlert);

        if (messagingTemplate != null && mapper != null) {
            try {
                AlertDto alertDto = mapper.toAlertDto(savedAlert);
                messagingTemplate.convertAndSend("/topic/farms/" + farmId + "/alerts", alertDto);
            } catch (Exception e) {
                System.err.println("Error emitiendo alerta de geocerca por WebSocket: " + e.getMessage());
            }
        }
    }

    @Override
    @Transactional
    public void executeUpdateCollarBattery(UUID collarId, Double currentBatteryLevel) {
        IoTCollar collar = ioTCollarRepositoryPort.findById(collarId)
                .orElseThrow(() -> new BusinessRuleViolationsException("Collar IoT no encontrado"));

        collar.updateBatteryLevel(currentBatteryLevel);
        ioTCollarRepositoryPort.save(collar);
    }

    @Override
    @Transactional
    public void executeUpdateCollarState(UUID collarId, State newState) {
        IoTCollar collar = ioTCollarRepositoryPort.findById(collarId)
                .orElseThrow(() -> new BusinessRuleViolationsException("Collar IoT no encontrado"));

        collar.changeState(newState);
        ioTCollarRepositoryPort.save(collar);
    }

    @Override
    @Transactional
    public IoTCollar executeUpdateIoTCollar(UUID collarId, String codeRFID, String model, State state) {
        IoTCollar collar = ioTCollarRepositoryPort.findById(collarId)
                .orElseThrow(() -> new BusinessRuleViolationsException("Collar IoT no encontrado"));

        if (!collar.getCodeRFID().equals(codeRFID) && ioTCollarRepositoryPort.findByCodeRFID(codeRFID).isPresent()) {
            throw new BusinessRuleViolationsException("Ya existe otro collar con el código RFID: " + codeRFID);
        }

        collar.update(codeRFID, model, state);
        return ioTCollarRepositoryPort.save(collar);
    }
}
