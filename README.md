# Backend

## Структура модулей Java и стек

- **`common`** - общее.
- **`data-service`** - порт `8080`, именно к нему обращается фронтенд.
- **`analyst-service`** - порт `8081` - микро-сервис аналитики.

**Стек:** Java 26, Maven, Spring Boot 4.1.1 (WebMVC, Actuator, Data JPA, AMQP, Flyway), PostgreSQL 17, RabbitMQ 4, Springdoc OpenAPI, Spring REST Docs.

## Порты микро-сервисов
- data-service - 8080 (DATA_SERVER_PORT);
- analyst-service - 8081 (ANALYST_SERVER_PORT);
- postgres - 5433 на хосте (DB_DOCKER_PORT), 5432 внутри Docker (и 5432 у локального PostgreSQL);
- rabbitmq - 5672 AMQP (RABBITMQ_PORT) и 15672 веб-панель (RABBITMQ_UI_PORT).

---

## Запуск
Для запуска нужно иметь Docker Desktop, а также создать заполненный файл `.env` (пример в .env.example).
### Вариант А: весь стек в Docker
Сам запуск:
```bash
docker compose --profile app up -d --build
```
Команда запускает и фронтенд: он включён в образ `data-service` и доступен по адресу http://localhost:8080/index.html.
Фронтенд обращается к API на том же адресе, отдельный сервер для него не требуется.
Перед запуском остановите локально запущенные Java-сервисы на портах 8080 и 8081.
В этом варианте используется PostgreSQL внутри Docker, а не локальная база на порту 5432.

Статус и healthcheck контейнеров:
```bash
docker compose --profile app ps
```
Логи сервисов:
```bash
docker compose --profile app logs -f data-service analyst-service
```
Остановка (данные в PostgreSQL и RabbitMQ сохраняются)
```bash
docker compose --profile app down
```
### Вариант Б: инфраструктура в Docker, а сервисы в IDEA
В .env в DB_URL должен быть правильный порт:
```bash
   DB_URL=jdbc:postgresql://localhost:5433/navigator
```
Запустить PostgreSQL и RabbitMQ:
```bash
docker compose up -d
```
Затем запускать локально сначала data-service, а потом analyst-service.

Статус и healthcheck контейнеров postgres и rabbitmq:
```bash
docker compose ps
```
Логи инфраструктуры:
```bash
docker compose logs -f postgres rabbitmq
```
Остановка (данные сохранятся):
```bash
docker compose down
```
Также в этом варианте можно указать свою локальную базу данных вместо БД в Docker. Для этого в DB_URL нужно изменить порт на порт своей локальной БД (например 5432):
```env
   DB_URL=jdbc:postgresql://localhost:5432/navigator
```
В этом режиме в Docker достаточно поднять только RabbitMQ (без лишнего контейнера postgres):
```bash
docker compose up -d rabbitmq
```

## Сброс базы данных в Docker при тестировании
Быстрое пересоздание БД внутри запущенного контейнера (оставляет очередь RabbitMQ и контейнер БД):
```bash
docker exec -i navigator-postgres psql -U navigator -d postgres -v ON_ERROR_STOP=1 -c "DROP DATABASE IF EXISTS navigator WITH (FORCE);" -c "CREATE DATABASE navigator OWNER navigator;"
```
После пересоздания БД перезапустите data-service, чтобы Flyway заново применил миграции. Команда для варианта, где data-service запущен через docker:
```bash
docker compose --profile app restart data-service
```
Полный сброс томов Docker (postgres_data и rabbitmq_data) и пересоздание с нуля:
```bash
docker compose --profile app down -v
docker compose --profile app up -d --build
```

## Документация и тестирование API для фронтенда
### Интерактивное тестирование (Swagger UI)
http://localhost:8080/swagger-ui/index.html (требуется запущенный data-service)
### Полная спецификация и контракт API (Spring REST Docs)
http://localhost:8080/docs/index.html (требуется запущенный data-service)
> Примечание: Актуальная версия REST Docs формируется во время прогона тестов data-service и сборки пакета:
> ```bash
> mvn clean package
> # или только для модуля data-service:
> mvn -pl data-service -am test prepare-package
> ```
> Офлайн-версия сохраняется в файл ./data-service/target/generated-docs/index.html (можно открыть напрямую в браузере без запуска сервера).

## Сервисные эндпоинты и веб-интерфейсы
- Фронтенд: http://localhost:8080/index.html
- Healthcheck data-service: http://localhost:8080/actuator/health
- Healthcheck analyst-service: http://localhost:8081/actuator/health
- RabbitMQ Management UI: http://localhost:15672 (логин/пароль по умолчанию: navigator / navigator)
- PostgreSQL в Docker: localhost:5433, БД navigator, логин/пароль: navigator / navigator
