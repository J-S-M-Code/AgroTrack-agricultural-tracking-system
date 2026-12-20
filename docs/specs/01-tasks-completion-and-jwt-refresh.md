# Spec Backend: Evidencia de Cierre en Tareas, WebSockets de Tareas y Renovación de Sesión JWT

**Status:** Approved  
**Date:** 2026-11-09  
**Target Repository:** `AgroTrack Backend`  
**Target Branch:** `feature/task-management`

## 1. Objetivo
Extender el módulo de **Tareas (`Task`)** y el subsistema de **Autenticación (`JWT`)** en el Backend para soportar el flujo completo de trabajo en campo:
1. **Persistencia de Evidencia de Cierre en `Task`:** Guardar observaciones finales (`completionNotes`), fotografías de evidencia (`completionImages`) y fecha/hora efectiva de finalización (`completeDate`) al completar una tarea, además de proveer un endpoint seguro de subida de imágenes para tareas.
2. **Notificaciones en Tiempo Real vía STOMP WebSockets (`/topic/farms/{farmId}/tasks`):** Emitir eventos WebSocket al crear una tarea o actualizar su estado (`IN_PROGESS`, `FINISH`).
3. **Sesión Extendida y Renovación de Token JWT (`POST /api/v1/auth/refresh`):** Extender la vigencia del token a **7 días (`604800000` ms)** y habilitar la renovación silenciosa del JWT con roles de finca actualizados.

---

## 2. Alcance Técnico en el Backend

### 2.1. Seguridad y Renovación de Sesión JWT
- `src/main/resources/application.properties`:
  - Actualizar `jwt.expiration=604800000` (7 días en milisegundos).
- `src/main/java/com/agrotrack/infrastructure/security/JwtProvider.java`:
  - Cambiar el tipo de `jwtExpirationMs` de `int` a `long` para soportar duraciones extendidas de forma segura.
- `src/main/java/com/agrotrack/infrastructure/adapters/in/web/AuthController.java`:
  - Nuevo endpoint `POST /api/v1/auth/refresh`:
    - Recibe el objeto `Authentication` inyectado por `JwtAuthenticationFilter`.
    - Verifica que el principal esté autenticado y emite un nuevo JWT mediante `jwtProvider.generateToken(authentication)` retornando `ResponseEntity<AuthResponse>`.

### 2.2. Modelo de Dominio y Persistencia de `Task`
- `src/main/java/com/agrotrack/domain/model/entities/Task.java`:
  - Agregar atributos:
    - `private String completionNotes;`
    - `private List<String> completionImages;`
  - Actualizar `updateStatus(TaskStatus newStatus)` y agregar sobrecarga `updateStatus(TaskStatus newStatus, String completionNotes, List<String> completionImages)`:
    - Si `newStatus == TaskStatus.FINISH`, asignar `this.completeDate = LocalDateTime.now()`.
    - Si se proveen `completionNotes` o `completionImages`, actualizarlos en la entidad de dominio.
- `src/main/java/com/agrotrack/infrastructure/adapters/out/database/entities/TaskJpaEntity.java`:
  - Agregar columna `@Column(columnDefinition = "TEXT") private String completionNotes;`.
  - Agregar colección `@ElementCollection @CollectionTable(name = "task_completion_images", joinColumns = @JoinColumn(name = "task_id")) @Column(name = "image_url") private List<String> completionImages = new ArrayList<>();`.
- `src/main/java/com/agrotrack/infrastructure/adapters/out/TaskRepositoryAdapter.java`:
  - Mapear `completionNotes` y `completionImages` en ambos sentidos (`save` y `mapToDomain`).
- `src/main/java/com/agrotrack/application/dto/TaskDto.java` y `ApplicationDtoMapper.java`:
  - Incluir `completionNotes` (`String`) y `completionImages` (`List<String>`) en `TaskDto`.
  - Mejorar el mapeo de `creatorName` y `assignedName` en `ApplicationDtoMapper.toTaskDto` para concatenar nombre y apellido (`name + " " + lastName`).

### 2.3. Casos de Uso, Subida de Imágenes y Controlador REST (`TaskController`)
- **Caso de Uso de Actualización de Estado (`UpdateTaskStatusUseCase.java` & `TaskService.java`):**
  - Soportar `TaskDto executeUpdateTaskStatus(UUID taskId, TaskStatus newStatus, String completionNotes, List<String> completionImages)` (manteniendo sobrecarga compatible `executeUpdateTaskStatus(UUID taskId, TaskStatus newStatus)`).
- **Caso de Uso de Subida de Imágenes de Tareas (`UploadTaskImageUseCase.java` & `TaskService.java`):**
  - Endpoint `POST /api/v1/tasks/images?farmId={farmId}` (`@PreAuthorize("hasPermission(#farmId, 'ANY')")`).
  - Validar tamaño máximo (`10 MB` por archivo), MIME type y *magic bytes* (`image/jpeg`, `image/png`, `image/webp`), almacenando en `FileStoragePort` bajo la clave `tareas/{farmId}/{uuid}.{ext}` y devolviendo `{ "path": "tareas/..." }`.
- **Actualización de Estado REST (`PATCH /api/v1/tasks/{taskId}/status`):**
  - Aceptar `@RequestParam TaskStatus newStatus` y `@RequestBody(required = false) TaskStatusUpdateDto body` (con `completionNotes` y `completionImages`), preservando 100% de retrocompatibilidad con llamadas sin body desde el cliente Web.
- **Emisión WebSocket en Tiempo Real (`/topic/farms/{farmId}/tasks`):**
  - En `TaskController`, inyectar `SimpMessagingTemplate`.
  - Al crear una tarea (`POST /api/v1/tasks`) y al actualizar su estado (`PATCH /api/v1/tasks/{taskId}/status`), emitir el `TaskDto` resultante al tópico `/topic/farms/{relatedFarmId}/tasks`.

---

## 3. Plan de Implementación (Backend)
- [x] Actualizar `application.properties`, `JwtProvider.java` y agregar `POST /api/v1/auth/refresh` en `AuthController.java`.
- [x] Extender `Task.java`, `TaskJpaEntity.java`, `TaskDto.java`, `TaskRepositoryAdapter.java` y `ApplicationDtoMapper.java` con `completionNotes` y `completionImages`.
- [x] Implementar `UploadTaskImageUseCase` y actualizar `UpdateTaskStatusUseCase` en `TaskService.java`.
- [x] Actualizar `TaskController.java` con `POST /api/v1/tasks/images`, soporte de body opcional en `PATCH /api/v1/tasks/{taskId}/status` y emisión WebSocket hacia `/topic/farms/{farmId}/tasks`.
- [x] Ejecutar tests unitarios (`mvn test`) y reconstruir el contenedor Docker (`backend-azuretest`).
