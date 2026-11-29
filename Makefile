.PHONY: up down status logs test

up:
	docker compose --profile full up -d --build

down:
	docker compose --profile full down

status:
	docker compose --profile full ps

logs:
	docker compose --profile full logs -f --tail=100

test:
	./mvnw -B verify
	cd apps/web && npm test
