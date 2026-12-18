COMPOSE = docker compose -f .dev/docker-compose.yml

.PHONY: down_dev pull_dev up_dev up_dev_d logs_dev

down_dev:
	$(COMPOSE) down -v

pull_dev:
	$(COMPOSE) pull

up_dev: down_dev pull_dev
	$(COMPOSE) up

up_dev_d: down_dev pull_dev
	$(COMPOSE) up -d --wait

logs_dev:
	$(COMPOSE) logs -f
