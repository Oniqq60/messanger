# 🔐 User Service

Сервис управления пользователями и аутентификации для платформы Messenger.

## 📋 О сервисе

User Service предоставляет API для:
- ✅ Регистрации и аутентификации пользователей (по телефону или email)
- ✅ Управления профилями (имя, аватар, био)
- ✅ Ротации refresh-токенов с защитой от replay-атак
- ✅ Аудита действий пользователей
- ✅ Публикации событий в Kafka для интеграции с другими сервисами

### 🔧 Технологический стек

| Компонент | Технология |
|-----------|-----------|
| **Язык** | Java 21 |
| **Фреймворк** | Spring Boot 3.2.3 |
| **API** | gRPC (основной), REST (actuator) |
| **БД** | PostgreSQL 16 + Flyway |
| **Кэш** | Redis 7 |
| **Очереди** | Apache Kafka 3.6 |
| **Auth** | Keycloak (OIDC) + JWT |
| **Resilience** | Resilience4j (Circuit Breaker, Retry) |
| **Observability** | OpenTelemetry + Micrometer + Prometheus |
| **Тесты** | JUnit 5 + Testcontainers |
| **Контейнеры** | Docker + docker-compose |

---

## 🚀 Быстрый старт

### 🔹 Предварительные требования

- Java 21 SDK
- Docker + Docker Compose
- Maven 3.9+

### 🔹 Запуск локально (для разработки)

```bash
# 1. Запустить инфраструктуру (БД, Redis, Kafka, Keycloak)
docker-compose up -d

# 2. Дождаться готовности сервисов 
docker-compose ps

# 3. Запустить приложение
mvn spring-boot:run -Dspring.profiles.active=local

# 3. Проверить health endpoint
curl http://localhost:8081/actuator/health
```

### 🔹 Запуск в контейнере

```bash
# Сборка образа
docker build -t messenger-user-service:latest .

# Запуск с зависимостями (иногда messenger-user-service ручками запускать надо, хз чё он копризнячает)
docker-compose up -d user-service

# Проверка логов
docker-compose logs -f user-service