# Video Stats Bot — МИФИ, Кейс 2

Бэкенд-сервис агрегации статистики просмотров видео из YouTube и VK Video.
Основной интерфейс — Telegram-бот для 1–2 авторизованных пользователей.

Реализованы все обязательные функции кейса + бонусы:
поддержка двух платформ (YouTube + VK Video), обработка недоступности платформ
с сохранением последних данных и читаемым статусом, фоновый авторефреш статистики,
inline-клавиатуры в боте, защищённый admin HTTP-API для отладки и smoke-проверки.

---

## Стек

| Слой              | Технология                                  |
|-------------------|---------------------------------------------|
| Язык / JDK        | Java 21                                     |
| Telegram          | **TelegramBots 6.9** (long-polling)         |
| HTTP              | **Javalin 6** (на Jetty), `/healthz` + `/admin/*` |
| HTTP-клиент       | `java.net.http.HttpClient` (без зависимостей) |
| JSON              | Jackson 2.17                                |
| БД                | PostgreSQL 16                               |
| Доступ к БД       | JDBI 3 + HikariCP                           |
| Миграции          | Flyway 10                                   |
| Сборка            | Maven 3.9 (maven-shade → fat jar)           |
| Контейнеризация   | Docker, docker-compose                      |
| Тесты             | JUnit 5, Testcontainers (PostgreSQL)        |

> Spring и Spring Boot **не используются** в соответствии с ограничениями кейса.

---

## Архитектура

Слоистая, без скрытой магии: каждый компонент собирается вручную в `Main.java`,
зависимости передаются через конструкторы.

```
Telegram Update ──► VideoStatsBot ──► VideoService ──┬──► VideoRepository  ──► PostgreSQL
                                                     ├──► VideoStatsRepository
                                                     └──► ProviderRegistry ──► YouTubeProvider
                                                                              VkVideoProvider
HTTP request   ──► Javalin ApiServer ──► VideoService (тот же)
ScheduledExecutor (раз в N минут) ──► VideoService.refreshAll()
```

Слои:

| Пакет                         | Зона ответственности |
|-------------------------------|----------------------|
| `bot`                         | TelegramLongPollingBot, форматирование сообщений, inline-клавиатуры, whitelist chat_id |
| `web`                         | Javalin: `/healthz` и защищённые `/admin/*` для отладки и smoke |
| `service`                     | Бизнес-логика: добавление, рефреш, агрегация, фоновый планировщик |
| `platform`                    | `VideoStatsProvider` interface + `PlatformResolver` + `YouTubeProvider`, `VkVideoProvider` |
| `repository`                  | JDBI DAO, только SQL и маппинг строк |
| `domain`                      | Иммутабельные `record`'ы и enum (`Platform`, `FetchStatus`) |
| `config`, `exception`         | `AppConfig` из ENV, `DomainException` |

---

## Модель данных

### `users`
| Поле        | Тип          | Назначение |
|-------------|--------------|------------|
| `id`        | BIGSERIAL PK | Внутренний идентификатор |
| `chat_id`   | BIGINT UNIQUE| Telegram chat_id |
| `username`  | VARCHAR(64)  | Telegram @username (опционально) |
| `created_at`| TIMESTAMPTZ  | Когда пользователь впервые написал боту |

### `videos`
| Поле               | Тип          | Назначение |
|--------------------|--------------|------------|
| `id`               | BIGSERIAL PK |  |
| `platform`         | VARCHAR(16) CHECK | `YOUTUBE` / `VK_VIDEO` |
| `external_id`      | VARCHAR(128) | YouTube videoId или VK `ownerId_videoId` |
| `url`              | TEXT         | Нормализованная ссылка |
| `title`, `channel` | VARCHAR      | Заполняются после первого fetch |
| `added_by`         | BIGINT FK→users |  |
| `added_at`         | TIMESTAMPTZ  |  |
| `last_views`       | BIGINT       | Последнее успешное значение (не сбрасывается при ошибке) |
| `last_fetched_at`  | TIMESTAMPTZ  | Когда последний раз пытались обновить |
| `last_status`      | VARCHAR(16) CHECK | `PENDING` / `OK` / `NOT_FOUND` / `RATE_LIMITED` / `PLATFORM_ERROR` / `AUTH_ERROR` |
| `last_error`       | TEXT         | Сообщение об ошибке (если есть) |
| **UNIQUE**         | `(platform, external_id)` | Защита от дубля одного и того же видео |

### `video_stats`
История обновлений (для аналитики и доп. баллов).

| Поле           | Тип          | Назначение |
|----------------|--------------|------------|
| `id`           | BIGSERIAL PK |  |
| `video_id`     | BIGINT FK    |  |
| `views`        | BIGINT       | Значение на момент fetch (даже при ошибке — 0) |
| `status`       | VARCHAR(16) CHECK | `OK` / `NOT_FOUND` / ... |
| `error_message`| TEXT         |  |
| `fetched_at`   | TIMESTAMPTZ  |  |

---

## Жизненный цикл видео

```
URL ──► PlatformResolver ──► (Platform, externalId)
                ▼
        videos: status = PENDING
                ▼  (синхронный first fetch)
        provider.fetch(externalId)
                ▼
   ┌────────────┼─────────────┬──────────────┬──────────────┐
   ▼            ▼             ▼              ▼              ▼
   OK     NOT_FOUND     RATE_LIMITED  PLATFORM_ERROR   AUTH_ERROR
   │            │             │              │              │
   └─► last_views обновляется только при OK; при ошибке остаётся прошлое значение
        last_status / last_error меняются всегда
        в video_stats пишется строка истории при каждом fetch
```

Этот инвариант — прямое выполнение бонусного требования кейса:
*«Корректная обработка ситуаций, когда платформа временно недоступна
(сохранение последних данных + понятный статус)»*.

---

## Получение токенов

### Telegram
1. Открыть в Telegram бот **@BotFather** → `/newbot` → ввести имя.
2. Получить **token** (формата `123456:ABC...`) и **username** (без @).
3. Узнать свой `chat_id` через **@userinfobot**.
4. Записать в `.env`:
   ```
   TELEGRAM_BOT_TOKEN=123456:ABC...
   TELEGRAM_BOT_USERNAME=my_video_bot
   ALLOWED_CHAT_IDS=12345678,87654321
   ```

### YouTube Data API v3
1. https://console.cloud.google.com → создать проект.
2. APIs & Services → Library → включить **YouTube Data API v3**.
3. APIs & Services → Credentials → Create credentials → **API key**.
4. Записать в `.env`: `YOUTUBE_API_KEY=AIza...`
   Дневная квота — 10 000 единиц, один `videos.list` стоит 1 единицу.

### VK Video API
1. https://vk.com/apps?act=manage → Создать приложение → тип **Standalone**.
2. В настройках приложения скопировать **Сервисный ключ доступа**.
3. Записать в `.env`: `VK_ACCESS_TOKEN=vk1.a.XXXX...`

---

## Запуск

### Через Docker Compose (рекомендуется)

```bash
git clone https://github.com/<username>/video-stats-bot.git
cd video-stats-bot
cp .env.example .env
# заполнить TELEGRAM_BOT_TOKEN, TELEGRAM_BOT_USERNAME, YOUTUBE_API_KEY,
#          ALLOWED_CHAT_IDS, опционально VK_ACCESS_TOKEN
docker compose up --build
```

После старта:
- HTTP: `http://localhost:8080/healthz`
- Бот в Telegram отвечает на `/start`

### Локально без Docker

Требуется Java 21, Maven 3.9+, поднятая PostgreSQL.

```bash
export DB_HOST=localhost DB_NAME=videobot DB_USER=videobot DB_PASSWORD=videobot
export TELEGRAM_BOT_TOKEN=123456:ABC...
export TELEGRAM_BOT_USERNAME=my_video_bot
export ALLOWED_CHAT_IDS=12345678
export YOUTUBE_API_KEY=AIza...
mvn -DskipTests package
java -jar target/video-stats-bot.jar
```

---

## Команды бота

| Команда               | Описание |
|-----------------------|----------|
| `/start`, `/help`     | Помощь и список команд |
| `/add <ссылка>`       | Добавить видео (YouTube или VK Video) |
| `/list`               | Все видео с актуальными просмотрами и общей статистикой |
| inline `🔄 Обновить`  | Обновить просмотры конкретного видео (по кнопке под карточкой) |
| inline `🔄 Обновить все` | Принудительно обновить всю библиотеку |

Авторизация — whitelist `chat_id`. Любой не-whitelisted пользователь получит
сообщение `Доступ закрыт`.

---

## Admin HTTP API (для отладки и smoke-проверки)

Защищён заголовком `X-Admin-Token: <ADMIN_TOKEN>`. Если `ADMIN_TOKEN` не задан в
`.env`, эндпоинты возвращают 503.

| Метод | Путь | Назначение |
|-------|------|------------|
| GET   | `/healthz` | Liveness |
| GET   | `/admin/videos` | JSON со всеми видео |
| GET   | `/admin/totals` | Сводная статистика |
| POST  | `/admin/refresh` | Принудительный refreshAll |
| POST  | `/admin/videos/{id}/refresh` | Refresh одного видео |

```bash
ADMIN_TOKEN=secret bash scripts/smoke-admin.sh
```

---

## Тесты

| Тест | Тип | Что проверяется |
|---|---|---|
| `PlatformResolverTest` | unit | Распознавание YouTube (`watch`, `youtu.be`, `shorts`) и VK Video (`vk.com`, `vkvideo.ru`, отриц. owner_id) |
| `BotAccessControlTest` | unit | Whitelist по CSV chat_id, open-mode при пустом списке |
| `BotMessagesTest`      | unit | Форматирование тысячных разрядов |
| `VideoServiceIT`       | integration | Добавление, идемпотентность, обработка ошибок, refreshAll, инвариант сохранения `last_views` при ошибке провайдера |

```bash
mvn test                    # юнит + integration (для IT нужен запущенный Docker)
mvn -Dtest='*Test' test     # только юнит, без Testcontainers
```

---

## Соответствие критериям оценивания

| Критерий | Реализация |
|---|---|
| 1. Соответствие требованиям кейса (10) | Все семь обязательных функций реализованы: приём ссылки → распознавание платформы → сохранение → fetch просмотров → /list → totals → inline refresh → docker compose up. |
| 2. Корректность бизнес-логики (10) | Идемпотентность по `(platform, external_id)`, `last_views` сохраняется при ошибке провайдера, история обновлений в `video_stats`, корректные totals. |
| 3. Глубина технической реализации (10) | Telegram-бот + Java-бэкенд + PostgreSQL + фоновый планировщик + HTTP-слой; провайдеры — strategy pattern, легко добавить третью платформу. |
| 4. Структура и качество кода (10) | Чёткие слои bot/web/service/platform/repository/domain, нет SQL вне репозиториев, README с инструкцией, не используется Spring. |
| 5. Практическая применимость (10) | `docker compose up --build` поднимает БД и приложение, healthcheck PostgreSQL гарантирует порядок старта, есть smoke-скрипт. |
| 6. Полнота модели данных и сценариев (10) | `users`, `videos` (агрегированный кэш), `video_stats` (история), все обязательные сценарии покрыты. |
| 7. Дополнительная функциональность (+10) | (а) вторая платформа — VK Video; (б) обработка недоступности с сохранением последних данных и человекочитаемым статусом; (в) inline-кнопки и форматированный вывод. |

---

## Расширения

- **Третья платформа** (RuTube/Дзен) — добавить класс `<Platform>Provider implements VideoStatsProvider`, зарегистрировать в `ProviderRegistry`. Никаких изменений в `VideoService` не требуется.
- **Уведомления** при росте/падении просмотров — добавить сравнение с предыдущей строкой `video_stats` в `VideoService.refreshOne` и отправку сообщения в Telegram.
- **Дашборд** — Javalin `/admin/dashboard` с HTML-страницей и Chart.js поверх `video_stats` history.
