# yubi-challenge-voice-safety
Real-time safety and compliance auditor for AI voice agents in fin-tech calls (RBI-aligned rules, invariant-tested)

## Run with Docker

With `make`:

| Target | What it does |
|---|---|
| `make run` | Build the image and run the end-to-end demo (audit the sample, evaluate 5000 generated calls, benchmark 20000 calls) |
| `make serve` | Build the image and serve the UI and API on http://localhost:8080 |
| `make test` | Run the test suite with the Maven wrapper |
| `make benchmark-docker` | Benchmark 100,000 generated calls on 1, 2, 4 and 8 threads inside the container (Java 21); writes `out/benchmark.md` (`make benchmark` does the same) |

Without `make`, the same commands:

```sh
docker build -t voiceguard .
docker run --rm voiceguard demo
docker run --rm -p 8080:8080 voiceguard
./mvnw test
docker run --rm -v "$(pwd)/out:/app/out" voiceguard benchmark --count 100000 --seed 7 --threads-list 1,2,4,8
```

Health check in server mode: `curl http://localhost:8080/api/health`.
