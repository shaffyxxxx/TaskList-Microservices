
# TaskList — Microservices Application

## 1. Описание проекта

TaskList — приложение для управления задачами пользователей, построенное на микросервисной архитектуре.

Система разделена на четыре независимых сервиса:

- **API Gateway** — единая точка входа для клиентских запросов.
- **Users Service** — создание, просмотр и удаление пользователей.
- **Tasks Service** — создание, просмотр, изменение и удаление задач.
- **Notifications Service** — получение уведомлений о действиях с задачами.

Для хранения информации используется PostgreSQL 16.

## 2. Используемые технологии

- Java 21
- Maven
- Docker
- Docker Compose
- PostgreSQL 16
- JDBC
- HTTP API
- Jackson

## 3. Архитектура системы

```text
                    CLIENT
                       |
                       v
               API GATEWAY :8080
                       |
          +------------+------------+
          |            |            |
          v            v            v
     USERS SERVICE  TASKS SERVICE  NOTIFICATIONS
        :8081         :8082        SERVICE :8083
                         |
                +--------+--------+
                |                 |
                v                 v
           USERS SERVICE     NOTIFICATIONS
                |             SERVICE
                v
             POSTGRESQL 16
```

Все сервисы запускаются в Docker-контейнерах и взаимодействуют через внутреннюю Docker-сеть.

## 4. Структура проекта

```text
TaskList-Microservices/
├── gateway/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── users-service/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── tasks-service/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── notifications-service/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── db/
│   └── init/
│       └── 01-schema.sql
├── docs/
├── docker-compose.yml
└── README.md
```

## 5. Запуск проекта

Для запуска необходимы Docker Engine и Docker Compose.

Перейдите в корневую папку проекта:

```bash
cd TaskList-Microservices
```

Соберите образы и запустите все сервисы:

```bash
docker compose up -d --build
```

Посмотрите состояние контейнеров:

```bash
docker compose ps
```

Посмотрите логи:

```bash
docker compose logs
```

Остановите приложение:

```bash
docker compose down
```

Остановите приложение и удалите базу данных вместе с volume:

```bash
docker compose down -v
```

**Внимание:** последняя команда удаляет сохранённые данные PostgreSQL.

## 6. API Gateway

Все основные запросы можно отправлять через порт `8080`.

### Проверка пользователей

Создание пользователя:

```bash
curl -X POST http://localhost:8080/users \
  -H "Content-Type: application/json" \
  -d '{"name":"Alex","email":"alex@example.com"}'
```

Получение всех пользователей:

```bash
curl http://localhost:8080/users
```

Получение пользователя по ID:

```bash
curl http://localhost:8080/users/1
```

Удаление пользователя:

```bash
curl -X DELETE http://localhost:8080/users/1
```

### Проверка задач

Создание задачи:

```bash
curl -X POST http://localhost:8080/tasks \
  -H "Content-Type: application/json" \
  -d '{"userId":1,"title":"Complete coursework","description":"Finish the microservices project"}'
```

Получение всех задач:

```bash
curl http://localhost:8080/tasks
```

Получение задачи по ID:

```bash
curl http://localhost:8080/tasks/1
```

Изменение задачи:

```bash
curl -X PUT http://localhost:8080/tasks/1 \
  -H "Content-Type: application/json" \
  -d '{"title":"Complete coursework","description":"Project completed","completed":true}'
```

Удаление задачи:

```bash
curl -X DELETE http://localhost:8080/tasks/1
```

### Проверка уведомлений

```bash
curl http://localhost:8080/notifications
```

Уведомления о создании, изменении и удалении задач можно посмотреть в логах:

```bash
docker compose logs notifications-service
```

## 7. Проверка сохранения данных

PostgreSQL использует Docker volume `db_data`.

Посмотреть список volumes:

```bash
docker volume ls
```

Проверить данные в базе:

```bash
docker compose exec db psql -U tasklist -d tasklist
```

Посмотреть пользователей:

```sql
SELECT * FROM users;
```

Посмотреть задачи:

```sql
SELECT * FROM tasks;
```

Выйти из PostgreSQL:

```sql
\q
```

Данные сохраняются после остановки и повторного запуска контейнеров, пока Docker volume не удалён.

## 8. Проверка логов и контейнеров

Состояние контейнеров:

```bash
docker compose ps
```

Логи сервиса пользователей:

```bash
docker compose logs users-service
```

Логи сервиса задач:

```bash
docker compose logs tasks-service
```

Логи сервиса уведомлений:

```bash
docker compose logs notifications-service
```

## 9. Сценарий демонстрации

1. Запустить все сервисы с помощью Docker Compose.
2. Создать пользователя через API Gateway.
3. Создать задачу для этого пользователя.
4. Получить список задач.
5. Изменить статус задачи на выполненный.
6. Проверить уведомление в логах.
7. Проверить содержимое таблиц PostgreSQL.
8. Перезапустить контейнеры и убедиться, что данные сохранились.

## 10. Docker Compose и хранение данных

Все сервисы объединены общей сетью `tasklist-net`.

PostgreSQL использует образ `postgres:16`.

Для постоянного хранения данных используется volume:

```yaml
volumes:
  db_data:
```

Таким образом, данные базы не теряются при обычной остановке и повторном запуске контейнеров.

## 11. Итог

В проекте реализованы четыре микросервиса, API Gateway, взаимодействие между сервисами по HTTP, хранение данных в PostgreSQL 16 и контейнеризация с помощью Docker.

Для управления всей системой используется Docker Compose.
