# Expense App — лабораторні роботи №1–6

Технології розроблення серверних компонентів, КПІ ім. Ігоря Сікорського.

Облік витрат на **Java 21 + Spring Boot 3**. У ЛР5 моноліт розділено на два мікросервіси, які
спілкуються синхронно через **gRPC**; зовнішнє API доповнено **JSON-RPC 2.0**. У ЛР6 обидва сервіси
інструментовано **OpenTelemetry** (трасування, метрики, JSON-логи з `trace_id`) зі стеком OTel Collector + Jaeger +
Prometheus + Grafana.

| ЛР | Зміст |
|----|-------|
| 1 | Liveness/Readiness, Docker, Docker Compose, CI |
| 2 | REST API (User / Category / Record), колекція Bruno |
| 3 | PostgreSQL, JPA/Hibernate, Flyway, валідація, варіант 2 (персональні та глобальні категорії) |
| 4 | JWT, Argon2id, RBAC (user / auditor / admin) |
| 5 | Два мікросервіси, gRPC (+ RBAC-interceptor), JSON-RPC 2.0 (+ batch), окремі БД, колекція Bruno для REST / JSON-RPC / gRPC |
| 6 | Observability: OpenTelemetry (W3C Trace Context через HTTP і gRPC), OTel Collector, Jaeger, Prometheus, Grafana Provisioning, JSON-логи з `trace_id` / `span_id` |

## Архітектура

```mermaid
flowchart LR
    Client([Клієнт / Bruno])
    subgraph US[User Service]
        UR[REST :8081<br/>/register /login /users /user]
        UG[gRPC :9090<br/>AuthService + RBAC interceptor]
    end
    subgraph ES[Expense Service]
        ER[REST :8080<br/>/category /record]
        EJ[JSON-RPC :8080/rpc]
    end
    UDB[(PostgreSQL<br/>users)]
    EDB[(PostgreSQL<br/>expenses)]

    Client -- "register / login" --> UR
    Client -- "REST + Bearer JWT" --> ER
    Client -- "JSON-RPC + Bearer JWT" --> EJ
    ER -- "gRPC: ValidateToken, GetUser" --> UG
    EJ -- "gRPC: ValidateToken, GetUser" --> UG
    UR --> UDB
    UG --> UDB
    ER --> EDB
    EJ --> EDB
```

| Сервіс | Відповідальність | Порти | БД |
|--------|------------------|-------|----|
| **user-service** | користувачі, реєстрація/вхід, видача та перевірка JWT, ролі; gRPC `AuthService` | REST `8081`, gRPC `9090` | `users` (PostgreSQL, порт хоста `5432`) |
| **expense-service** | категорії та витрати; **не знає JWT-секрету**, автентифікує запити через gRPC до User Service | REST + JSON-RPC `8080` | `expenses` (PostgreSQL, порт хоста `5433`) |
| **contract** | `proto/auth.proto` та згенеровані gRPC-stubs, спільні для обох сервісів | — | — |

Кожен сервіс має **власну базу даних** і власні міграції Flyway. Між БД немає зовнішніх ключів:
`user_id` у `categories` і `records` — це лише ідентифікатор користувача з User Service.

### Як працює запит `POST /record`

```mermaid
sequenceDiagram
    participant C as Клієнт
    participant E as Expense Service
    participant U as User Service (gRPC)
    C->>E: POST /record + Authorization: Bearer JWT
    E->>U: ValidateToken(token)
    U-->>E: is_valid, user_id, roles
    Note over E: перевірка ролі та володіння даними
    E->>U: GetUser(user_id) + metadata authorization: Bearer JWT
    Note over U: RBAC interceptor: токен і роль (user/admin)
    U-->>E: exists, role
    E-->>C: 201 Created
```

## gRPC-контракт (`proto/auth.proto`)

```proto
service AuthService {
  rpc ValidateToken (ValidateTokenRequest) returns (ValidateTokenResponse);  // публічний, токен у тілі
  rpc GetUser (GetUserRequest) returns (GetUserResponse);                    // токен у metadata, ролі user/admin
}
```

Stubs генерує Maven (модуль `contract`, `protobuf-maven-plugin`) під час збірки — окремої команди не потрібно.
У User Service увімкнено **gRPC server reflection**, тому клієнти (Bruno, `grpcurl`) можуть читати контракт без файлу.

| Метод | Хто викликає | Правила |
|-------|--------------|---------|
| `ValidateToken` | Expense Service для кожного HTTP-запиту | публічний; `is_valid = false` для зіпсованого/простроченого токена **і для токена видаленого користувача** |
| `GetUser` | Expense Service при створенні витрат/категорій | токен у metadata `authorization: Bearer <jwt>`; дозволено ролям `user`, `admin`; `user` може питати лише про себе |

### gRPC-interceptor авторизації (`RbacServerInterceptor`)

Таблиця «метод → дозволені ролі» (`GrpcServerLifecycle.METHOD_ROLES`):

```java
Map.of("auth.AuthService/GetUser", Set.of("user", "admin"));   // ValidateToken відсутній = публічний
```

Interceptor читає `authorization` з metadata, перевіряє підпис і термін токена, звіряє роль із таблицею:

| Ситуація | gRPC-статус |
|----------|-------------|
| немає токена в metadata / токен невалідний або прострочений | `UNAUTHENTICATED` |
| токен валідний, але роль не дозволена (наприклад, `auditor`) | `PERMISSION_DENIED` |

Помилки gRPC Expense Service перетворює на HTTP: `UNAUTHENTICATED` → 401, `PERMISSION_DENIED` → 403,
`UNAVAILABLE` / `DEADLINE_EXCEEDED` (User Service недоступний) → **503** `{"error":"service_unavailable"}`.
Усі gRPC-виклики мають таймаут (за замовчуванням 3 с).

## JSON-RPC 2.0 (`POST /rpc`, Expense Service)

Автентифікація така сама, як для REST: `Authorization: Bearer <jwt>`. Ті самі сервіси й **ті самі правила ролей**.

| Метод | Параметри (за іменем) | Результат |
|-------|-----------------------|-----------|
| `create_record` | `category_id`, `amount`, `user_id?`, `created_at?` | `{"record_id": 101, "status": "created"}` |
| `get_record` | `record_id` | об'єкт запису |
| `list_records` | `user_id?`, `category_id?` (хоча б один) | масив записів |
| `delete_record` | `record_id` | `{"record_id": 101, "status": "deleted"}` |
| `list_categories` | `user_id?` | масив категорій |
| `create_category` | `name`, `user_id?` | об'єкт категорії |

Приклад запиту та відповіді:

```json
{"jsonrpc": "2.0", "method": "create_record", "params": {"user_id": 1, "category_id": 3, "amount": 100.50}, "id": 1}
```
```json
{"jsonrpc": "2.0", "result": {"record_id": 101, "status": "created"}, "id": 1}
```

**Batch** — масив запитів, повертається масив відповідей (одна на кожен запит з `id`):

```json
[
  {"jsonrpc": "2.0", "method": "create_record", "params": {"category_id": 3, "amount": 5}, "id": 1},
  {"jsonrpc": "2.0", "method": "list_categories", "params": {}, "id": 2},
  {"jsonrpc": "2.0", "method": "unknown", "params": {}, "id": "three"}
]
```

**Notification** — запит без `id`: виконується, але відповіді немає (запит із самих notifications → `204 No Content`).

| Код | Значення |
|-----|----------|
| `-32700` | Parse error (некоректний JSON) |
| `-32600` | Invalid Request (немає `jsonrpc: "2.0"`, `method` не рядок, порожній batch, не об'єкт у batch) |
| `-32601` | Method not found |
| `-32602` | Invalid params (валідація; подробиці в `error.data`) |
| `-32603` | Internal error |
| `-32001` / `-32002` / `-32003` / `-32004` | unauthorized / service unavailable / forbidden / not found (застосункові) |

Помилки JSON-RPC повертаються всередині відповіді з HTTP 200. HTTP 401 означає, що токена немає або він недійсний.

## Безпека та ролі

Реєстрація та вхід — у User Service (`POST /register`, `POST /login`, JWT HS256, паролі Argon2id).
JWT підписує **лише User Service**; Expense Service перевіряє токен через gRPC.

| Дія | user | auditor | admin |
|-----|------|---------|-------|
| `GET /users`, профіль будь-якого користувача | 403 / лише свій (чужий 404) | читання | повний доступ |
| Видалення користувачів, зміна ролей (`DELETE /user/{id}`, `PUT /user/{id}/role`) | 403 | 403 | повний доступ |
| Глобальні категорії: створення/видалення | 403 | 403 | повний доступ |
| Персональні категорії: створення/видалення | свої (чужі 404) | 403 | будь-які |
| Перегляд категорій | глобальні + свої | глобальні; з `user_id` — ще персональні цього користувача | так само |
| Витрати: створення | свої | 403 | будь-які |
| Витрати: перегляд / фільтрація | лише свої (чужі 404) | усі | усі |
| Витрати: видалення | лише свої (чужі 404) | 403 | будь-які |

403 — недостатньо прав (`{"error":"forbidden"}`); 404 — чужі дані для ролі `user`; 401 — немає/недійсний токен.
Перший адміністратор створюється User Service зі змінних `ADMIN_NAME` / `ADMIN_PASSWORD`
(за замовчуванням `admin` / `Admin12345!` — **змініть поза локальною розробкою**).

## Запуск через Docker Compose

Потрібно: Docker 20.10+ з Compose v2.

```bash
git clone https://github.com/yakubinoleksandr/TSC.git
docker compose up --build -d
docker compose ps        # user-db, expense-db, user-service, expense-service — healthy
```

Compose піднімає чотири контейнери: дві бази PostgreSQL і два сервіси. `expense-service` стартує після того,
як `user-service` стане `healthy`. Параметри — у `.env` (приклад: `.env.example`):

| Змінна | За замовчуванням |
|--------|------------------|
| `JWT_SECRET_KEY` | `dev-only-insecure-secret-change-me-0123456789` (**змініть**, ≥ 32 символи; потрібен лише User Service) |
| `JWT_TTL_MINUTES` | `60` |
| `ADMIN_NAME` / `ADMIN_PASSWORD` | `admin` / `Admin12345!` |
| `USER_SERVICE_PORT` / `USER_GRPC_PORT` / `EXPENSE_SERVICE_PORT` | `8081` / `9090` / `8080` |
| `USER_DB_*` / `EXPENSE_DB_*` | `users` / `expenses` (імена, користувачі, паролі); порти `5432` / `5433` |

> Якщо ви раніше запускали версію з однією базою (ЛР1–4), виконайте `docker compose down -v` — тепер дві окремі бази й нові томи.

Перевірка (PowerShell):

```powershell
Invoke-RestMethod http://localhost:8081/healthz/ready     # User Service
Invoke-RestMethod http://localhost:8080/healthz/ready     # Expense Service

$base = "http://localhost:8081"
$cred = @{ name = "admin"; password = "Admin12345!" } | ConvertTo-Json
$token = (Invoke-RestMethod -Method Post -Uri "$base/login" -ContentType "application/json" -Body $cred).access_token
$h = @{ Authorization = "Bearer $token" }

Invoke-RestMethod -Uri "http://localhost:8080/category" -Headers $h            # REST (Expense Service)
$rpc = '[{"jsonrpc":"2.0","method":"list_categories","params":{},"id":1}]'
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/rpc" -Headers $h -ContentType "application/json" -Body $rpc
```

bash:

```bash
TOKEN=$(curl -s -X POST localhost:8081/login -H 'Content-Type: application/json' \
  -d '{"name":"admin","password":"Admin12345!"}' | sed 's/.*"access_token":"\([^"]*\)".*/\1/')
curl -s localhost:8080/category -H "Authorization: Bearer $TOKEN"
curl -s -X POST localhost:8080/rpc -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","method":"list_categories","params":{},"id":1}'
grpcurl -plaintext -d '{"token":"'$TOKEN'"}' localhost:9090 auth.AuthService/ValidateToken
```

> **Узгодженість даних між сервісами.** Видалення користувача в User Service **не видаляє** його категорії та витрати
> в Expense Service (різні БД). Токен видаленого користувача одразу перестає працювати (`ValidateToken` перевіряє існування),
> а його старі записи лишаються в базі витрат. Каскадне очищення (подія/saga) в межах цієї роботи не реалізовано.

## Observability (ЛР6): OpenTelemetry, Jaeger, Prometheus, Grafana

```mermaid
flowchart LR
    Client([Клієнт / Bruno])
    subgraph App[Мікросервіси + OpenTelemetry Java agent]
        ES[Expense Service<br/>REST / JSON-RPC]
        US[User Service<br/>REST + gRPC]
    end
    EDB[(expenses DB)]
    UDB[(users DB)]
    OC[OTel Collector<br/>OTLP :4317 / :4318]
    J[Jaeger UI :16686]
    P[Prometheus :9091]
    G[Grafana :3000<br/>provisioning]

    Client -- "HTTP (+ traceparent)" --> ES
    ES -- "gRPC + metadata traceparent" --> US
    ES --> EDB
    US --> UDB
    ES -- "OTLP: traces, metrics" --> OC
    US -- "OTLP: traces, metrics" --> OC
    OC -- "traces (OTLP)" --> J
    OC -- "metrics :8889" --> P
    P --> G
    J --> G
```

### Як влаштовано

| Що | Реалізація |
|----|------------|
| Ініціалізація OTel (аналог `telemetry.py`) | **OpenTelemetry Java agent** `2.10.0` (`-javaagent` у Dockerfile). Він створює `TracerProvider` + `BatchSpanProcessor` + OTLP span exporter, `MeterProvider` + `PeriodicExportingMetricReader` + OTLP metric exporter і ресурс `service.name` зі змінних `OTEL_*` у `docker-compose.yaml`. Jar агента кладе в `target/otel/` `maven-dependency-plugin` |
| Автоінструментування | Spring MVC (серверні HTTP-спани), gRPC клієнт і сервер, JDBC / Hibernate, JVM-метрики |
| W3C Trace Context | `OTEL_PROPAGATORS=tracecontext,baggage`. Expense Service додає `traceparent` у **gRPC metadata** кожного виклику `ValidateToken` / `GetUser`; User Service продовжує той самий trace. Вхідний HTTP-заголовок `traceparent` від клієнта теж підхоплюється |
| Бізнес-спани | `TelemetryConfig` (бін `Tracer` з `GlobalOpenTelemetry`), спани `ExpenseRecordService.create`, `AuthService.login`, `AuthService.register` з атрибутами (`expense.amount`, `expense.category_id`, `enduser.id`, `auth.result`…), атрибути `auth.token.valid` на gRPC-спанах |
| Кастомні метрики | `ExpenseMetrics`, `UserMetrics` — OTel **Counter** і **Histogram** (таблиця нижче) |
| JSON-логи | `logback-spring.xml` + `logstash-logback-encoder`; `TraceContextJsonProvider` (аналог `OTelTraceContextFilter`) додає `trace_id` і `span_id` у кожен рядок (`"0"` поза трасою) |
| Collector | `monitoring/otel-collector/otel-collector-config.yaml`: OTLP → `otlp/jaeger` (traces), `prometheus` :8889 (metrics) |
| Grafana Provisioning | `monitoring/grafana/provisioning/dashboards/dashboards.yaml` (provider), `monitoring/grafana/dashboards/expense-platform.json` (дашборд), `monitoring/grafana/provisioning/datasources/datasources.yaml` (Prometheus + Jaeger) — монтуються у `docker-compose.yaml` |

> Експортер `jaeger` із шаблону завдання видалено з OTel Collector (v0.85+). Jaeger приймає OTLP напряму,
> тому трасування йдуть через експортер `otlp/jaeger` на `jaeger:4317`.

Без агента (тести, `mvn spring-boot:run`) `GlobalOpenTelemetry` — no-op: код працює, просто нічого не експортує.

### Запуск і адреси

```bash
docker compose up --build -d
docker compose ps    # + otel-collector, jaeger, prometheus, grafana
```

| Сервіс | URL |
|--------|-----|
| Jaeger UI | http://localhost:16686 |
| Prometheus | http://localhost:9091 (порт хоста 9091, бо 9090 зайнятий gRPC User Service) |
| Grafana | http://localhost:3000 (`admin` / `admin`, анонімний перегляд увімкнено); дашборд **Expense Platform — Observability (LR6)** відкривається як домашній |
| Метрики Collector (сирі) | http://localhost:8889/metrics |

### Перевірка наскрізного трасування

```bash
TOKEN=$(curl -s -X POST localhost:8081/login -H 'Content-Type: application/json' \
  -d '{"name":"admin","password":"Admin12345!"}' | sed 's/.*"access_token":"\([^"]*\)".*/\1/')

# власний trace id у заголовку W3C traceparent: 00-<trace-id>-<parent-span-id>-01
curl -s -X POST localhost:8080/record -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -H 'traceparent: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01' \
  -d '{"category_id": 1, "amount": 250.00}'
```

У Jaeger UI знайдіть trace `4bf92f3577b34da6a3ce929d0e0e4736` (поле *Trace ID* угорі). Дерево спанів:

```
expense-service  POST /record
├─ expense-service  auth.AuthService/ValidateToken            (gRPC client)
│  └─ user-service  auth.AuthService/ValidateToken            (gRPC server, той самий trace_id)
│     └─ user-service  SELECT users                           (JDBC)
└─ expense-service  ExpenseRecordService.create               (бізнес-спан)
   ├─ expense-service  auth.AuthService/GetUser               (gRPC client)
   │  └─ user-service  auth.AuthService/GetUser               (gRPC server)
   │     └─ user-service  SELECT users
   ├─ expense-service  SELECT categories
   └─ expense-service  INSERT records
```

Той самий `trace_id` є в JSON-логах обох сервісів:

```bash
docker compose logs expense-service user-service | grep 4bf92f3577b34da6a3ce929d0e0e4736
```

```json
{"@timestamp":"2026-12-09T17:40:12.345+01:00","@version":"1","message":"Expense record created record_id=7 user_id=1 category_id=1 amount=250.00","logger_name":"ua.kpi.expenses.expense.ExpenseRecordService","thread_name":"http-nio-8080-exec-3","level":"INFO","level_value":20000,"record_id":7,"user_id":1,"category_id":1,"amount":250.00,"service":"expense-service","trace_id":"4bf92f3577b34da6a3ce929d0e0e4736","span_id":"a1b2c3d4e5f60718"}
```

### Метрики

Кастомні (OTel API → Collector → Prometheus):

| OTel інструмент | Тип | Ім'я в Prometheus | Атрибути |
|-----------------|-----|-------------------|----------|
| `expense.records.created` | Counter | `expense_records_created_total` | `category_scope` (global / personal) |
| `expense.record.amount` | Histogram | `expense_record_amount_bucket` / `_sum` / `_count` | `category_scope` |
| `expense.records.deleted` | Counter | `expense_records_deleted_total` | — |
| `expense.categories.created` | Counter | `expense_categories_created_total` | `category_scope` |
| `users.registrations` | Counter | `users_registrations_total` | — |
| `users.logins` | Counter | `users_logins_total` | `result` (success / failure) |
| `users.login.duration` | Histogram, с | `users_login_duration_seconds_bucket` / `_sum` / `_count` | `result` |
| `users.token.validations` | Counter | `users_token_validations_total` | `valid` |

Технічні (агент): `http_server_request_duration_seconds_*`, `rpc_client_duration_milliseconds_*`,
`rpc_server_duration_milliseconds_*`, `jvm_memory_used_bytes`, `jvm_cpu_recent_utilization_ratio` тощо.
Мітка `job` = `service.name` (`user-service` / `expense-service`).

Приклади PromQL:

```promql
sum by (category_scope) (rate(expense_records_created_total[5m]))
histogram_quantile(0.95, sum by (le) (rate(expense_record_amount_bucket[5m])))
histogram_quantile(0.95, sum by (le, rpc_method) (rate(rpc_client_duration_milliseconds_bucket[5m])))
```

### Grafana Provisioning

Дашборд зберігається як JSON у репозиторії й імпортується під час старту Grafana — нічого не потрібно клацати вручну.
Щоб змінити дашборд: відредагуйте його в UI → *Share → Export → Save to file* → замініть
`monitoring/grafana/dashboards/expense-platform.json` → `docker compose restart grafana`.

```yaml
# docker-compose.yaml (фрагмент)
grafana:
  volumes:
    - ./monitoring/grafana/provisioning/dashboards:/etc/grafana/provisioning/dashboards
    - ./monitoring/grafana/dashboards:/etc/grafana/provisioning/dashboards/json_dashboards
    - ./monitoring/grafana/provisioning/datasources:/etc/grafana/provisioning/datasources
```

Панелі: бізнес (кількість і сума витрат, p50/p95 сум, входи за результатом, тривалість входу, перевірки токенів) і технічні
(HTTP RPS / p95 / 4xx-5xx, gRPC Expense → User p95, gRPC-сервер за статусом, JVM heap / CPU). Посилання на Jaeger — у шапці.

## REST API

### User Service (`:8081`)

| Метод | Маршрут | Опис | Коди |
|-------|---------|------|------|
| POST | `/register` | `{"name","password"}` | 201 / 400 / 409 |
| POST | `/login` | -> `{"access_token","token_type","expires_in"}` | 200 / 400 / 401 |
| GET | `/users` | список (auditor, admin) | 200 / 401 / 403 |
| GET | `/user/{id}` | профіль | 200 / 401 / 404 |
| PUT | `/user/{id}/role` | `{"role": "auditor"}` (admin) | 200 / 400 / 403 / 404 |
| DELETE | `/user/{id}` | видалити користувача (admin) | 204 / 403 / 404 |
| GET | `/healthz/live`, `/healthz/ready` | публічні | 200 / 503 |

### Expense Service (`:8080`)

| Метод | Маршрут | Опис | Коди |
|-------|---------|------|------|
| GET | `/category[?user_id=X]` | видимі категорії | 200 / 400 |
| POST | `/category/global` | глобальна категорія (admin) | 201 / 400 / 403 |
| POST | `/category` | персональна (`user_id` необов'язковий) | 201 / 400 / 403 / 404 |
| DELETE | `/category/{id}` | видалити (з записами) | 204 / 403 / 404 |
| POST | `/record` | створити витрату (`user_id` необов'язковий) | 201 / 400 / 403 / 404 |
| GET | `/record/{id}` | витрата за id | 200 / 404 |
| DELETE | `/record/{id}` | видалити витрату | 204 / 403 / 404 |
| GET | `/record?user_id=X&category_id=Y` | фільтр (хоча б один параметр) | 200 / 400 / 404 |
| POST | `/rpc` | JSON-RPC 2.0 (single / batch) | 200 / 204 / 401 |
| GET | `/healthz/live`, `/healthz/ready` | публічні | 200 / 503 |

Усі інші ендпоінти потребують `Authorization: Bearer <token>`. Помилки: `{"error": "...", "message": "..."}`.

## Збірка та тести

Потрібно: JDK 21, Maven 3.9+, Docker (для тестів — Testcontainers).

```bash
mvn verify                       # stubs з proto + Checkstyle + тести всіх модулів
mvn -pl user-service -am verify  # лише User Service (і contract)
mvn -pl expense-service -am verify
```

| Модуль | Тести |
|--------|-------|
| user-service | `UserMetricsTest`, `TraceContextJsonProviderTest` (OTel SDK in-memory); `PasswordHashingTest`, `JwtServiceTest`, `HealthControllerUnitTest` (модульні); `AuthApiTest`, `UserRbacTest`, `HealthControllerTest` (REST end-to-end); **`AuthGrpcTest`** — справжній gRPC-канал: ValidateToken, GetUser, interceptor (`UNAUTHENTICATED`, `PERMISSION_DENIED`) |
| expense-service | `ExpenseMetricsTest`, `TraceContextJsonProviderTest` (OTel SDK in-memory); `TokenAuthenticationFilterTest`, `UserServiceClientTest`, `HealthControllerUnitTest` (модульні, без БД); `CategoryApiTest`, `RecordApiTest`, `RbacTest`, `AuthenticationTest`, **`JsonRpcTest`** (single, batch, notification, усі коди помилок), `HealthControllerTest` |

Для Expense Service User Service підміняє `FakeUserService` — справжній gRPC-сервер у тесті, який перевіряє, що токен
передається в metadata. Тому тести кожного сервісу незалежні один від одного. Жодних Mockito-моків (сумісно з новими JDK).

## Колекція Bruno

`bruno_collection/` (OpenCollection YAML, Bruno 3.0+; змінні середовища `local`: `userServiceUrl`, `expenseServiceUrl`, `grpcUrl`).

1. `Open Collection` -> `bruno_collection/`; середовище **local**.
2. Запустіть стек (`docker compose up --build -d`) і виконайте колекцію через Runner.
3. Порядок папок: Health -> Auth -> Users -> Categories -> Records -> Auditor and RBAC -> **JSON-RPC** -> **gRPC** -> Cleanup.
   Токени (`userToken`, `otherToken`, `adminToken`, `auditorToken`) та id зберігаються у змінні автоматично.

Папка **JSON-RPC**: `create_record`, `get_record`, `list_*`, `create_category`, **batch** (3 виклики),
notification (204), batch із notification, parse error, invalid request, method not found, invalid params,
порожній batch, `-32003` для auditor, запит без токена (401).

Папка **gRPC**: `ValidateToken` (валідний / невалідний), `GetUser` (сам себе, без токена, auditor, admin, чужий користувач).
gRPC-запити посилаються на `../proto/auth.proto`; сервер також підтримує reflection, тож у Bruno можна завантажити
контракт з нього. Для gRPC-запитів у файлах описано очікуваний результат у розділі `docs`.

## Структура репозиторію

```
.
├── proto/auth.proto                 # gRPC-контракт
├── contract/                        # генерація stubs (protobuf-maven-plugin)
├── user-service/                    # REST :8081 + gRPC :9090, БД users
│   └── src/main/java/ua/kpi/users/{auth,user,security,grpc,common,health,observability}
├── expense-service/                 # REST + JSON-RPC :8080, БД expenses
│   └── src/main/java/ua/kpi/expenses/{category,expense,client,security,rpc,common,health,observability}
├── bruno_collection/
├── config/checkstyle.xml
├── monitoring/
│   ├── otel-collector/otel-collector-config.yaml
│   ├── prometheus/prometheus.yml
│   └── grafana/
│       ├── provisioning/dashboards/dashboards.yaml
│       ├── provisioning/datasources/datasources.yaml
│       └── dashboards/expense-platform.json
├── docker-compose.yaml              # 2 × PostgreSQL + 2 сервіси + otel-collector, jaeger, prometheus, grafana
├── .github/workflows/ci.yml
└── pom.xml                          # агрегатор: contract, user-service, expense-service
```

## CI

`.github/workflows/ci.yml` на `push` / `pull_request` у `main` / `master`:

1. **build-and-test**: `mvn -B verify` — генерація gRPC-stubs, Checkstyle усіх модулів, модульні та end-to-end тести
   (PostgreSQL через Testcontainers); звіти Surefire завантажуються як artifact.
2. **docker**: `docker compose config`, збірка образів, запуск усього стеку, smoke-тест: login адміна в User Service ->
   `GET /category` і JSON-RPC batch в Expense Service з тим самим токеном -> 401 без токена.
   Далі перевірка observability: у Jaeger є trace `GET /category` зі спанами **обох** сервісів, у Prometheus —
   метрика `users_logins_total`, у Grafana — дашборд з provisioning, у логах Expense Service — JSON із `trace_id`.
