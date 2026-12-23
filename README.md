<div align="center">

# 🏋️ Training Service

**Тренировки, упражнения и пользовательские кабинеты в FitFlow**

[![Java](https://img.shields.io/badge/Java-17-orange?logo=openjdk)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.10-brightgreen?logo=springboot)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2025.1.5-6DB33F?logo=spring)](https://spring.io/projects/spring-cloud)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-persistence-4169E1?logo=postgresql)](https://www.postgresql.org/)
[![Kafka](https://img.shields.io/badge/Kafka-events-231F20?logo=apachekafka)](https://kafka.apache.org/)
[![Redis](https://img.shields.io/badge/Redis-cache-DC382D?logo=redis)](https://redis.io/)
[![CI](https://github.com/Maru3022/Training-Servive/actions/workflows/main.yml/badge.svg?branch=feat%2Fauth-logout-refresh-rotation)](https://github.com/Maru3022/Training-Servive/actions/workflows/main.yml)
[![Security](https://github.com/Maru3022/Training-Servive/actions/workflows/security.yml/badge.svg?branch=feat%2Fauth-logout-refresh-rotation)](https://github.com/Maru3022/Training-Servive/actions/workflows/security.yml)

[Обзор платформы](https://github.com/Maru3022/project-hub) · [API-документация](API-DOCUMENTATION.md) · [Kubernetes guide](K8S-GUIDE.md) · [Открытый PR](https://github.com/Maru3022/Training-Servive/pull/7)

</div>

---

## Навигация

- [Задачи сервиса](#-задачи-сервиса)
- [Архитектура](#-архитектура-и-потоки-данных)
- [Инженерные решения](#-ключевые-инженерные-решения)
- [API](#-api)
- [Локальная разработка](#-локальная-разработка)
- [Конфигурация и безопасность](#-конфигурация-и-безопасность)
- [Экосистема FitFlow](#-экосистема-fitflow)

## 🎯 Задачи сервиса

Training Service — бизнес-сервис, отвечающий за тренировочные данные и связанные пользовательские сущности.

| Область | Возможности |
|---|---|
| Тренировки | Создание, чтение, обновление и удаление; фильтрация и пагинация |
| Упражнения | Каталог упражнений и групп мышц |
| Прогресс | История тренировок и агрегированная статистика пользователя |
| Кабинет | Создание персонального Training Cabinet как шага распределённого процесса |
| События | Публикация доменных событий через Transactional Outbox |
| Auth lifecycle | Сценарии выхода, ротации refresh-токенов и отзыва токенов в текущей рабочей ветке |

## 🧭 Архитектура и потоки данных

~~~mermaid
flowchart LR
    Client[Client] --> Gateway[API Gateway]
    Gateway --> Training[Training Service]
    Training --> PG[(PostgreSQL)]
    Training --> Redis[(Redis cache)]
    Training --> Outbox[(Outbox table)]
    Outbox --> Kafka[(Apache Kafka)]
    Kafka <--> Saga[Saga Orchestrator]
    Training -. service discovery .-> Eureka[Eureka Server]
~~~

PostgreSQL — основное хранилище, Redis используется для кэширования отдельных чтений, Kafka — для событийной интеграции, Eureka — для регистрации сервиса в платформе.

## ⚙️ Ключевые инженерные решения

- **Transactional Outbox.** Бизнес-изменение и исходящее событие сохраняются в одной транзакции БД. Отдельный процесс публикует ожидающие события в Kafka.
- **Saga participation.** Сервис обрабатывает команды создания и компенсации персонального кабинета.
- **Идемпотентность.** Повторная доставка команды не должна создавать повторный кабинет для той же операции.
- **Кэширование.** Redis снижает количество повторных чтений из реляционного хранилища.
- **Auth lifecycle.** Ветка развивает сценарии выхода и ротации refresh-токенов. Детали контрактов следует сверять с реализацией и API-документацией.

## 🔌 API

Основные группы REST-ресурсов:

| Ресурс | Назначение |
|---|---|
| **/trainings** | Тренировки, фильтры, пагинация и работа с подходами |
| **/exercises** | Каталог упражнений |
| **/users** | Пользовательские данные, история и статистика |
| **/swagger-ui/index.html** | Интерактивная OpenAPI-документация, если включена конфигурацией |
| **/actuator/health** | Health endpoint |
| **/actuator/prometheus** | Метрики Prometheus, если endpoint разрешён конфигурацией |

Полные контракты и примеры запросов вынесены в **[API-DOCUMENTATION.md](API-DOCUMENTATION.md)**. Доступность служебных и bulk-endpoints зависит от активной конфигурации.

## 🚀 Локальная разработка

**Требования:** JDK 17, Docker для инфраструктурных зависимостей, Maven Wrapper из репозитория.

~~~bash
git clone https://github.com/Maru3022/Training-Servive.git
cd Training-Servive

# Сборка и весь доступный набор Maven-проверок
./mvnw clean verify

# Локальный запуск
./mvnw spring-boot:run
~~~

Для полноценного запуска требуются PostgreSQL, Kafka и Redis в соответствии с активным Spring-профилем. Для интеграции с платформой также потребуется Eureka Server. Адреса и параметры подключения задаются конфигурацией Spring и переменными окружения.

<details>
<summary><strong>Проверки и эксплуатационные документы</strong></summary>

- **API-DOCUMENTATION.md** — HTTP-контракты и примеры.
- **K8S-GUIDE.md** — развёртывание и эксплуатационные сценарии Kubernetes.
- **GitHub Actions** — CI/CD и Security workflows доступны по бейджам в шапке.

</details>

## 🔐 Конфигурация и безопасность

- Не храните JWT-секреты, пароли БД и API-ключи в Git.
- Для локального запуска задавайте собственные случайные значения секретов.
- Не публикуйте внутренние порты БД, Redis и Kafka наружу без необходимости.
- Проверяйте фактические параметры в конфигурации активного профиля: local, CI и Kubernetes могут отличаться.

## 🧩 Экосистема FitFlow

| Компонент | Роль |
|---|---|
| [API Gateway](https://github.com/Maru3022/API_Gateway) | Внешняя точка входа и маршрутизация |
| [Eureka Server](https://github.com/Maru3022/Eureka-server) | Service discovery |
| [Saga Orchestrator](https://github.com/Maru3022/Saga-Orchestrator) | Координация и компенсация шагов |
| [Trains Service](https://github.com/Maru3022/Trains-Service) | Тренировочные расчёты и прогресс |
| [Nutrition Service](https://github.com/Maru3022/Training-Nutrition) | Питание и КБЖУ |
| [Notification Service](https://github.com/Maru3022/Training_Notification) | Асинхронные уведомления |
| [Recommendation Service](https://github.com/Maru3022/Recommendation-Service) | Лента и поиск |

---

<sub>FitFlow · Training Service · Возможности и готовность отдельных сценариев зависят от активной ветки и подтверждаются CI/runtime-проверками.</sub>
