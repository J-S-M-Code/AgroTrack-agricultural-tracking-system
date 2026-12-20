# Spec 02: Telemetría GPS en Tiempo Real y Alertas Automáticas de Geocerca

**Status:** Finished  
**Date:** 2026-12-11  
**Target Repository:** `AgroTrack Backend`  
**Base Branch:** `feature/task-management`  
**Target Branch:** `feature/iot-telemetry-geofence-alerts`  

---

## 1. Objetivo

Completar el flujo en tiempo real de monitoreo satelital para collares IoT ganaderos (`IoTCollarController` / `IoTCollarService`), conectando las lecturas GPS recibidas por API con:

1. **Emisión en vivo por WebSocket (`/topic/farms/{farmId}/telemetry`):** Cada coordenada registrada en `POST /api/v1/collars/{collarId}/gps` se transmite al instante a los clientes conectados (Mobile y Web) indicando si el animal permanece dentro o fuera del perímetro de su lote.
2. **Detección y Alerta Automática de Geocerca (`/topic/farms/{farmId}/alerts`):** Cuando `isOutOfBounds == true` (es decir, `!lot.getPolygonLimit().contains(coordinate)`), el servicio persiste automáticamente una `Alert` (`AlertType.SYSTEM_AUTOMATIC`, `Priority.CRITICAL`, `RecordType.ALERT`) vinculada al animal, su lote y el punto GPS exacto de salida (`centroid`), y la difunde por WebSocket.
3. **Consulta de Última Posición (`GET /api/v1/collars/{collarId}/gps/latest`):** Permite inicializar la vista de detalle del animal con su última coordenada GPS registrada en base de datos antes de recibir nuevos eventos en tiempo real.

---

## 2. Contrato de API y WebSockets

### 2.1. `TelemetryEventDto`
```java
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
```

### 2.2. Endpoints REST (`/api/v1/collars`)
| Operación | Método y Ruta | Autorización | Comportamiento |
| :--- | :--- | :--- | :--- |
| Registrar lectura GPS | `POST /api/v1/collars/{collarId}/gps?farmId={farmId}` | `FOREMAN`, `OWNER` | Valida geocerca, guarda `GPSPosition`, emite `TelemetryEventDto` a `/topic/farms/{farmId}/telemetry` y, si `outOfBounds == true`, crea `Alert` `CRITICAL` y emite `AlertDto` a `/topic/farms/{farmId}/alerts`. |
| Última posición del collar | `GET /api/v1/collars/{collarId}/gps/latest?farmId={farmId}` | `ANY` | Retorna `200 OK` con `TelemetryEventDto` más reciente del collar, o `204 No Content` si no registra lecturas previas. |

### 2.3. Reglas de Negocio
- Si `dto.timestamp()` es nulo, se asigna `LocalDateTime.now().minusSeconds(1)` para cumplir la invariante de `GPSPosition.create(...)` (no timestamps futuros).
- Para crear la alerta automática (`Alert.create` exige `author != null`), se resuelve un usuario de la finca priorizando `UserRole.OWNER` dentro de `userRepositoryPort.findByFarmId(farmId)`.
- Si el evento de WebSocket falla por transporte, la persistencia transaccional de la lectura GPS y de la alerta no se revierte (aislamiento con `try/catch`).

---

## 3. Archivos Modificados / Agregados
- `docs/specs/02-iot-telemetry-geofence-alerts.md`
- `src/main/java/com/agrotrack/application/dto/TelemetryEventDto.java`
- `src/main/java/com/agrotrack/domain/port/in/iot/GetLatestGPSPositionUseCase.java`
- `src/main/java/com/agrotrack/application/services/IoTCollarService.java`
- `src/main/java/com/agrotrack/infrastructure/adapters/in/web/IoTCollarController.java`
- `src/test/java/com/agrotrack/application/services/IoTCollarServiceTest.java`
