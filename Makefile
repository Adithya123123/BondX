.PHONY: run test benchmark build down

run:
	docker compose up --build

down:
	docker compose down

build:
	./mvnw clean package -DskipTests -B

test:
	./mvnw test -B

benchmark:
	./mvnw test -Dtest=BondXPerformanceBenchmarkTest -B
