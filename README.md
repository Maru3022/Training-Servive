<div align="center">

# 🏋️ Training Service

**Тренировки, упражнения и прогресс пользователя — доменный сервис FitFlow.**

[FitFlow overview](https://github.com/Maru3022/project-hub) · [GitHub Actions](https://github.com/Maru3022/Training-Servive/actions) · [Kubernetes guide](K8S-GUIDE.md)

![Java 17](https://img.shields.io/badge/Java-17-orange?logo=openjdk)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-4.1.4-6DB33F?logo=springboot)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Flyway-4169E1?logo=postgresql)
![Kafka](https://img.shields.io/badge/Kafka-events-231F20?logo=apachekafka)
![Redis](https://img.shields.io/badge/Redis-cache-DC382D?logo=redis)
![Docker](https://img.shields.io/badge/Docker-ready-2496ED?logo=docker)

</div>

---

## ✨ Что это

Training Service отвечает за тренировочную часть FitFlow: хранит тренировки и подходы, поддерживает каталог упражнений, предоставляет пользовательскую историю и агрегированную статистику. Кроме синхронного REST API, сервис участвует в событийных сценариях платформы через Kafka.

> **Роль в системе:** бизнес-сервис за API Gateway. Внутри платформы обнаруживается через Eureka, хранит данные в PostgreSQL, использует Redis и обменивается событиями через Kafka.

## 🧭 Навигация

- [Возможности](#-возможности)
- [Архитектура](#-архитектура-и-потоки-данных)
- [API](#-api)
- [События и Saga](#-события-и-saga)
- [Технологии](#-технологический-стек)
- [Запуск и проверки](#-локальный-запуск-и-проверки)
- [Связанные репозитории](#-экосистема-fitflow)

## 🚀 Возможности

| Область | Что реализовано |
|---|---|
| Тренировки | Создание, чтение, обновление и удаление тренировок; фильтрация по пользователю, статусу и датам; пагинация |
| Подходы | Изменение веса, повторений и порядка; удаление подхода из тренировки |
| Каталог упражнений | CRUD упражнений и групп мышц |
| Пользовательская история | Список тренировок пользователя и статистика по объёму, частоте и упражнениям |
| Интеграция | Kafka-события, участие в Saga создания пользователя |
| Разработка и тестирование | Bulk-load сценарий для тестовых данных и нагрузочных прогонов |

## 🗺 Архитектура и потоки данных

```mermaid
flowchart LR
    Client[Клиент] --> Gateway[API Gateway]
    Gateway -->|lb://training-service| Training[Training Service]
    Training <-->|регистрация и discovery| Eureka[(Eureka)]
    Training --> DB[(PostgreSQL)]
    Training --> Cache[(Redis)]
    Training <--> Kafka{{Apache Kafka}}
    Saga[Saga Orchestrator] -->|команды кабинета| Kafka
    Kafka -->|ответы и события| Saga
```

### Основные архитектурные решения

- **Transactional Outbox.** Доменное изменение и запись исходящего события сохраняются в одной транзакции. Отдельный OutboxProcessor публикует ожидающие события в Kafka.
- **Идемпотентность Saga.** Повторная команда с тем же correlationId не должна создавать второй кабинет.
- **Компенсация.** Если дальнейший шаг CREATE_PROGRAM завершается ошибкой, сервис обрабатывает команду компенсации и помечает созданный кабинет как удалённый.
- **Кэширование.** Чтение тренировки по идентификатору использует Redis-кэш.

## 🔌 API

Ключевые REST-операции сервиса. Пути указаны полностью, вместе с API-префиксом:

| Метод | Endpoint | Назначение |
|---|---|---|
| POST | `/api/v1/auth/register` | Регистрация пользователя |
| POST | `/api/v1/auth/login` | Вход пользователя |
| POST | `/api/v1/auth/refresh` | Обновление access token |
| POST | `/api/v1/trainings` | Создать тренировку |
| GET | `/api/v1/trainings` | Получить список с фильтрами и пагинацией |
| GET | `/api/v1/trainings/{id}` | Получить тренировку |
| PUT | `/api/v1/trainings/{id}` | Полностью обновить тренировку |
| DELETE | `/api/v1/trainings/{id}` | Удалить тренировку |
| PATCH | `/api/v1/trainings/sets/{setId}` | Изменить параметры подхода |
| DELETE | `/api/v1/trainings/exercises/{exerciseId}` | Удалить подход/упражнение из тренировки |
| GET | `/api/v1/users/me` | Получить профиль текущего пользователя |
| GET | `/api/v1/users/{id}/trainings` | История тренировок пользователя |
| GET | `/api/v1/users/{id}/stats` | Агрегированная статистика пользователя |
| GET | `/api/v1/exercises` | Каталог упражнений |
| GET | `/api/v1/exercises/{id}` | Получить упражнение по ID |
| POST | `/api/v1/exercises` | Добавить упражнение в каталог |
| PUT | `/api/v1/exercises/{id}` | Обновить упражнение |
| DELETE | `/api/v1/exercises/{id}` | Удалить упражнение |

Для user-scoped операций контроллеры ожидают `X-User-Id`; операции с проверкой роли также используют `X-User-Role`. В интеграционном потоке FitFlow эти заголовки формирует доверенный API Gateway после проверки JWT.

<details>
<summary><strong>Служебные и документационные endpoints</strong></summary>

| Endpoint | Назначение |
|---|---|
| `/swagger-ui/index.html` | Swagger UI |
| `/v3/api-docs` | OpenAPI JSON |
| `/actuator/health` | Health check |
| `/actuator/prometheus` | Метрики Prometheus |
| `/api/v1/trainings/bulk-load?count=&batchSize=` | Генерация тестовых данных; требует административную роль, использовать только в контролируемой среде |

</details>

## 🔁 События и Saga

В сценарии CREATE_PROGRAM Training Service получает команду создания пользовательского кабинета, создаёт его идемпотентно и отправляет ответ оркестратору. При необходимости обрабатывает компенсирующую команду.

| Topic | Направление | Назначение |
|---|---|---|
| saga.cabinet.create | Consume | Создать кабинет |
| saga.cabinet.response | Produce | Результат шага Saga |
| saga.cabinet.compensate | Consume | Компенсировать созданный кабинет |
| Доменные события Training | Produce | Изменения тренировочной области через Outbox |

## 🧰 Технологический стек

| Слой | Технологии |
|---|---|
| Runtime | Java 17, Spring Boot 4.1.4 |
| API | Spring Web, Validation, Springdoc OpenAPI |
| Persistence | Spring Data JPA, PostgreSQL, Flyway |
| Cache | Redis |
| Messaging | Spring Kafka, Transactional Outbox, Saga |
| Discovery | Netflix Eureka Client |
| Observability | Actuator, Micrometer, Prometheus |
| Delivery | Docker, Kubernetes manifests |
| Testing | JUnit 5, MockMvc; k6-профиль для нагрузочных сценариев |

## ⚡ Локальный запуск и проверки

### Требования

- JDK 17+
- Maven Wrapper из репозитория
- PostgreSQL, Redis и Kafka
- Eureka Server — если нужна регистрация в Service Discovery

### Собрать и проверить

```bash
./mvnw clean verify
```

### Запустить приложение

```bash
./mvnw spring-boot:run
```

По текущей конфигурации README сервис слушает порт **8085**.

| Проверка | URL |
|---|---|
| Swagger UI | http://localhost:8085/swagger-ui/index.html |
| Health | http://localhost:8085/actuator/health |
| Prometheus | http://localhost:8085/actuator/prometheus |

<details>
<summary><strong>Kubernetes и нагрузочное тестирование</strong></summary>

Kubernetes-манифесты и порядок развёртывания описаны в [K8S-GUIDE.md](K8S-GUIDE.md). В репозитории также есть k6 Job и профиль нагрузочного сценария.

```bash
kubectl apply -f k8s/namespace.yaml
kubectl apply -f k8s/postgres/
kubectl apply -f k8s/redis/
kubectl apply -f k8s/kafka/
kubectl apply -f k8s/app/
kubectl apply -f k8s/monitoring/
```

Команды применяйте к подготовленному кластеру и проверенной конфигурации окружения.

</details>

## 🔗 Экосистема FitFlow

| Компонент | Ответственность |
|---|---|
| [Project Hub](https://github.com/Maru3022/project-hub) | Архитектурная карта платформы |
| [API Gateway](https://github.com/Maru3022/API_Gateway) | Входной HTTP-маршрут |
| [Eureka Server](https://github.com/Maru3022/Eureka-server) | Service discovery |
| [Saga Orchestrator](https://github.com/Maru3022/Saga-Orchestrator) | Координация распределённых процессов |
| [Trains Service](https://github.com/Maru3022/Trains-Service) | Логи тренировок и спортивная статистика |
| [Nutrition Service](https://github.com/Maru3022/Training-Nutrition) | Питание и КБЖУ |
| [Notification Service](https://github.com/Maru3022/Training_Notification) | Email и push-уведомления |
| [Recommendation Service](https://github.com/Maru3022/Recommendation-Service) | Лента и рекомендации |
| [Local Runtime](https://github.com/Maru3022/fitflow-local) | Локальная интеграционная среда |

---

<p align="center"><sub>Training Service · один из доменных компонентов FitFlow</sub></p>


## Текущая конфигурация сборки

| Параметр | Версия в текущем `main` |
|---|---|
| Java | 17 |
| Spring Boot | 4.1.4 |
| Spring Cloud | 2025.1.6 |

Источник истины для этих значений — `pom.xml` текущей ветки. Интеграционный runtime FitFlow может закреплять отдельный проверенный commit сервиса в `fitflow-local/runtime-manifest.json`; такой pin не меняет версию default branch этого репозитория.
