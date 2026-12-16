# Telemetry, Streaming & Deployment Guide (Member 2)

## Architecture Summary

Member 2 owns three cooperating layers isolated from Core Energy Service's PostgreSQL database (respecting the **Single Source of Truth** rule):

1. **RabbitMQ Topic-Based Event Streaming (`EnergyCommunity.messageBroker`)**
   - Uses a durable `TopicExchange` (`energy.community.topic`) with hierarchical routing keys (`energy.telemetry.meter.{houseId}`, `energy.telemetry.solar.{houseId}`, `energy.telemetry.battery.{houseId}`, `energy.market.price`, `energy.ev.proximity.{houseId}`, `energy.proposal.accepted.{houseId}`).
   - Durable consumer queues (`<queuePrefix>.<suffix>`) bind with wildcard patterns so multiple microservices can subscribe independently without competing-consumer message loss.
   - Falls back transparently to `InMemoryTelemetryEventBus` when RabbitMQ is offline (when `energy.broker.in-memory-fallback-enabled=true`).

2. **Telemetry & Optimization Business Logic (`EnergyCommunity.core.telemetry`)**
   - **Secondary Read Store:** Redis (`RedisTelemetryProjectionRepository` and `RedisTelemetryTimeSeriesRepository`) with synchronized Java in-memory fallback (`InMemoryTelemetryProjectionRepository`, `InMemoryTelemetryTimeSeriesRepository`).
   - **Core Client:** `HttpHouseConfigurationProvider` + `CachingHouseConfigurationProvider` read household metadata from Core (`/api/v1/houses/**`) and supply safe coordinate defaults (`45.7489`, `21.2087`) plus an optional demo house fallback (`DemoHouseCatalog`).
   - **Forecasts:** `DiurnalSolarRadiationProvider` + optional `OpenMeteoSolarRadiationProvider` wrapped by `FallbackSolarRadiationProvider`, paired with `TimeOfUseEnergyTariffProvider` (off-peak `<= 0.18` EUR/kWh, evening peak `>= 0.30` EUR/kWh).
   - **Simulation & Schedules:** `DefaultTelemetrySimulationService` auto-starts on a 5-second tick, delegates load/solar/battery physics to `HouseholdLoadModel`, `SolarOutputModel`, and `BatteryStateModel`, executes all five `BatteryActionType`s via `DefaultBatteryScheduleExecutionService`, and halts grid export immediately on `APPROACHING_HOME`.

3. **Standalone Runtime & Lifecycle (`EnergyCommunity.deployment`)**
   - `TelemetryServerApplication` boots exclusively under `@Profile("telemetry")` on `${TELEMETRY_SERVER_PORT:8091}` with JDBC/JPA auto-configuration excluded.
   - `DependencyHealthChecker`, `TelemetryLifecycleOrchestrator`, and `TelemetryHealthController` (`GET /health`, `GET /api/v1/telemetry/health`) coordinate startup probes and graceful shutdown.

### REST Endpoints (`/api/v1/telemetry/**` on `:8091`)

- `GET /api/v1/telemetry/houses/{houseId}/status` — Live household telemetry snapshot
- `GET /api/v1/telemetry/users/{userId}/status` — Live snapshot by owner user ID
- `GET /api/v1/telemetry/houses/status` — All active house snapshots
- `GET /api/v1/telemetry/forecasts?latitude=&longitude=` — 24h solar + tariff forecast (`400` on out-of-range coordinates)
- `GET /api/v1/telemetry/houses/{houseId}/metrics` — 24h aggregated load, peak, solar, and net energy balance (`404` if house unknown)
- `POST /api/v1/telemetry/houses/{houseId}/proximity?approaching=` — Sets EV proximity override, cancels active `SELL_TO_GRID`, and publishes `EvProximityEvent`
- `GET /api/v1/telemetry/simulation/status`, `POST /api/v1/telemetry/simulation/start?intervalSeconds=`, `POST /api/v1/telemetry/simulation/stop` — Simulator controls
- `GET /health`, `GET /api/v1/telemetry/health` — Dependency readiness (`200 OK` when `UP`/`DEGRADED`, `503` when `DOWN`)

---

## Configuration Files & Environment Variables

| Location | Scope | Purpose |
| :--- | :--- | :--- |
| `src/main/resources/application-telemetry.properties` | Spring `telemetry` profile | Server port (`8091`), JDBC/JPA exclusions, Swagger paths, RabbitMQ, Redis, Core client, forecast, simulation, and CORS mappings |
| `.env.example` | Root environment template | Ready-to-copy defaults for local runs and Docker Compose |
| `docker-compose.yml` | Container orchestration | `postgres-core`, `rabbitmq`, `redis`, `core-service` (`:8080`), `telemetry-service` (`:8091`), and optional `--profile mcp` (`:8090`) |
| `BrokerProperties` (`energy.broker.*`) | `EnergyCommunity.messageBroker.config` | RabbitMQ host, port, credentials, vhost, exchange, queue prefix, recovery interval, fallback flag |
| `TelemetryStoreProperties` (`energy.telemetry.store.*`) | `EnergyCommunity.core.telemetry.config` | Redis key prefix, forecast cache TTL, time-series retention, max in-memory samples, fallback flag |
| `TelemetryCoreClientProperties` (`energy.telemetry.core.*`) | `EnergyCommunity.core.telemetry.config` | Core base URL, HTTP timeout, cache TTL, demo fallback toggle |
| `TelemetryForecastProperties` (`energy.telemetry.forecast.*`) | `EnergyCommunity.core.telemetry.config` | Open-Meteo toggle/URL/timeout, region name, peak irradiance, time-of-use tariff tiers |
| `TelemetrySimulationProperties` (`energy.telemetry.simulation.*`) | `EnergyCommunity.core.telemetry.config` | Auto-start flag, tick interval (seconds), house refresh interval, default coordinates |
| `TelemetryWebProperties` (`energy.telemetry.web.*`) | `EnergyCommunity.core.telemetry.config` | CORS allowed origins for `/api/v1/telemetry/**` |

### Key Environment Variables

- **Server & Web:** `TELEMETRY_SERVER_PORT=8091`, `CORE_BASE_URL=http://localhost:8080`, `TELEMETRY_CORS_ALLOWED_ORIGINS=*`
- **RabbitMQ:** `RABBITMQ_HOST=localhost`, `RABBITMQ_PORT=5672`, `RABBITMQ_USERNAME=guest`, `RABBITMQ_PASSWORD=guest`, `RABBITMQ_VHOST=/`, `RABBITMQ_EXCHANGE=energy.community.topic`, `RABBITMQ_QUEUE_PREFIX=telemetry`, `RABBITMQ_FALLBACK_ENABLED=true`
- **Redis & Cache:** `REDIS_HOST=localhost`, `REDIS_PORT=6379`, `REDIS_PASSWORD=`, `TELEMETRY_REDIS_PREFIX=energy:telemetry`, `TELEMETRY_FORECAST_TTL=15m`, `TELEMETRY_TIMESERIES_RETENTION=48h`, `TELEMETRY_REDIS_FALLBACK_ENABLED=true`
- **Simulation & Forecasts:** `TELEMETRY_DEMO_FALLBACK_ENABLED=true`, `TELEMETRY_OPEN_METEO_ENABLED=false`, `TELEMETRY_SIMULATION_AUTO_START=true`, `TELEMETRY_SIMULATION_INTERVAL_SECONDS=5`

---

## Running Locally & via Docker

```bash
# Run all unit and Spring context tests
mvn -B test

# Run standalone Telemetry Server locally on port 8091
mvn -B compile dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/lib
java -cp "target/classes;target/lib/*" EnergyCommunity.deployment.TelemetryServerApplication

# Run Core + Telemetry + PostgreSQL + RabbitMQ + Redis via Docker Compose
docker compose up --build
```
