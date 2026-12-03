IMAGE ?= voiceguard

.PHONY: build run serve test benchmark benchmark-docker

build:
	docker build -t $(IMAGE) .

# End-to-end demo: audit the sample, evaluate 5000 generated calls, benchmark 20000 calls
run: build
	docker run --rm $(IMAGE) demo

# Web UI and API on http://localhost:8080
serve: build
	docker run --rm -p 8080:8080 $(IMAGE)

test:
	./mvnw test

# 100,000-call benchmark on 1, 2, 4 and 8 threads inside the container (Java 21);
# results are written to ./out/benchmark.md and ./out/benchmark.json
benchmark-docker: build
	mkdir -p out
	docker run --rm -v "$(CURDIR)/out:/app/out" $(IMAGE) benchmark --count 100000 --seed 7 --threads-list 1,2,4,8

benchmark: benchmark-docker
