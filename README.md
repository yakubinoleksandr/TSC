# expense-app

Технології розроблення серверних компонентів, КПІ ім. Ігоря Сікорського.

Веб-застосунок обліку витрат на **Java 21 + Spring Boot 3** з PostgreSQL.

| ЛР | Зміст |
|----|-------|
| 1 | Liveness/Readiness, Docker, Docker Compose, CI (GitHub Actions) |
| 2 | RESTful API для User / Category / Record (in-memory), колекція Bruno |
| 3 | PostgreSQL, ORM (JPA/Hibernate), міграції (Flyway), валідація, індивідуальне завдання |
| 4 | Аутентифікація JWT, паролі Argon2id, рольова модель RBAC (user / auditor / admin), тести та CI |

## Розрахунок варіанта індивідуального завдання (ЛР3)

Формула: **V = (N % 3) + 1**, де N — порядковий номер студента у списку групи
(залікової книжки немає).

- N = 25
- 25 % 3 = 1 (25 = 3·8 + 1)
- **V = 1 + 1 = 2**

Варіант 2 — **«Персональні та глобальні категорії»**:
глобальні категорії (`user_id = NULL`) видимі всім; персональні містять `user_id` і доступні
для перегляду та вибору лише їхньому власнику.

### Як варіант реалізовано

| Вимога | Реалізація |
|--------|-----------|
| Глобальна категорія | `POST /category` без `user_id` → `user_id = NULL` у БД |
| Персональна категорія | `POST /category` з `user_id` → категорія належить користувачу (404, якщо користувача немає) |
| Перегляд | `GET /category` — лише глобальні; `GET /category?user_id=X` — глобальні + персональні користувача X |
| Вибір у витраті | `POST /record`: якщо категорія персональна й належить іншому користувачу → `403 Forbidden` (`{"error":"forbidden", ...}`) |
| Каскад | видалення користувача видаляє його персональні категорії та записи (`ON DELETE CASCADE`) |

Seed-міграція додає три глобальні категорії: `Food`, `Transport`, `Entertainment`.

## Стек

| Компонент | Інструмент |
|-----------|------------|
| Мова / фреймворк | Java 21, Spring Boot 3.3.5 |
| БД | PostgreSQL 16 |
| ORM | Spring Data JPA (Hibernate), зв'язки `@ManyToOne` + `@OnDelete(CASCADE)` |
| Міграції | Flyway (`src/main/resources/db/migration`) |
| Автентифікація | Spring Security (stateless), Access JWT (HS256, Nimbus) |
| Паролі | Argon2id (`Argon2PasswordEncoder`, Bouncy Castle) |
| Авторизація | RBAC: ролі `user`, `auditor`, `admin` |
| Валідація | Jakarta Bean Validation (DTO та сутності), єдиний формат помилок |
| Лінтер | Checkstyle (`config/checkstyle.xml`) |
| Тести | JUnit 5, MockMvc, Testcontainers (PostgreSQL) |
| Контейнеризація | Docker (multi-stage), Docker Compose |
| CI | GitHub Actions |
| Тестування API | Bruno (`bruno_collection/`) |

## База даних і міграції

Схема керується лише міграціями Flyway; Hibernate працює в режимі `ddl-auto=validate`
(застосунок не запуститься, якщо сутності не відповідають схемі). Міграції застосовуються
автоматично при старті застосунку.

| Файл | Зміст |
|------|-------|
| `V1__create_base_schema.sql` | таблиці `users`, `categories`, `records`, зовнішні ключі з `ON DELETE CASCADE`, індекси |
| `V2__add_category_owner.sql` | `categories.user_id` (NULL = глобальна категорія) — варіант 2 |
| `V3__seed_global_categories.sql` | початкові глобальні категорії |
| `V4__add_authentication.sql` | `users.password_hash`, `users.role`, унікальне ім'я (без урахування регістру); наявні користувачі отримують роль `user` і невалідний хеш (`!`) — вони не можуть увійти, поки не зареєструються заново |

Дані зберігаються у docker-volume `pgdata` і переживають перезапуск контейнерів.

## Валідація

- Вхідні JSON-схеми (DTO): `CreateUserRequest`, `CreateCategoryRequest`, `CreateRecordRequest`
  (`name` не порожнє й ≤ 100 символів, `amount` > 0 і ≤ 2 знаки після коми, `user_id`/`category_id` > 0, ...).
- Відповіді API формуються окремими DTO (`UserResponse`, `CategoryResponse`, `ExpenseRecordResponse`) —
  JPA-сутності назовні не виходять.
- Сутності JPA також мають обмеження (`@NotBlank`, `@NotNull`, `@Positive`, `@Size`), а в БД —
  `NOT NULL`, `CHECK (amount > 0)`, зовнішні ключі.
- Усі помилки — HTTP 400 у форматі `{"error": "invalid_request", "message": "..."}`;
  некоректний JSON, нечисловий параметр чи id теж дають 400.

## Автентифікація та безпека (ЛР4)

### Реєстрація та вхід

**Windows PowerShell** (`curl` там — псевдонім `Invoke-WebRequest`, а лапки в JSON для `curl.exe` ламаються,
тому використовуйте `Invoke-RestMethod`):

```powershell
$base = "http://localhost:8080"
$cred = @{ name = "olena"; password = "Passw0rd!123" } | ConvertTo-Json

# 1. реєстрація (роль за замовчуванням: user)
Invoke-RestMethod -Method Post -Uri "$base/register" -ContentType "application/json" -Body $cred

# 2. вхід -> Access JWT
$token = (Invoke-RestMethod -Method Post -Uri "$base/login" -ContentType "application/json" -Body $cred).access_token

# 3. запити до API з токеном
Invoke-RestMethod -Uri "$base/category" -Headers @{ Authorization = "Bearer $token" }
```

**Linux / macOS (bash):**

```bash
curl -X POST localhost:8080/register -H 'Content-Type: application/json' -d '{"name":"olena","password":"Passw0rd!123"}'
curl -X POST localhost:8080/login    -H 'Content-Type: application/json' -d '{"name":"olena","password":"Passw0rd!123"}'
# {"access_token":"eyJ...","token_type":"Bearer","expires_in":3600}
curl localhost:8080/category -H "Authorization: Bearer <access_token>"   # підставте справжній токен
```

| Ендпоінт | Опис | Коди |
|----------|------|------|
| `POST /register` | `{"name","password"}`; ім'я унікальне (без урахування регістру), пароль 8–128 символів | 201 / 400 / 409 |
| `POST /login` | `{"name","password"}` -> `{"access_token","token_type","expires_in"}` | 200 / 400 / 401 |

### Зберігання паролів

Паролі хешуються **Argon2id** (`Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`) з випадковою сіллю;
у БД лежить лише хеш (`users.password_hash`), у відповідях API його немає. Під час входу для неіснуючого
логіна виконується фіктивна перевірка хешу, щоб час відповіді не видавав, які логіни існують.

### JWT

- Алгоритм HS256, секрет з змінної `JWT_SECRET_KEY` (мінімум 32 символи, застосунок не стартує з коротшим).
- Claims: `sub` (id користувача), `name`, `roles` (наприклад `["admin"]`), `iat`, `exp`, `iss`.
- Час життя: `JWT_TTL_MINUTES` (за замовчуванням 60).
- Відсутній, пошкоджений, підроблений чи прострочений токен -> **401 Unauthorized**
  `{"error":"unauthorized","message":"..."}` із заголовком `WWW-Authenticate: Bearer`.
- Роль береться з токена, тому після зміни ролі користувач має увійти знову, щоб отримати новий токен.

### Рольова модель та матриця доступів

| Ресурс / Дія | Ендпоінт | user | auditor | admin |
|--------------|----------|------|---------|-------|
| Реєстрація та логін | `POST /register`, `POST /login` | публічний | публічний | публічний |
| Системний стан | `GET /healthz/live`, `GET /healthz/ready` | публічний | публічний | публічний |
| Профіль | `GET /user/{id}` | лише свій (чужий — 404) | будь-який | будь-який |
| Список користувачів | `GET /users` | 403 | читання | повний доступ |
| Видалення користувачів, зміна ролей | `DELETE /user/{id}`, `PUT /user/{id}/role` | 403 | 403 | повний доступ |
| Створення витрати | `POST /record` | свої (для чужого user_id — 404) | 403 | повний доступ |
| Перегляд витрати | `GET /record/{id}` | лише свої (чужі — 404) | будь-які | будь-які |
| Видалення витрати | `DELETE /record/{id}` | лише свої (чужі — 404) | 403 | будь-які |
| Фільтрація витрат | `GET /record?user_id=X&category_id=Y` | лише за своїм user_id (чужий — 404) | усі користувачі | усі користувачі |
| Перегляд категорій | `GET /category[?user_id=X]` | глобальні + свої | глобальні; з `user_id` — ще персональні цього користувача | так само |
| Глобальні категорії | `POST /category/global`, `DELETE /category/{id}` | 403 | 403 | створення / видалення |
| Персональні категорії | `POST /category`, `DELETE /category/{id}` | свої (чужі — 404) | 403 | будь-які |

Правила: недостатньо прав (роль не підходить) -> **403** `{"error":"forbidden","message":"Access denied: insufficient privileges"}`;
чужі дані для ролі `user` -> **404** `{"error":"not_found",...}`. Грубі перевірки ролей описано в
`SecurityConfig` (до виконання контролера), перевірки володіння — у сервісах.

Перший адміністратор створюється при старті застосунку зі змінних `ADMIN_NAME` / `ADMIN_PASSWORD`
(у `docker-compose.yaml` за замовчуванням `admin` / `Admin12345!` — **змініть поза локальною розробкою**).
Далі адміністратор може призначати ролі: `PUT /user/{id}/role` з тілом `{"role": "auditor"}`.

## REST API

Усі тіла запитів і відповідей — JSON; помилки мають формат `{"error": "...", "message": "..."}`.
Усі ендпоінти, окрім `/register`, `/login` і `/healthz/*`, потребують заголовка `Authorization: Bearer <token>`.

| Метод | Маршрут | Опис | Коди |
|-------|---------|------|------|
| POST | `/register` | реєстрація | 201 / 400 / 409 |
| POST | `/login` | вхід, видача JWT | 200 / 400 / 401 |
| GET | `/users` | список користувачів (auditor, admin) | 200 / 401 / 403 |
| GET | `/user/{user_id}` | профіль | 200 / 401 / 404 |
| PUT | `/user/{user_id}/role` | змінити роль (admin) | 200 / 400 / 403 / 404 |
| DELETE | `/user/{user_id}` | видалити користувача з категоріями та записами (admin) | 204 / 403 / 404 |
| GET | `/category[?user_id=X]` | видимі категорії | 200 / 400 / 404 |
| POST | `/category/global` | глобальна категорія (admin) | 201 / 400 / 403 |
| POST | `/category` | персональна категорія (`user_id` необов'язковий, за замовчуванням — викликач) | 201 / 400 / 403 / 404 |
| DELETE | `/category/{category_id}` | видалити категорію (разом із записами) | 204 / 403 / 404 |
| POST | `/record` | створити витрату (`user_id` необов'язковий) | 201 / 400 / 403 / 404 |
| GET | `/record/{record_id}` | витрата за id | 200 / 404 |
| DELETE | `/record/{record_id}` | видалити витрату | 204 / 403 / 404 |
| GET | `/record?user_id=X&category_id=Y` | фільтрація (потрібен хоча б один параметр) | 200 / 400 / 404 |
| GET | `/healthz/live` | liveness (публічний) | 200 |
| GET | `/healthz/ready` | readiness, перевіряє БД (публічний) | 200 / 503 |

### Моделі

```json
// User (password_hash ніколи не повертається)
{ "id": 1, "name": "olena", "role": "user" }

// Category (user_id = null для глобальної)
{ "id": 4, "name": "Secret hobby", "user_id": 1 }

// Record
{ "id": 1, "user_id": 1, "category_id": 1, "created_at": "2026-11-28T10:00:00Z", "amount": 249.99 }
```

`GET /record` без `user_id` і `category_id` повертає 400:

```json
{
  "error": "invalid_request",
  "message": "At least one query parameter ('user_id' or 'category_id') is required for filtration"
}
```

## Запуск через Docker Compose

Потрібно: Docker 20.10+ з Compose v2.

```bash
git clone https://github.com/yakubinoleksandr/TSC.git
docker compose up --build -d
```

Compose піднімає два контейнери: `db` (PostgreSQL 16) і `app`. Застосунок стартує після того,
як БД стане `healthy`, і сам застосовує міграції.

Параметри підключення задаються змінними середовища (значення за замовчуванням — у
`docker-compose.yaml`, приклад — у `.env.example`; скопіюйте його в `.env`, щоб змінити):

| Змінна | За замовчуванням |
|--------|------------------|
| `POSTGRES_DB` | `expenses` |
| `POSTGRES_USER` | `expenses` |
| `POSTGRES_PASSWORD` | `expenses` |
| `DB_PORT` | `5432` |
| `APP_PORT` | `8080` |
| `JWT_SECRET_KEY` | `dev-only-insecure-secret-change-me-0123456789` (**змініть**, ≥ 32 символи) |
| `JWT_TTL_MINUTES` | `60` |
| `ADMIN_NAME` | `admin` |
| `ADMIN_PASSWORD` | `Admin12345!` (**змініть**) |

Перевірка:

```bash
curl http://localhost:8080/healthz/ready     # {"status":"ready","database":"connected",...}
curl -i http://localhost:8080/category       # 401: без токена доступу немає
docker compose ps                            # обидва сервіси мають бути healthy
```

Перевірка збереження даних між перезапусками:

```bash
docker compose restart app     # дані лишаються
docker compose down            # дані лишаються (volume pgdata)
docker compose down -v         # видаляє volume, база стане порожньою
```

### Windows PowerShell

Використовуйте `Invoke-RestMethod` (див. приклад у розділі «Реєстрація та вхід»). Для швидкої перевірки:

```powershell
Invoke-RestMethod http://localhost:8080/healthz/ready
```

Якщо потрібен саме `curl`, викликайте `curl.exe` і передавайте JSON через файл, щоб уникнути проблем з лапками:

```powershell
'{"name":"olena","password":"Passw0rd!123"}' | Set-Content body.json -Encoding ascii
curl.exe -X POST localhost:8080/login -H "Content-Type: application/json" -d "@body.json"
```

## Локальна розробка без контейнера застосунку

Потрібно: JDK 21, Maven 3.9+, Docker (для БД і тестів).

```bash
docker compose up -d db      # лише PostgreSQL на localhost:5432
mvn spring-boot:run          # застосунок на :8080
mvn verify                   # Checkstyle + тести (Testcontainers) + збірка jar
mvn checkstyle:check         # лише лінтер
```

Інтеграційні тести самі запускають одноразовий контейнер PostgreSQL (Testcontainers), тому для `mvn verify`
Docker має бути запущений.

### Тести (JUnit 5)

| Клас | Тип | Що перевіряє |
|------|-----|--------------|
| `PasswordHashingTest` | модульний | Argon2id: формат хешу, перевірка пароля, випадкова сіль |
| `JwtServiceTest` | модульний | claims токена, термін дії, відхилення простроченого та підписаного чужим ключем |
| `HealthControllerUnitTest` | модульний | заморожений годинник (`Clock.fixed`), readiness із замоканою БД (200 / 503) |
| `AuthApiTest` | end-to-end | реєстрація, 409, валідація, login, 401 (немає / зламаний / прострочений / підроблений токен), хеш у БД |
| `RbacTest` | end-to-end | матриця доступів: 403 для недостатньої ролі, 404 для чужих даних, auditor read-only, admin повний доступ |
| `ResourceApiTest` | end-to-end | категорії, витрати, фільтрація, валідація, каскади |
| `HealthControllerTest` | end-to-end | публічні `/healthz/*` |

## Колекція Bruno

Колекція лежить у `bruno_collection/` у форматі OpenCollection YAML (потрібен Bruno 3.0+).

1. Встановіть [Bruno](https://www.usebruno.com/).
2. `Open Collection` → оберіть папку `bruno_collection/`.
3. У правому верхньому куті виберіть середовище **local** (`http://localhost:8080`);
   для віддаленого сервера змініть `baseUrl` у середовищі **remote**.
4. Запустіть застосунок (`docker compose up --build -d`) і виконайте колекцію через Runner
   (`Run collection`). Порядок папок: Health → Auth → Users → Categories → Records →
   Auditor and RBAC → Cleanup.
5. У Auth запити самі реєструють двох користувачів (з унікальними іменами), логіняться як user,
   другий користувач і admin; токени (`userToken`, `otherToken`, `adminToken`, `auditorToken`) та
   ідентифікатори (`userId`, `otherUserId`, `categoryId`, `personalCategoryId`, `recordId`)
   зберігаються у змінних автоматично й підставляються в заголовок `Authorization: Bearer ...`.

Логін і пароль адміністратора лежать у змінних середовища `adminName` / `adminPassword`
(за замовчуванням `admin` / `Admin12345!`, як у `docker-compose.yaml`); якщо змінили їх у `.env`,
змініть і в Bruno.

Колекція покриває: реєстрацію, дубль (409), слабкий пароль (400), логін, неправильний пароль (401),
запит без токена та з поганим токеном (401), 403 для кожної недозволеної дії, 404 для чужих даних,
роль auditor (read-only) та повні права admin.

## Структура проєкту

```
.
├── .github/workflows/ci.yml
├── bruno_collection/               # колекція Bruno
├── config/checkstyle.xml
├── src/main/java/ua/kpi/expenses/
│   ├── Application.java, ClockConfig.java
│   ├── health/                     # Liveness/Readiness
│   ├── security/                   # SecurityConfig, JWT-конфігурація, 401/403, CurrentUser
│   ├── auth/                       # /register, /login, JwtService, створення першого admin
│   ├── user/                       # Entity, Role, Repository, Service, Controller, DTO
│   ├── category/                   # те саме + логіка глобальних/персональних категорій
│   ├── expense/                    # записи про витрати
│   └── common/                     # винятки та ApiExceptionHandler
├── src/main/resources/
│   ├── application.properties
│   └── db/migration/               # V1..V3 (Flyway)
├── src/test/java/...               # інтеграційні тести (Testcontainers)
├── Dockerfile
├── docker-compose.yaml             # app + PostgreSQL 16
├── .env.example
└── pom.xml
```

## CI

`.github/workflows/ci.yml` на `push`/`pull_request` у `main`/`master`:

1. **lint-and-test** (із сервісом PostgreSQL 16 у `services:`): Checkstyle, потім `mvn verify` —
   модульні та end-to-end тести проти PostgreSQL із змінними середовища
   `SPRING_DATASOURCE_URL/USERNAME/PASSWORD`, `JWT_SECRET_KEY` і `USE_EXTERNAL_DB=true`
   (у цьому режимі Testcontainers не потрібен; локально без цієї змінної тести піднімають свій контейнер).
   Звіти Surefire завантажуються як artifact.
2. **docker** (після успішних тестів): `docker build`, `docker compose config`, smoke-тест повного стеку —
   `docker compose up`, `/healthz/ready`, `POST /login` адміністратора, `GET /users` з токеном (200) і без нього (401).
