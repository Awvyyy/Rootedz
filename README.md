.# Rootedz

Rootedz: форум с иерархией `Root -> Branch -> Leaf`:

- **Root**: сообщество или тема.
- **Branch**: публикация внутри сообщества.
- **Leaf**: комментарий к публикации.

Репозиторий содержит Spring Boot API и React-клиент в папке `frontend/`.
Пользовательский интерфейс полностью англоязычный.

## Локальный запуск

### 1. Конфигурация backend

Скопируйте `.env.example` в `.env` и заполните значения. Spring Boot загружает
локальный `.env` автоматически.

Для внешнего PostgreSQL с TLS без проверки CA:

```properties
DB_JDBC_QUERY=sslmode=require
```

Для локального PostgreSQL без TLS:

```properties
DB_JDBC_QUERY=sslmode=disable
```

Файл `.env` исключён из Git.

### 2. RabbitMQ

```powershell
docker compose up -d rabbitmq
```

RabbitMQ обрабатывает асинхронные события email и контрольный пересчёт рейтинга Leaves.
Локальный compose является только development-конфигурацией и публикует broker и
management UI исключительно на `127.0.0.1`.

### 3. Backend

Из корня проекта:

```powershell
.\gradlew.bat bootRun
```

API будет доступен на `http://localhost:8080`.

### 4. Frontend

Во втором терминале:

```powershell
cd frontend
npm.cmd install
npm.cmd run dev
```

Откройте `http://localhost:5173`.

Vite перенаправляет `/api/*` на Spring Boot и удаляет префикс `/api`.

## Аутентификация и регистрация

Вход выполняется по `username` и `password`. Username сравнивается без учёта
регистра, при этом исходный регистр сохраняется для отображения. Email сохраняется
в нижнем регистре и проверяется на уникальность без учёта регистра. Новые username
могут содержать 3-33 латинские буквы, цифры, `_` и `-`.
Пароль должен содержать 8-72 символа и занимать не более 72 UTF-8 bytes, что
соответствует безопасному пределу BCrypt.

Регистрация принимает только:

```json
{
  "username": "alice",
  "email": "alice@example.com",
  "password": "password123"
}
```

Country code определяется backend по заголовку trusted edge:

- `CF-IPCountry` для Cloudflare;
- `CloudFront-Viewer-Country` для CloudFront;
- `X-Vercel-IP-Country` для Vercel.

Доверие к этим заголовкам по умолчанию выключено. Включайте
`TRUST_COUNTRY_HEADERS=true` только когда edge перезаписывает заголовок, а origin
нельзя открыть напрямую. Без достоверного заголовка сохраняется нейтральный код
`ZZ`. Через `COUNTRY_HEADER_NAME` выбирается ровно один доверенный заголовок.
Внешний GeoIP-сервис не используется.

Пользователь без подтверждённого email может запросить новую verification link
в Settings. Backend сериализует замену token и ограничивает повторную отправку
cooldown-ом, по умолчанию 60 секунд.

## Лайки и статистика профиля

Авторизованный пользователь с подтверждённым email может поставить один лайк
чужому Branch или отметить чужой Leaf как helpful. Лайк собственного контента
запрещён на backend и недоступен в интерфейсе.

- `POST /branch/{branchId}/like` ставит лайк Branch.
- `DELETE /branch/{branchId}/like` удаляет лайк Branch.
- `POST /leaves/like/{leafId}` ставит helpful mark Leaf.
- `DELETE /leaves/unlike/{leafId}` удаляет helpful mark Leaf.

`helpfulMarks` в профиле равен числу действующих чужих лайков, полученных всеми
Branches и Leaves пользователя. `commentsCount` равен числу созданных им Leaves.
Счётчики обновляются в тех же транзакциях, что создание, удаление и перенос
контента. Изменения выполняются атомарными SQL update, поэтому параллельные
запросы не теряют значения.

## Pagination

Публичные списки Roots, Branches и Leaves принимают `page` и `size`. Значения по
умолчанию равны `0` и `25`, максимальный `size` равен 100, максимальная страница
равна 1000. Ответ содержит `page`, `size`, `totalElements`, `totalPages` и
`hasNext`. Интерфейс использует доступную кнопку `Load more`, сохраняет уже
загруженные данные при ошибке следующей страницы и дедуплицирует записи по ID.

## Миграция существующего PostgreSQL

Для новой базы case-insensitive индексы уже находятся в `schema.sql`. Для
существующей базы перед запуском новой версии:

1. Создайте backup или snapshot базы.
2. Остановите старый backend или заблокируйте все write endpoints на edge.
   Не возвращайте запись до запуска новой версии.
3. Выполните `deploy/postgres/001_case_insensitive_users.sql` через Aiven Query
   Editor или `psql` с `ON_ERROR_STOP=1`.
4. Выполните `deploy/postgres/002_social_counters_and_branch_likes.sql` тем же
   способом.
5. Выполните `deploy/postgres/003_outbox_retry_and_retention.sql`.
6. Выполните `deploy/postgres/004_branch_photo_flag_not_null.sql`.
7. Проверьте успешное создание индексов `uq_users_username_ci` и
   `uq_users_email_ci`.
8. Проверьте наличие таблицы `branch_likes` и совпадение рейтингов и счётчиков
   с фактическими Branches, Leaves и likes.
9. Если существующие Rabbit queues ещё не имеют DLX arguments, выполните
   безопасную процедуру их пересоздания из раздела Messaging reliability.
10. Запустите только новую версию backend и выполните smoke-check регистрации,
   входа, Branch likes, Leaf helpful marks и профиля.

Первая миграция сначала проверяет конфликты вроде `Alice` и `alice`. При наличии
таких строк она останавливается до изменения данных. Вторая миграция удаляет
исторические self-likes, создаёт Branch likes и заново рассчитывает рейтинги,
helpful marks и comments count. Во время пересчёта она кратковременно блокирует
запись в социальные таблицы, поэтому запускайте её до новой версии приложения.
Третья миграция добавляет durable retry schedule и частичные индексы retention.
Она обновляет существующие outbox rows и должна завершиться до запуска backend с
`spring.jpa.hibernate.ddl-auto=validate`.
Четвёртая миграция заменяет старые `NULL` в `branches.contains_photo` на `false`
и закрепляет безопасные `NOT NULL` и `DEFAULT false` для Java boolean-модели.

## Messaging reliability and operations

Outbox использует at-least-once delivery. Запись становится `SENT` только после
Rabbit publisher ack и при отсутствии mandatory return. После ошибки следующая
попытка хранится в `next_attempt_at`. По умолчанию задержка растёт от 5 секунд до
15 минут, а событие получает до 100 попыток. Зависший `PROCESSING` возвращается в
тот же delayed retry после истечения lease.

Основные настройки:

- `OUTBOX_PROCESSING_TIMEOUT=60s`;
- `OUTBOX_CONFIRM_TIMEOUT=5s`;
- `OUTBOX_RETRY_MAX_ATTEMPTS=100`;
- `OUTBOX_RETRY_INITIAL_DELAY=5s`;
- `OUTBOX_RETRY_MAX_DELAY=15m`;
- `OUTBOX_RETRY_MULTIPLIER=2.0`;
- `CONSUMER_RETRY_MAX_ATTEMPTS=5`;
- `CONSUMER_RETRY_INITIAL_DELAY=1s`;
- `CONSUMER_RETRY_MAX_DELAY=30s`;
- `OUTBOX_SENT_RETENTION_TTL=24h`;
- `OUTBOX_FAILED_RETENTION_TTL=30d`;
- `CONSUMER_EVENT_PROCESSED_RETENTION_TTL=7d`;
- `OUTBOX_RETENTION_BATCH_SIZE=500`.

Retention удаляет только старые `SENT`, terminal `FAILED` и `PROCESSED`
consumer events. `PENDING` и `PROCESSING` не входят в delete queries. Каждый
запуск ограничен одним batch на тип записи. Наличие `FAILED` outbox events
пишется в application log только как количество, без payload.

Проверка состояния outbox:

```sql
SELECT status,
       COUNT(*) AS events,
       MIN(created_at) AS oldest_created_at,
       MIN(next_attempt_at) AS next_attempt_at
FROM outbox_events
GROUP BY status
ORDER BY status;
```

После устранения причины оператор может безопасно вернуть конкретное terminal
event в очередь:

```sql
UPDATE outbox_events
SET status = 'PENDING',
    attempts = 0,
    last_error = NULL,
    processing_at = NULL,
    sent_at = NULL,
    next_attempt_at = CURRENT_TIMESTAMP,
    updated_at = CURRENT_TIMESTAMP
WHERE id = 'replace-with-event-uuid'
  AND status = 'FAILED';
```

Listener retry использует exponential backoff. После исчерпания попыток
сообщение reject-ится в соответствующую durable DLQ:

- `rooted.email.verification.dlq`;
- `rooted.email.greeting.dlq`;
- `rooted.leaf.stats.dlq`.

Перед replay из email DLQ устраните причину ошибки и удалите или сбросьте
соответствующую terminal запись `consumer_events` по `event_id`. Затем
перепубликуйте сообщение в `rooted.events` с исходным routing key. Не копируйте
payload или email token в application logs.

Rabbit queue arguments неизменяемы. Если существующие очереди были созданы без
DLX, перед первым запуском этой версии остановите consumers, сохраните или
дождитесь обработки сообщений, удалите три основные очереди и позвольте backend
создать их заново. Альтернатива для управляемого RabbitMQ - заранее применить
эквивалентную broker policy и проверить declarations на staging.

## Production Docker

Production stack запускает приложение и закрытый эксплуатационный контур:

- `frontend`: статическая React-сборка в Nginx;
- `backend`: Spring Boot под непривилегированным пользователем;
- `rabbitmq`: внутренний брокер с постоянным volume;
- `cloudflared`: исходящий HTTPS tunnel без открытого origin-порта;
- `prometheus`: метрики backend, RabbitMQ и tunnel;
- `grafana`: локальная dashboard на `127.0.0.1:3000`.

Frontend проксирует `/api` в backend, поэтому браузер работает с одним origin.
SPA routes направляются в `index.html`. Добавлены security headers, сжатие,
health checks, graceful shutdown и настраиваемый пул PostgreSQL.
Docker проверяет `/actuator/health/liveness`, поэтому временный сбой SMTP не
останавливает веб-приложение. Полный `/actuator/health` оставлен для мониторинга
PostgreSQL, RabbitMQ и почты. Prometheus endpoint доступен только внутри Docker
network и явно закрыт во frontend Nginx.

Скопируйте `deploy/production.env.example` в `deploy/production.env` и настройте:

- замените все пароли и `JWT_SECRET`;
- ранее опубликованные credentials нельзя переносить в production, их нужно отозвать;
- скачайте CA certificate вашего PostgreSQL-провайдера в путь из
  `DB_CA_CERT_FILE`;
- используйте `DB_JDBC_QUERY=sslmode=verify-full&sslrootcert=/run/secrets/postgres-ca.pem`;
- задайте публичный HTTPS URL в `APP_FRONTEND_BASE_URL`;
- задайте production origin в `CORS_ALLOWED_ORIGINS`;
- используйте сильные отдельные credentials для RabbitMQ;
- создайте remotely managed Cloudflare Tunnel и добавьте token в
  `CLOUDFLARE_TUNNEL_TOKEN`;
- задайте случайный `GRAFANA_ADMIN_PASSWORD` длиной не меньше 16 символов;
- оставьте `TRUST_COUNTRY_HEADERS=true` только при запуске через приватный tunnel.

Проверка конфигурации без вывода secret values:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\deploy\preflight.ps1
```

Запуск:

```powershell
docker compose -f compose.production.yml -f compose.cloudflare.yml -f compose.monitoring.yml --env-file deploy/production.env up -d --build
```

Production compose не публикует frontend или backend на host. В Cloudflare Tunnel
создайте public hostname `rootedz.eu` с service URL `http://frontend:80`, включите
IP Geolocation и убедитесь, что Cloudflare передаёт `CF-IPCountry`. Country code
регистрации будет взят только из этого trusted header.

Для локального smoke test без Cloudflare используйте отдельный loopback overlay:

```powershell
docker compose -f compose.production.yml -f compose.local-edge.yml --env-file deploy/production.env up -d --build
```

Frontend Nginx применяет per-IP лимиты: 10 регистраций в минуту, 30 входов в
минуту и 120 write requests в минуту. На Cloudflare создайте такие же или более
строгие rate limiting rules для `/api/auth/register`, `/api/auth/login` и методов
`POST`, `PATCH`, `DELETE`. Origin ports не открывайте в firewall.

Проверка состояния:

```powershell
docker compose -f compose.production.yml -f compose.cloudflare.yml -f compose.monitoring.yml --env-file deploy/production.env ps
docker compose -f compose.production.yml -f compose.cloudflare.yml -f compose.monitoring.yml --env-file deploy/production.env logs --tail 100 backend
```

Если основные RabbitMQ queues уже существовали до появления DLX, дождитесь их
опустошения и один раз выполните безопасную миграцию:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\deploy\rabbitmq\recreate-queues.ps1
```

Скрипт сам остановится, если в любой из трёх queues остались ready или
unacknowledged messages. После пересоздания он проверит DLX arguments.

Prometheus открыт только на `127.0.0.1:9090`, Grafana только на
`127.0.0.1:3000`. Для удалённого сервера подключайтесь через SSH tunnel. Dashboard
`Rootedz overview` и alert rules загружаются автоматически.

Логический PostgreSQL backup и обязательная проверка восстановления:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\deploy\postgres\backup.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\deploy\postgres\restore-check.ps1 -BackupFile .\deploy\backups\rootedz-YYYYMMDD-HHMMSS-utc.dump
```

Запланируйте `backup.ps1` ежедневно вне репозитория и храните зашифрованную копию
на отдельном storage. Минимум раз в месяц запускайте `restore-check.ps1` на
последнем backup. Управляемые snapshots Aiven не заменяют проверку логического
restore.

Перед включением отправки писем опубликуйте записи из
`deploy/dns/rootedz.eu.records.example`, подставив точные SPF и DKIM values от
почтового провайдера. Проверка DNS:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\deploy\dns\verify-email-dns.ps1 -DkimSelector zone -ExpectedSpfInclude _spf.zone.eu
```

## Основные страницы

| URL | Назначение |
| --- | --- |
| `/` | Общая лента и поиск |
| `/login` | Вход по username |
| `/register` | Регистрация |
| `/auth/verify?token=...` | Подтверждение email |
| `/roots/new` | Создание Root |
| `/r/:rootTitle` | Root и его Branches |
| `/r/:rootTitle/new` | Создание Branch |
| `/b/:branchId` | Публикация и Leaves |
| `/u/:username` | Публичный профиль |
| `/settings` | Профиль, email, пароль и удаление аккаунта |

## Проверки

Backend:

```powershell
.\gradlew.bat test
```

Frontend:

```powershell
cd frontend
npm.cmd run lint
npm.cmd run test:run
npm.cmd run build
```

## Архитектура frontend

- React Router отвечает за страницы и навигацию.
- TanStack Query хранит серверные данные и обновляет cache после мутаций.
- `AuthProvider` управляет JWT-сессией и текущим пользователем.
- JWT хранится в `sessionStorage` и удаляется после закрытия вкладки.
- `src/api/` содержит API-клиенты по предметным областям.
- UI написан на обычном CSS без Tailwind и готовой UI-библиотеки.
- IBM Plex Sans и IBM Plex Mono поставляются локально через npm.

## Перед публичным запуском

- `deploy/preflight.ps1` проходит без ошибок.
- Cloudflare Tunnel имеет status `Healthy`, origin ports не опубликованы.
- Rate limiting rules включены в Nginx и Cloudflare.
- Тестовая регистрация получает реальный ISO country code.
- Prometheus targets имеют state `UP`, Grafana dashboard показывает метрики.
- Последний PostgreSQL backup прошёл `restore-check.ps1`.
- `verify-email-dns.ps1` подтвердил SPF, DKIM и enforcing DMARC.
