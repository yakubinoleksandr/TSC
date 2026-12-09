# expense-app

Технології розроблення серверних компонентів, КПІ ім. Ігоря Сікорського.

Веб-застосунок обліку витрат на **Java 21 + Spring Boot 3** з PostgreSQL.

| ЛР | Зміст |
|----|-------|
| 1 | Liveness/Readiness, Docker, Docker Compose, CI (GitHub Actions) |
| 2 | RESTful API для User / Category / Record (in-memory), колекція Bruno |
| 3 | PostgreSQL, ORM (JPA/Hibernate), міграції (Flyway), валідація, індивідуальне завдання |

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

## REST API

Усі тіла запитів і відповідей — JSON; помилки мають формат `{"error": "...", "message": "..."}`.

| Метод | Маршрут | Опис | Коди |
|-------|---------|------|------|
| GET | `/users` | список користувачів | 200 |
| GET | `/user/{user_id}` | користувач за id | 200 / 404 |
| POST | `/user` | створити користувача | 201 / 400 |
| DELETE | `/user/{user_id}` | видалити користувача (з категоріями та записами) | 204 / 404 |
| GET | `/category[?user_id=X]` | видимі категорії | 200 / 400 / 404 |
| POST | `/category` | створити глобальну або персональну категорію | 201 / 400 / 404 |
| DELETE | `/category/{category_id}` | видалити категорію (разом із записами) | 204 / 404 |
| POST | `/record` | створити запис про витрату | 201 / 400 / 403 / 404 |
| GET | `/record/{record_id}` | запис за id | 200 / 404 |
| DELETE | `/record/{record_id}` | видалити запис | 204 / 404 |
| GET | `/record?user_id=X&category_id=Y` | фільтрація (потрібен хоча б один параметр) | 200 / 400 |
| GET | `/healthz/live` | liveness | 200 |
| GET | `/healthz/ready` | readiness (перевіряє БД) | 200 / 503 |

### Моделі

```json
// User
{ "id": 1, "name": "Olena" }

// Category (user_id = null для глобальної)
{ "id": 4, "name": "Secret hobby", "user_id": 1 }

// Record
{ "id": 1, "user_id": 1, "category_id": 1, "created_at": "2026-11-28T10:00:00Z", "amount": 249.99 }
```

`GET /record` без `user_id` і `category_id` повертає:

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

Перевірка:

```bash
curl http://localhost:8080/healthz/ready     # {"status":"ready","database":"connected",...}
curl http://localhost:8080/category          # глобальні категорії
docker compose ps                            # обидва сервіси мають бути healthy
```

Перевірка збереження даних між перезапусками:

```bash
docker compose restart app     # дані лишаються
docker compose down            # дані лишаються (volume pgdata)
docker compose down -v         # видаляє volume, база стане порожньою
```

### Windows PowerShell

У PowerShell `curl` — це псевдонім `Invoke-WebRequest`. Використовуйте `curl.exe` з екрануванням лапок:

```powershell
curl.exe -X POST localhost:8080/user -H "Content-Type: application/json" -d "{\"name\":\"Olena\"}"
curl.exe -X POST localhost:8080/category -H "Content-Type: application/json" -d "{\"name\":\"Hobby\",\"user_id\":1}"
curl.exe "localhost:8080/category?user_id=1"
```

## Локальна розробка без контейнера застосунку

Потрібно: JDK 21, Maven 3.9+, Docker (для БД і тестів).

```bash
docker compose up -d db      # лише PostgreSQL на localhost:5432
mvn spring-boot:run          # застосунок на :8080
mvn verify                   # Checkstyle + тести (Testcontainers) + збірка jar
mvn checkstyle:check         # лише лінтер
```

Інтеграційні тести самі запускають одноразовий контейнер PostgreSQL, тому для `mvn verify`
Docker має бути запущений.

## Колекція Bruno

Колекція лежить у `bruno_collection/` у форматі OpenCollection YAML (потрібен Bruno 3.0+).

1. Встановіть [Bruno](https://www.usebruno.com/).
2. `Open Collection` → оберіть папку `bruno_collection/`.
3. У правому верхньому куті виберіть середовище **local** (`http://localhost:8080`);
   для віддаленого сервера змініть `baseUrl` у середовищі **remote**.
4. Запустіть застосунок і виконайте запити вручну або через Runner. Папки виконуються за порядком
   Health → Users → Categories → Records → Cleanup, ідентифікатори (`userId`, `otherUserId`,
   `categoryId`, `personalCategoryId`, `recordId`) передаються між запитами автоматично.

Запити для варіанта 2: створення глобальної та персональної категорії, перегляд категорій
власником / іншим користувачем / без `user_id`, створення витрати у власній персональній
категорії (201) та в чужій (403).

## Структура проєкту

```
.
├── .github/workflows/ci.yml
├── bruno_collection/               # колекція Bruno
├── config/checkstyle.xml
├── src/main/java/ua/kpi/expenses/
│   ├── Application.java, ClockConfig.java
│   ├── health/                     # Liveness/Readiness
│   ├── user/                       # Entity, Repository, Service, Controller, DTO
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

`.github/workflows/ci.yml` на `push`/`pull_request` у `main`/`master`: Checkstyle, `mvn verify`
(тести з PostgreSQL у Testcontainers), `docker build`, `docker compose config` і smoke-тест
(`docker compose up` та запит до `/healthz/ready`).
