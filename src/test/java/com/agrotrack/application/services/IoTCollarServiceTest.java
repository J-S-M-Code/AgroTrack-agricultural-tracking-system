package com.agrotrack.application.services;

import com.agrotrack.application.dto.AlertDto;
import com.agrotrack.application.dto.TelemetryEventDto;
import com.agrotrack.application.mapper.ApplicationDtoMapper;
import com.agrotrack.domain.exception.BusinessRuleViolationsException;
import com.agrotrack.domain.model.entities.Alert;
import com.agrotrack.domain.model.entities.Animal;
import com.agrotrack.domain.model.entities.Farm;
import com.agrotrack.domain.model.entities.IoTCollar;
import com.agrotrack.domain.model.entities.Lot;
import com.agrotrack.domain.model.entities.User;
import com.agrotrack.domain.model.enums.State;
import com.agrotrack.domain.model.enums.UserRole;
import com.agrotrack.domain.port.out.alert.AlertRepositoryPort;
import com.agrotrack.domain.port.out.animal.AnimalRepositoryPort;
import com.agrotrack.domain.port.out.iot.IoTCollarRepositoryPort;
import com.agrotrack.domain.port.out.user.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class IoTCollarServiceTest {

    private IoTCollarRepositoryPort ioTCollarRepositoryPort;
    private AnimalRepositoryPort animalRepositoryPort;
    private IoTCollarService ioTCollarService;
    private GeometryFactory geometryFactory;

    @BeforeEach
    void setUp() {
        ioTCollarRepositoryPort = mock(IoTCollarRepositoryPort.class);
        animalRepositoryPort = mock(AnimalRepositoryPort.class);
        ioTCollarService = new IoTCollarService(ioTCollarRepositoryPort, animalRepositoryPort);
        geometryFactory = new GeometryFactory();
    }

    @Test
    void executeRegisterIoTCollar_ShouldSaveAndReturnCollar() {
        // Arrange
        when(ioTCollarRepositoryPort.findByCodeRFID("RFID-123")).thenReturn(Optional.empty());
        when(ioTCollarRepositoryPort.save(any(IoTCollar.class))).thenAnswer(invocation -> {
            IoTCollar collar = invocation.getArgument(0);
            collar.setIdCollar(UUID.randomUUID());
            return collar;
        });

        // Act
        IoTCollar result = ioTCollarService.executeRegisterIoTCollar("RFID-123", "Model A", State.AVAILABLE, 100.0, java.util.UUID.randomUUID());

        // Assert
        assertNotNull(result);
        assertEquals("RFID-123", result.getCodeRFID());
        verify(ioTCollarRepositoryPort, times(1)).save(any(IoTCollar.class));
    }

    @Test
    void executeRegisterIoTCollar_WhenRfidExists_ShouldThrowException() {
        // Arrange
        when(ioTCollarRepositoryPort.findByCodeRFID("RFID-123")).thenReturn(Optional.of(IoTCollar.create("RFID-123", "V1", State.AVAILABLE, 100.0, java.util.UUID.randomUUID())));

        // Act & Assert
        assertThrows(BusinessRuleViolationsException.class, () -> 
            ioTCollarService.executeRegisterIoTCollar("RFID-123", "Model A", State.AVAILABLE, 100.0, java.util.UUID.randomUUID())
        );
    }

    @Test
    void executeRegisterGPSPosition_ShouldAddPositionAndSave() {
        // Arrange
        UUID collarId = UUID.randomUUID();
        IoTCollar collar = IoTCollar.create("RFID-123", "Model A", State.AVAILABLE, 100.0, java.util.UUID.randomUUID());
        collar.setIdCollar(collarId);

        when(ioTCollarRepositoryPort.findById(collarId)).thenReturn(Optional.of(collar));
        when(animalRepositoryPort.findByCollarId(collarId)).thenReturn(Optional.empty());

        Point point = geometryFactory.createPoint(new Coordinate(10, 10));

        // Act
        ioTCollarService.executeRegisterGPSPosition(collarId, LocalDateTime.now(), point);

        // Assert
        assertEquals(1, collar.getGpsHistory().size());
        verify(ioTCollarRepositoryPort, times(1)).save(collar);
    }

    @Test
    void executeRegisterGPSPosition_WhenOutOfBounds_ShouldBroadcastTelemetryAndCreateCriticalAlert() {
        UUID farmId = UUID.randomUUID();
        UUID collarId = UUID.randomUUID();
        UUID animalId = UUID.randomUUID();

        IoTCollar collar = IoTCollar.create("RFID-OUT", "GPS-1", State.ASSIGNED, 90.0, farmId);
        collar.setIdCollar(collarId);

        Polygon lotPoly = geometryFactory.createPolygon(new Coordinate[]{
                new Coordinate(-67.50, -29.16),
                new Coordinate(-67.49, -29.16),
                new Coordinate(-67.49, -29.15),
                new Coordinate(-67.50, -29.15),
                new Coordinate(-67.50, -29.16)
        });
        Lot lot = mock(Lot.class);
        when(lot.getIdLot()).thenReturn(UUID.randomUUID());
        when(lot.getName()).thenReturn("Potrero Norte");
        when(lot.getPolygonLimit()).thenReturn(lotPoly);

        Animal animal = mock(Animal.class);
        when(animal.getIdAnimal()).thenReturn(animalId);
        when(animal.getVisualCaravan()).thenReturn("32112345678");
        when(animal.getAssignedLot()).thenReturn(lot);

        User owner = mock(User.class);
        when(owner.getRoleForFarm(farmId)).thenReturn(Optional.of(UserRole.OWNER));

        AlertRepositoryPort alertRepo = mock(AlertRepositoryPort.class);
        UserRepositoryPort userRepo = mock(UserRepositoryPort.class);
        ApplicationDtoMapper mapper = mock(ApplicationDtoMapper.class);
        SimpMessagingTemplate ws = mock(SimpMessagingTemplate.class);
        AlertDto alertDto = mock(AlertDto.class);

        when(ioTCollarRepositoryPort.findById(collarId)).thenReturn(Optional.of(collar));
        when(animalRepositoryPort.findByCollarId(collarId)).thenReturn(Optional.of(animal));
        when(userRepo.findByFarmId(farmId)).thenReturn(List.of(owner));
        when(alertRepo.save(any(Alert.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toAlertDto(any(Alert.class))).thenReturn(alertDto);

        IoTCollarService fullService = new IoTCollarService(
                ioTCollarRepositoryPort, animalRepositoryPort, alertRepo, userRepo, mapper, ws
        );

        Point outsidePoint = geometryFactory.createPoint(new Coordinate(-67.48, -29.14));
        fullService.executeRegisterGPSPosition(collarId, LocalDateTime.now().minusSeconds(1), outsidePoint);

        assertTrue(collar.getGpsHistory().get(0).isOutOfBounds());
        verify(ws, times(1)).convertAndSend(eq("/topic/farms/" + farmId + "/telemetry"), any(TelemetryEventDto.class));
        verify(alertRepo, times(1)).save(any(Alert.class));
        verify(ws, times(1)).convertAndSend(eq("/topic/farms/" + farmId + "/alerts"), eq(alertDto));
    }
}
