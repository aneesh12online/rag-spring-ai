# Retrieval-Augmented Generation with Spring AI: companion code

Code for the book *Retrieval-Augmented Generation with Spring AI: From First Principles to Production RAG on Spring Boot 4* by Aneesh Kumar.

Spring Boot 4.2.1, Spring AI 2.1.1, Java 21, PostgreSQL 17 with pgvector.

## Prerequisites

- JDK 21 or newer. Maven is not needed, the wrapper `./mvnw` (Windows: `mvnw.cmd`) downloads it.
- Docker, for the database and for the tests.
- A chat model for running the applications: an OpenAI key, or any server with an OpenAI-compatible interface (Ollama, Docker Model Runner, llama.cpp, vLLM). The tests need no model and no key.

The embedding model (all-MiniLM-L6-v2) runs inside the JVM.

## Run the tests

```bash
./mvnw verify
```

The first run downloads container images (PostgreSQL, Redis, Elasticsearch, Neo4j) and the native library of PyTorch. If the download from `publish.djl.ai` is blocked, take the library from Maven Central with a profile: `-Pnative-linux`, `-Pnative-windows` or `-Pnative-mac` (Apple silicon).

## Run an application

```bash
docker compose up -d                    # PostgreSQL on port 5433
./mvnw install -DskipTests

export CHAT_URL=http://localhost:11434/v1 CHAT_MODEL=your-model CHAT_TEMPERATURE=0
# or: export OPENAI_API_KEY=... CHAT_MODEL=...

java -jar m02-first-rag/target/m02-first-rag-1.0.0.jar
```

```bash
curl localhost:8080/ask -H 'Content-Type: application/json' \
  -d '{"text":"How large may a ZIP download be?"}'
```

All settings are listed in `.env.example`. The modules share one database. Run one application at a time, and start with an empty database when you move to another module: `docker compose down -v`, then `docker compose up -d`.

## Chapters and modules

| Chapter | Module | Try |
|---|---|---|
| 2 to 8 | `m00-common`, `lab` | The experiments of Part 1, see below |
| 12 Foundations | `m01-foundations` | `GET /plain?question=`, `GET /rag?question=` |
| 13 First application | `m02-first-rag` | `POST /ask` |
| 14 Ingestion | `m03-ingestion` | `POST /sources` (multipart `file`, `audience`), `--harborline.folder=/path` |
| 15 Vector stores | `m04-vector-stores` | Tests only |
| 16 Modular RAG | `m05-modular-rag` | `GET /ask?question=` |
| 17 Hybrid search, reranking | `m06-hybrid-rerank` | `GET /search?question=&rerank=false`, `GET /ask?question=` |
| 18 Advanced patterns | `m07-advanced` | `GET /route`, `/corrective`, `/agent` with `?question=`. Needs `docker compose --profile graph up -d` |
| 19 Conversations | `m08-conversation` | `POST /conversations/{id}/messages`, `/conversations/{id}/stream` |
| 20 Evaluation | `m09-evaluation` | `--spring.profiles.active=report`, run it inside the module folder |
| 21 Production | `m10-production` | `POST /ask` as `anna:demo` or `sam:demo` |
| 22 Capstone | `m11-capstone` | http://localhost:8080 as `anna` or `sam`, password `demo` |

The users and passwords are for the demonstration only.

## The experiments of Part 1

```bash
./mvnw install -DskipTests
./mvnw -pl lab compile exec:java                                                      # chunking, similarity, hybrid, thresholds
RERANK_URL=http://localhost:8082 ./mvnw -pl lab compile exec:java                     # with a reranker
./mvnw -pl lab compile exec:java -Dlab.main=com.example.harborline.lab.IndexLab       # HNSW, needs the database
```

A reranker for Chapters 8 and 17, for example with llama.cpp:

```bash
llama-server -m qwen3-reranker-0.6b.gguf --rerank --port 8082 -c 4096
```

## License

MIT for the code. The model all-MiniLM-L6-v2 is published by its authors under the Apache 2.0 license. The articles of the fictional company Harborline were written for this book.
