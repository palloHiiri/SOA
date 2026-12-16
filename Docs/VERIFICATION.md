# Проверка 16 ноября 2026

- Maven reactor: все восемь WAR и Common собираются на Java 25.
- Docker Compose: конфигурация валидна, миграции применены без удаления volumes. Все восемь приложений работают на одном Tomcat.
- Полный интеграционный прогон на PostgreSQL, Keycloak, NATS, Conductor и Tomcat: **37 passed**, 230,75 секунды. Использован `Testing/compose-fast.yml`, сокращающий только интервалы опроса. После прогона восстановлены штатные интервалы.
- Сценарии включают права доступа, Clients/Tickets/Booking/Rating, покупку Orders, возврат после списания, истечение оплаты, новые каталоги, публикацию расписания/билетов, поиск по станциям и получение платёжной сессии до оплаты с проверкой владельца.
- Frontend: **20 тестов проходят**, production build, lint и Prettier проходят.
- Контракт APISIX: восемь защищённых API-маршрутов, шесть публичных справочников, вход и SPA fallback проходят проверку.
- Браузер: вход, поиск рейса, неправильная дата поездки, неверный телефон, обязательные поля пассажира, ФИО с цифрами, ограничение длинной строки, будущая дата рождения, неверный паспорт и порядок дат проверены вручную.
- Браузер: сортировка цены, страницы 1/2 и 2/2, пересчёт страниц после фильтрации, совместные фильтры рейса/класса/цены, неверный числовой фильтр и пустые результаты проверены вручную.

Исходная проверка Tickets ожидала три поля bulk-ответа, хотя текущий контракт уже возвращал ещё `tripId`, `carriageSeatId`, `ticketTypeName`. Проверка обновлена до полного точного сравнения шести полей; данные ответа не удалялись ради прохождения теста.

Сведения о новых сервисах, ролях и подготовке рейсов: [CATALOGS.md](CATALOGS.md).

После окончательного ограничения runtime-прав каталогов повторный целевой прогон: **1 passed, 36 deselected**. Сквозной браузерный сценарий дошёл до подтверждённой оплаты и бронирования, корзина очищена.

Снимки интерфейса: [ошибки формы](screenshots/snezhnaya-errors.jpg), [итоговый интерфейс](screenshots/snezhnaya-tickets.jpg).

## Fulfillment additions (2026-11-18)

- Добавлены unit-тесты Templator PDF-генератора и Notification MIME-письма. Docker build теперь выполняет Maven test phase (без `-DskipTests`) и устанавливает DejaVu Sans в build stage.
- Основной Orders Saga integration test расширен до проверки завершённого ticket fulfillment: PDF в `templatorsdb`, SENT delivery в `notificationdb`, письмо и PDF-вложение в Mailpit. Дополнительно проверяется повторная публикация уже обработанных команд в оба durable NATS consumer.
- Проверки добавлены в исходники, но здесь не запускались: доступная среда не содержит Docker/Maven и JDK 25.
- Mailpit `v1.33.1` предоставляет readiness-команду `/mailpit readyz`; тот же healthcheck явно задан в Compose, а тестовый запуск использует `docker compose up --wait`.


## Fulfillment hardening (2026-11-18)

- Removed Templator and Notification completion subjects from `RAILWAY_EVENTS`. Conductor's JSM provider owns dedicated per-subject streams for every event handler; keeping these same subjects in the shared stream prevents the dedicated-stream topology from being provisioned correctly. `Testing/validate_contracts.py` now derives the expected JSM stream names from the event handler files and verifies that they are waited for by `wait-conductor.sh`.
- Templator and Notification pull batches are limited to five; their consumer `ack_wait` is five minutes and Inbox processing locks are four minutes. Transient failures are retried with `nakWithDelay` and exponential backoff instead of waiting for the full fixed NATS `ack_wait`. The method is available in the pinned JNATS 2.20.5 API.
- The full Saga integration scenario now verifies both rejection of unauthenticated PDF reads (`401`) and successful download with the internal fulfillment key (`200`). It also confirms that replaying the same business event does not increment delivery attempts or create another Mailpit message.
- `Testing/validate_contracts.py` passes against the current NATS/Conductor command, result, secret and readiness configuration.
- Docker/Maven/JDK 25 are not available in this editing environment; the Maven build, Liquibase application and full Docker integration suite must still be run on the target machine before calling this a fully verified release.
