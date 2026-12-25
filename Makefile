 # ============================================================
# Messenger — Docker and Maven commands
# ============================================================

# Docker Compose
COMPOSE := docker-compose

# Основной Compose-файл с инфраструктурой:
# PostgreSQL, Kafka, Prometheus, Grafana.
COMPOSE_BASE := -f backend/docker/docker-compose.yml

# Compose-файлы для разных режимов запуска.
COMPOSE_DEV := $(COMPOSE_BASE) -f backend/docker/docker-compose.dev.yml
COMPOSE_PROD := $(COMPOSE_BASE) -f backend/docker/docker-compose.prod.yml

# Maven Wrapper
MVN := cd backend && ./mvnw


# ============================================================
# Служебные цели
# ============================================================

.PHONY: help

# Показать список доступных команд.
help:
	@echo ""
	@echo "Messenger — available commands"
	@echo ""
	@echo "Infrastructure:"
	@echo "  make infra          Start PostgreSQL, Kafka, Prometheus, Grafana"
	@echo ""
	@echo "Application:"
	@echo "  make dev            Start application in development mode"
	@echo "  make prod           Start application in production mode"
	@echo "  make stop-dev       Stop development application"
	@echo "  make stop-prod      Stop production application"
	@echo "  make stop-infra     Stop infrastructure"
	@echo ""
	@echo "Build:"
	@echo "  make build-dev      Build development images"
	@echo "  make build-prod     Build production images"
	@echo ""
	@echo "Tests:"
	@echo "  make format         Apply Spotless formatting"
	@echo "  make unit           Format code and run unit backend tests"
	@echo "  make test           Format code and run all backend tests"
	@echo ""
	@echo "Logs:"
	@echo "  make logs           Show production backend logs"
	@echo "  make logs-dev       Show development backend logs"
	@echo ""
	@echo "Other:"
	@echo "  make ps             Show container status"
	@echo "  make config         Validate production Compose configuration"
	@echo ""


# ============================================================
# Infrastructure
# ============================================================

.PHONY: infra stop-infra

# Запустить общую инфраструктуру:
# PostgreSQL, Kafka, Prometheus, Grafana.
infra:
	$(COMPOSE) $(COMPOSE_BASE) up -d

# Остановить инфраструктуру.
# Данные в Docker volumes сохраняются.
stop-infra:
	$(COMPOSE) $(COMPOSE_BASE) stop


# ============================================================
# Development mode
# ============================================================

.PHONY: dev stop-dev build-dev logs-dev

# Запустить приложение в Dev-режиме.
# Backend и frontend будут пересобраны при необходимости.
dev:
	$(COMPOSE) $(COMPOSE_DEV) up -d --build backend frontend

# Остановить backend и frontend в Dev-режиме.
stop-dev:
	$(COMPOSE) $(COMPOSE_DEV) stop backend frontend

# Собрать Docker images для Dev-режима.
build-dev:
	$(COMPOSE) $(COMPOSE_DEV) build backend frontend

# Посмотреть логи Dev backend.
logs-dev:
	$(COMPOSE) $(COMPOSE_DEV) logs -f backend


# ============================================================
# Production mode
# ============================================================

.PHONY: prod stop-prod build-prod logs

# Запустить приложение в Prod-режиме.
# Frontend собирается как статическое приложение и обслуживается Nginx.
prod:
	$(COMPOSE) $(COMPOSE_PROD) up -d --build backend frontend nginx

# Остановить приложение в Prod-режиме.
stop-prod:
	$(COMPOSE) $(COMPOSE_PROD) stop backend frontend nginx

# Собрать Docker images для Prod-режима.
build-prod:
	$(COMPOSE) $(COMPOSE_PROD) build backend frontend

# Посмотреть логи Production backend.
logs:
	$(COMPOSE) $(COMPOSE_PROD) logs -f backend


# ============================================================
# Tests
# ============================================================

.PHONY: format test unit

# Автоматически исправить форматирование Java-кода.
format:
	cd backend && ./mvnw spotless:apply

# Запустить только unit-тесты.
# Используется Maven Surefire Plugin.
# Интеграционные тесты (*IT) не запускаются.
unit: format
	cd backend && ./mvnw test

# Запустить все тесты:
# Unit-тесты + интеграционные тесты (*IT).
# Интеграционные тесты запускаются через Failsafe,
# если он настроен в pom.xml.
test: format
	cd backend && ./mvnw verify


# ============================================================
# Docker Compose utilities
# ============================================================

.PHONY: ps config

# Показать состояние контейнеров Production-окружения.
ps:
	$(COMPOSE) $(COMPOSE_PROD) ps -a

# Проверить итоговую конфигурацию Production Compose.
config:
	$(COMPOSE) $(COMPOSE_PROD) config
