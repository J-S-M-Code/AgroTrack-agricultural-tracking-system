<div align="center">

# AgroTrack — Backend Platform

**Sistema integral de seguimiento agrícola, ganadero y teledetección multiespectral**

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.0.3-6DB33F?style=for-the-badge&logo=spring-boot&logoColor=white)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL_14-PostGIS_3.3-336791?style=for-the-badge&logo=postgresql&logoColor=white)](https://postgis.net/)
[![Python](https://img.shields.io/badge/Python_3-GDAL_%2B_Rasterio-3776AB?style=for-the-badge&logo=python&logoColor=white)](https://gdal.org/)
[![Azure Storage](https://img.shields.io/badge/Azure_Blob_Storage-Azurite-0078D4?style=for-the-badge&logo=microsoftazure&logoColor=white)](https://azure.microsoft.com/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)](https://www.docker.com/)

*Arquitectura Hexagonal · API REST + WebSocket STOMP · Procesamiento Raster Asíncrono · Multi-Tenant RBAC*

[Funcionalidades](#-funcionalidades-principales) · [Stack](#-stack-tecnológico) · [Arquitectura](#-arquitectura) · [API y WebSockets](#-superficie-de-la-api-rest-y-websocket) · [Despliegue](#-inicio-rápido-y-despliegue) · [Variables de Entorno](#-variables-de-entorno)

</div>

---

## ¿Qué es AgroTrack?

**AgroTrack** es la plataforma backend encargada de centralizar la operación productiva, geoespacial y de monitoreo remoto para establecimientos agropecuarios (`AGRICULTURAL`, `LIVESTOCK` y `MIXED`).

El servicio combina una **API REST en Spring Boot 4 / Java 21**, persistencia geoespacial sobre **PostgreSQL + PostGIS**, comunicación en tiempo real mediante **WebSockets (STOMP)**, almacenamiento de objetos en **Azure Blob Storage / Azurite** mediante URLs prefirmadas (SAS) y un motor embebido en **Python + GDAL / Rasterio** para la generación de teselas (*tiles*) de mapas espectrales cargados desde drones o satélites.

---

## Funcionalidades Principales

### Gestión Multi-Tenant de Establecimientos y RBAC
- Administración de establecimientos (`farms`) con orientación productiva (`AGRICULTURAL`, `LIVESTOCK`, `MIXED`), invitación de usuarios por correo y asignación granular de roles (`UserRole`):
  - `OWNER` · `AGRONOMIST` · `FOREMAN` · `APPLICATOR` · `VETERINARIAN` · `WORKER`

### Catastro Geoespacial con PostGIS
- Modelado espacial de límites de fincas y lotes mediante Hibernate Spatial, Jackson JTS y GeoAPI.
- Clasificación de lotes por uso (`PASTURE`, `WATER_ZONE`, `HANDLING_PEN`, `FEEDING_ZONE`, `AGRICULTURAL`, `RESERVE`) y tipo de suelo (`SANDY`, `CLAYEY`, `SILTY`, `LOAMY`, `SANDY_LOAM`, `CLAY_LOAM`, `UNKNOWN`).

### Motor de Mapas Multiespectrales y Teledetección
- Soporte para índices y capas espectrales (`SpectralMapType`): `RGB`, `NDVI`, `GNDVI`, `NDRE`, `OSAVI` y `LCI`.
- Carga directa del archivo raster hacia almacenamiento de objetos mediante **URL prefirmada (SAS)** generada por el backend.
- Pipeline asíncrono en Python (`scripts/MapProcessing.py`) apoyado en `rasterio`, `numpy`, `matplotlib` y `gdal2tiles.py` para generar pirámides de teselas con ciclo de estado trazable (`PENDING` -> `PROCESSING` -> `READY` / `ERROR`), soporte de reintento y notificación en vivo vía WebSocket.

### Seguimiento Agrícola, Ganadero e IoT
- **Cultivos:** registro por lote o sin asignar, clasificación (`OILSEED`, `CEREAL`, `FORAGE`, `HORTICULTURAL`, `FRUIT`, `INDUSTRIAL`), transición de estados fenológicos (`GERMINATION` -> `VEGETATIVE_GROWTH` -> `FLOWERING` -> `MATURITY` -> `HARVESTED`) y registro de cosecha.
- **Ganadería e IoT:** gestión de animales (`BOVINE`, `BUFFALO`, `SWEEP`, `GOAT`, `PIG`, `HORSE`) y collares IoT (`AVAILABLE`, `ASSIGNED`, `MAINTENANCE`, `INACTIVE`) con endpoints dedicados para telemetría de ubicación **GPS**, nivel de **batería** y **estado operativo**.

### Operaciones de Campo, Tareas y Alertas en Tiempo Real
- Creación y seguimiento de tareas (`MAINTENANCE`, `FERTILIZATION`, `FUMIGATION`, `HARVEST`, `IRRIGATION`, `PRUNING`) con prioridad (`LOW`, `MEDIUM`, `HIGH`, `CRITICAL`) y flujo de estados (`CREATED`, `IN_PROGESS`, `FINISH`).
- Carga de imágenes de evidencia en tareas y alertas (`SYSTEM_AUTOMATIC` / `MANUAL_NOTE`, `NOTE` / `ALERT`) con geolocalización y difusión instantánea a clientes conectados por **STOMP WebSocket**.

### Seguridad y Resiliencia
- Autenticación stateless con **JWT (`jjwt`)** y soporte de renovación de sesión mediante **refresh token** (`/api/v1/auth/refresh`).
- Protección contra abuso de endpoints con **Bucket4j** (*rate limiting*), validación declarativa (`spring-boot-starter-validation`), CORS configurable por entorno y soporte de cabeceras proxy (`server.forward-headers-strategy=framework`).

---

## Stack Tecnológico

| Capa | Tecnología | Versión / Detalle |
| :--- | :--- | :--- |
| **Lenguaje y Runtime** | Java (Eclipse Temurin) | `Java 21` |
| **Framework Core** | Spring Boot | `4.0.3` (WebMVC, Validation, Mail, AMQP) |
| **Seguridad** | Spring Security + JJWT + Bucket4j | `jjwt 0.12.5` · `bucket4j-core 8.1.0` |
| **Tiempo Real** | Spring WebSocket (STOMP) | Tópicos por establecimiento |
| **Persistencia y GIS** | Spring Data JPA + Hibernate Spatial + PostgreSQL + PostGIS | `postgis/postgis:14-3.3` · `jackson-datatype-jts 1.2.10` · `geoapi 3.0.2` |
| **Almacenamiento Blob** | Azure Storage Blob SDK / Azurite | `azure-storage-blob 12.25.1` |
| **Motor Geoespacial** | Python 3 + GDAL + Rasterio + NumPy + Matplotlib | `rasterio 1.3.9` · `numpy 1.26.4` · `matplotlib 3.8.3` · `gdal2tiles.py` |
| **Productividad y Mapeo** | Lombok + MapStruct | `mapstruct 1.5.5.Final` |
| **Testing** | JUnit + Spring Security Test + Testcontainers | `testcontainers 1.19.7` (`postgresql`, `junit-jupiter`) |
| **Infraestructura** | Docker Multi-Stage + Docker Compose + Cloudflare Tunnel | `maven:3.9.6-eclipse-temurin-21-jammy` -> `eclipse-temurin:21-jre-jammy` |

---

## Arquitectura

El backend implementa **Arquitectura Hexagonal (Puertos y Adaptadores)**, separando el núcleo de negocio (`domain`) de los casos de uso (`application`) y de los detalles de transporte, persistencia o servicios externos (`infrastructure`).

```mermaid
flowchart LR
    Clients["Web / Mobile / IoT Clients"] -->|"REST API & STOMP WS"| WebAdapters["Adapters In (Controllers & GlobalExceptionHandler)"]
    WebAdapters -->|"Input Ports"| App["Application Layer (Services, DTOs & MapStruct Mappers)"]
    App -->|"Entities & Domain Rules"| Domain["Domain Core (Entities, Enums, Ports In/Out)"]
    App -->|"Output Ports"| OutAdapters["Adapters Out"]
    OutAdapters --> DB["PostgreSQL 14 + PostGIS 3.3"]
    OutAdapters --> Blob["Azure Blob Storage / Azurite"]
    OutAdapters --> Mail["SMTP Mailer"]
    OutAdapters --> TileEngine["Python 3 + Rasterio + GDAL (gdal2tiles.py)"]
```

### Estructura del Repositorio

```text
AgroTrack/
├── .github/                              # Flujos e integración continua
├── docs/specs/                           # Especificaciones técnicas de funcionalidades
├── scripts/
│   └── MapProcessing.py                  # Pipeline de procesamiento raster y generación de tiles
├── src/
│   ├── main/
│   │   ├── java/com/agrotrack/
│   │   │   ├── domain/
│   │   │   │   ├── exception/            # Excepciones de negocio
│   │   │   │   ├── model/
│   │   │   │   │   ├── entities/         # Entidades puras del dominio
│   │   │   │   │   └── enums/            # Roles, estados fenológicos, tipos espectrales, etc.
│   │   │   │   └── port/
│   │   │   │       ├── in/               # Casos de uso por módulo
│   │   │   │       └── out/              # Contratos de persistencia, storage y mensajería
│   │   │   ├── application/
│   │   │   │   ├── dto/                  # Objetos de transferencia de aplicación
│   │   │   │   ├── mapper/               # Mappers MapStruct
│   │   │   │   └── services/             # Implementación de casos de uso
│   │   │   └── infrastructure/
│   │   │       ├── config/               # Seguridad, WebSocket, CORS y configuración Spring
│   │   │       ├── security/             # Filtros JWT, detalles de usuario y rate limiting
│   │   │       └── adapters/
│   │   │           ├── in/web/           # 11 Controladores REST + DTOs + GlobalExceptionHandler
│   │   │           └── out/              # JPA/PostGIS, Azure Blob Storage, Email y Lot adapters
│   │   └── resources/
│   │       └── application.properties    # Configuración base y placeholders de entorno
│   └── test/                             # Pruebas unitarias y de integración con Testcontainers
├── Dockerfile                            # Build multi-stage Java 21 + Python venv + GDAL
├── docker-compose.yml                    # Orquestación completa (PostGIS, Azurite, Back, Front, Cloudflared)
├── pom.xml                               # Dependencias Maven y plugins de compilación
└── requirements.txt                      # Dependencias Python del motor geoespacial
```

---

## Superficie de la API REST y WebSocket

Todos los recursos HTTP están versionados bajo el prefijo `/api/v1` y manejan errores de forma centralizada mediante `GlobalExceptionHandler`.

| Módulo / Controlador | Ruta Base | Responsabilidad Principal |
| :--- | :--- | :--- |
| `AuthController` | `/api/v1/auth` | Login (`POST /login`), renovación de token (`POST /refresh`), registro y aceptación de invitaciones |
| `UserController` | `/api/v1/users` | Perfil autenticado (`/me`) y gestión de usuarios |
| `FarmController` | `/api/v1/farms` | Alta, consulta y gestión de establecimientos agropecuarios |
| `FarmUserController` | `/api/v1/farms/{farmId}/users` | Administración de miembros y roles RBAC por establecimiento |
| `LotController` | `/api/v1/lots` | Creación, edición y consulta espacial de lotes |
| `CropController` | `/api/v1` | Cultivos (`/crops/farm/{farmId}`, `/crops/unassigned`, `/crops/{id}`), siembra en lote (`POST /lots/{lotId}/crops`), estado fenológico (`PUT /crops/{cropId}/phenological-state`) y cosecha (`POST /crops/{cropId}/harvest`) |
| `AnimalController` | `/api/v1/animals` | Registro y seguimiento del rodeo por establecimiento y especie |
| `IoTCollarController` | `/api/v1/farms/{farmId}/collars` & `/api/v1/collars/{collarId}` | Gestión de collares IoT e ingesta de telemetría (`/gps`, `/battery`, `/state`) |
| `TaskController` | `/api/v1/tasks` | Gestión de tareas operativas, carga de imágenes (`POST /images`) y actualización de estado con notas/evidencia (`PATCH /{taskId}/status`) |
| `AlertController` | `/api/v1/alerts` | Registro de alertas y notas georreferenciadas con fotografías |
| `SpectralMapController` | `/api/v1/farms/{farmId}/maps` | Emisión de URL prefirmada SAS para carga raster, registro, consulta y reintento de procesamiento |

### Tópicos WebSocket (STOMP)

| Tópico | Eventos Publicados |
| :--- | :--- |
| `/topic/farms/{farmId}/tasks` | Cambios de estado y actualizaciones en tiempo real de tareas del establecimiento |
| `/topic/farms/{farmId}/maps` | Progreso y estado de procesamiento/tiling de mapas espectrales |

---

## Inicio Rápido y Despliegue

### Opción 1: Stack completo con Docker Compose

El archivo [`docker-compose.yml`](docker-compose.yml) levanta la infraestructura integrada en la red `agrotrack-net`:

| Servicio | Contenedor | Imagen / Build | Puerto Host |
| :--- | :--- | :--- | :--- |
| **PostgreSQL + PostGIS** | `agrotrack-postgres-azuretest` | `postgis/postgis:14-3.3` | `5433` -> `5432` |
| **Emulador Azure Blob** | `agrotrack-azurite-azuretest` | `mcr.microsoft.com/azure-storage/azurite` | `10000-10002` |
| **AgroTrack Backend** | `agrotrack-backend-azuretest` | Build desde `Dockerfile` | `8080` -> `8080` |
| **AgroTrack Frontend** | `agrotrack-frontend-azuretest` | Contexto `../../Front 1/front-agrotrack` (`production`) | `4200` -> `80` |
| **Cloudflare Tunnel** | `cloudflared-azuretest` | `cloudflare/cloudflared:latest` | Túnel saliente |

```bash
# Construir y levantar todos los servicios en segundo plano
docker compose up -d --build

# Seguir los logs del backend
docker compose logs -f backend-azuretest
```

> **Nota de Dockerfile:** La imagen productiva (`eclipse-temurin:21-jre-jammy`) incluye `/opt/venv` con `rasterio`, `numpy`, `matplotlib`, binarios `gdal-bin` (`/usr/bin/gdal2tiles.py`), el script `/app/scripts/MapProcessing.py` y zona horaria configurada en `America/Argentina/La_Rioja`.

### Opción 2: Ejecución local en desarrollo

**Prerrequisitos:** JDK 21, Maven 3.9+, PostgreSQL con extensión PostGIS, Azure Blob Storage o Azurite, y Python 3 con `gdal` y dependencias de `requirements.txt` si vas a procesar mapas localmente.

```bash
# 1. Instalar dependencias Python del motor raster (opcional para procesamiento de mapas)
pip install -r requirements.txt

# 2. Compilar y ejecutar pruebas
mvn test

# 3. Iniciar la aplicación Spring Boot en el puerto 8080
mvn spring-boot:run
```

---

## Variables de Entorno

Configura las credenciales y rutas externas mediante variables de entorno (nunca versionar secretos reales en el repositorio):

| Variable / Propiedad | Descripción | Valor por defecto / Ejemplo |
| :--- | :--- | :--- |
| `SPRING_DATASOURCE_URL` | Cadena JDBC de conexión a PostgreSQL/PostGIS | `jdbc:postgresql://localhost:5433/agrotrack` |
| `SPRING_DATASOURCE_USERNAME` | Usuario de la base de datos | `<DB_USER>` |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña de la base de datos | `<DB_PASSWORD>` |
| `AZURE_STORAGE_CONNECTION_STRING` | Connection string de Azure Blob Storage o Azurite | `<AZURE_CONNECTION_STRING>` |
| `AZURE_STORAGE_CONTAINER_NAME` | Nombre del contenedor para mapas e imágenes | `agrotrack-files` |
| `PYTHON_EXEC` | Binario de Python utilizado por el procesador de mapas | `python3` |
| `PYTHON_SCRIPT_PATH` | Ruta al script de procesamiento raster | `/app/scripts/MapProcessing.py` |
| `GDAL_SCRIPT_PATH` | Ruta al script `gdal2tiles.py` para generar teselas | `/usr/bin/gdal2tiles.py` |
| `CORS_ALLOWED_ORIGINS` | Orígenes permitidos para CORS (`cors.allowed-origins`) | `https://tu-dominio.com,http://localhost:4200` |

**Límites y parámetros clave en `application.properties`:**
- `server.port`: `8080`
- `spring.servlet.multipart.max-file-size`: `10MB` · `max-request-size`: `25MB`
- `jwt.expiration`: `604800000` (7 días)
