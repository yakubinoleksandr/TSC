# expense-app — Лабораторні роботи №1–2

Технології розроблення серверних компонентів, КПІ ім. Ігоря Сікорського.

Веб-застосунок обліку витрат на **Java 21 + Spring Boot 3**:
- ЛР1: системні ендпоінти Liveness/Readiness, Docker, Docker Compose, CI на GitHub Actions;
- ЛР2: RESTful API для User / Category / Record із зберіганням **в пам'яті** процесу та колекція Bruno.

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

## REST API (ЛР2)

Дані зберігаються в оперативній пам'яті й зникають після перезапуску застосунку.
Усі тіла запитів і відповідей — JSON; помилки мають формат `{"error": "...", "message": "..."}`.

| Метод | Маршрут | Опис | Успіх |
|-------|---------|------|-------|
| GET | `/users` | список користувачів | 200 |
| GET | `/user/{user_id}` | користувач за id | 200 / 404 |
| POST | `/user` | створити користувача | 201 / 400 |
| DELETE | `/user/{user_id}` | видалити користувача (разом з його записами) | 204 / 404 |
| GET | `/category` | список категорій | 200 |
| POST | `/category` | створити категорію | 201 / 400 |
| DELETE | `/category/{category_id}` | видалити категорію (разом із її записами) | 204 / 404 |
| POST | `/record` | створити запис про витрату | 201 / 400 / 404 |
| GET | `/record/{record_id}` | запис за id | 200 / 404 |
| DELETE | `/record/{record_id}` | видалити запис | 204 / 404 |
| GET | `/record?user_id=X&category_id=Y` | фільтрація записів | 200 / 400 |

### Моделі

```json
// User / Category
{ "id": 1, "name": "Olena" }

// Record
{ "id": 1, "user_id": 1, "category_id": 1, "created_at": "2026-11-28T10:00:00Z", "amount": 249.99 }
```

`POST /record`: поля `user_id`, `category_id`, `amount` (> 0, до 2 знаків після коми) обов'язкові;
`created_at` необов'язкове (за замовчуванням — поточний час UTC). Якщо користувача чи категорії
не існує — `404`.

### Валідація `GET /record`

Запит без жодного з параметрів `user_id` / `category_id` повертає `400 Bad Request`:

```json
{
  "error": "invalid_request",
  "message": "At least one query parameter ('user_id' or 'category_id') is required for filtration"
}
```

Якщо вказано обидва параметри, фільтри поєднуються через AND. Нечисловий параметр теж дає `400`.

### Приклади

```bash
curl -X POST localhost:8080/user -H 'Content-Type: application/json' -d '{"name":"Olena"}'
curl -X POST localhost:8080/category -H 'Content-Type: application/json' -d '{"name":"Food"}'
curl -X POST localhost:8080/record -H 'Content-Type: application/json' \
     -d '{"user_id":1,"category_id":1,"amount":249.99}'
curl 'localhost:8080/record?user_id=1'
```

## Колекція Bruno

Колекція лежить у `bruno_collection/` у форматі OpenCollection YAML (потрібен Bruno 3.0+).

1. Встановіть [Bruno](https://www.usebruno.com/).
2. `Open Collection` → оберіть папку `bruno_collection/`.
3. У правому верхньому куті виберіть середовище **local** (`http://localhost:8080`).
   Для віддаленого сервера змініть змінну `baseUrl` у середовищі **remote**.
4. Запустіть застосунок і виконайте запити вручну або через Runner (`Run collection`):
   папки виконуються за порядком Health → Users → Categories → Records → Cleanup,
   ідентифікатори (`userId`, `categoryId`, `recordId`) передаються між запитами автоматично.

Кожен запит містить перевірки (assertions) статус-коду та ключових полів відповіді.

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
├── bruno_collection/               # колекція Bruno (OpenCollection YAML)
├── src/main/java/ua/kpi/expenses/
│   ├── Application.java
│   ├── ClockConfig.java
│   ├── health/                     # Liveness/Readiness
│   ├── user/                       # User: модель, репозиторій, сервіс, контролер
│   ├── category/                   # Category
│   ├── expense/                    # Record (ExpenseRecord)
│   └── common/                     # помилки та ApiExceptionHandler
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
