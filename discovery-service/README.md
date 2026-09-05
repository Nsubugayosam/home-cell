# discovery-service

Home Cell's service registry. Wraps Netflix Eureka Server so the other backend services
(`api-gateway`, `authentication-service`, and — once built — `cell-service`, `membership-service`,
`matching-service`, `notification-service`, `audit-service`) can register themselves and be found by
logical name (`lb://SERVICE-NAME`) instead of static host lists.

## Responsibilities

- Hosts the Eureka registry server.
- Accepts service registrations from backend clients and serves discovery metadata back to them.
- Exposes registry health via Spring Boot Actuator.

This service owns no database, no Kafka topics, and no business logic — it is pure infrastructure.
Per Home Cell's backend architecture, Eureka exists only to support `api-gateway` routing; services
must not use it to make direct REST calls to one another (that's what Kafka is for).

## Project structure

```
src/main/java/com/nilechainlabs/discovery/
  DiscoveryServiceApplication.java   - @EnableEurekaServer entry point
  config/SecurityConfig.java         - locks down /actuator/loggers only; everything else is open
  security/JwtAuthenticationConverterFactory.java
```

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `DISCOVERY_PORT` | `8761` | HTTP port |
| `JWT_SECRET` | *(required)* | Shared HS512 secret used to validate the token gating `/actuator/loggers` |
| `APP_LOG_LEVEL` | `DEBUG` | Log level for `com.nilechainlabs` packages |

`eureka.client.register-with-eureka` and `eureka.client.fetch-registry` are both `false` — this
service is the registry, not a client of it.

## Endpoints

Eureka's registration/discovery REST API and dashboard are framework-provided. Management endpoints
(`health`, `info`, `metrics`, `prometheus`, `loggers`) are exposed via Actuator; `/actuator/loggers/**`
requires the `SYSTEM_CONFIG:VIEW` authority, everything else (including the Eureka client API, which
never presents a platform JWT) is open.

## Running locally

```bash
mvn spring-boot:run
```

## Testing

```bash
mvn clean verify
```

Covers: application context boot, the security filter chain (log-level endpoint gated, health/
prometheus public), and a real HTTP register → discover → deregister round trip against Eureka's
own REST API.
