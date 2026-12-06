COMPOSE = docker compose -f infra/docker-compose.yml

.PHONY: install up down build test lint format

install:
	mvn -q install -DskipTests

up:
	$(COMPOSE) up -d

down:
	$(COMPOSE) down

build:
	mvn -B verify -DskipTests

test:
	mvn -B verify

test-%:
	mvn -B verify -pl services/$* -am

dev-%:
	mvn -pl services/$* spring-boot:run -Dspring-boot.run.profiles=dev

lint:
	mvn -B spotless:check compile

format:
	mvn spotless:apply
