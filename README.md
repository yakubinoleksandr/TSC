# expense-app — Лабораторна робота №1

Технології розроблення серверних компонентів, КПІ ім. Ігоря Сікорського.

Мінімальний веб-застосунок на **Java 21 + Spring Boot 3** з системними ендпоінтами
Liveness/Readiness, контейнеризацією (Docker, Docker Compose) та CI на GitHub Actions.

## Стек

| Компонент | Інструмент |
|-----------|------------|
| Мова / фреймворк | Java 21, Spring Boot 3.3.5 |
| Керування залежностями | Maven (`pom.xml`, версії зафіксовано) |
| Лінтер | Checkstyle (`config/checkstyle.xml`) |
| Тести | JUnit 5 + MockMvc |
| Контейнеризація | Docker (multi-stage), Docker Compose |
| CI | GitHub Actions |

## API

### `GET /healthz/live` — Liveness probe
Повертає `200 OK`:
```json
{ "status": "alive", "timestamp": "2026-11-28T10:15:30.123456Z" }
```

### `GET /healthz/ready` — Readiness probe
Повертає `200 OK` (на етапі Lab 1 БД ще не підключена):
```json
{ "status": "ready", "database": "not_connected_yet", "timestamp": "2026-11-28T10:15:30.123456Z" }
```

`timestamp` — поточний час UTC у форматі ISO-8601.

## Запуск через Docker Compose

Потрібно: Docker 20.10+ з плагіном Compose v2.

```bash
git clone https://github.com/yakubinoleksandr/TSC.git
docker compose up --build -d
```

Перевірка:

```bash
curl http://localhost:8080/healthz/live
curl http://localhost:8080/healthz/ready
docker compose ps        # статус контейнера має бути "healthy"
```

Логи та зупинка:

```bash
docker compose logs -f app
docker compose down
```

Якщо порт 8080 зайнятий, змініть зовнішній порт:

```bash
APP_PORT=9090 docker compose up --build -d
curl http://localhost:9090/healthz/live
```

## Локальний запуск без Docker

Потрібно: JDK 21 та Maven 3.9+.

```bash
mvn spring-boot:run          # запуск застосунку на :8080
mvn verify                   # лінтер + тести + збірка jar
mvn checkstyle:check         # лише лінтер
```

## Структура проєкту

```
.
├── .github/workflows/ci.yml        # CI: lint, tests, docker build, compose config
├── config/checkstyle.xml           # правила лінтера
├── src/main/java/ua/kpi/expenses/
│   ├── Application.java
│   ├── ClockConfig.java
│   └── health/                     # HealthController, HealthResponse
├── src/test/java/...               # тести ендпоінтів
├── Dockerfile                      # multi-stage (Maven -> JRE alpine, non-root)
├── docker-compose.yaml
└── pom.xml
```

## CI

Workflow `.github/workflows/ci.yml` запускається при `push` та `pull_request` у `main`/`master`:
1. Checkstyle; 2. `mvn verify` (тести); 3. `docker build`; 4. `docker compose config`;
5. smoke-тест: підняття контейнера та запит до `/healthz/ready`.

## Архітектурна примітка

- **Liveness** — чи живий процес; за провалу оркестратор перезапускає контейнер.
- **Readiness** — чи можна направляти трафік; у наступних роботах повертатиме 503, поки
  залежності (БД) недоступні.
