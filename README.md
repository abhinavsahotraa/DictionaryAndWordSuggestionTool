# DictionaryAndWordSuggestionTool

A Java 21 dictionary and word-suggestion application with a browser interface served by its Java backend. The existing WordNet 3.0 data and `data/dictionary.csv` provide the dictionary; the CSV is loaded directly when present.

## Requirements

- Java 21 or later for local development.
- Docker for container builds and local container runs.

## Local development

Run commands from the repository root.

Compile the Java sources:

```sh
javac --release 21 -d DictionaryAndWordSuggestionTool/out DictionaryAndWordSuggestionTool/src/*.java
```

Start the web application (the default port is 10000):

```sh
cd DictionaryAndWordSuggestionTool
java -cp out WebServer
```

Open <http://localhost:10000>. Set `PORT` to use another port and `DATA_DIR` to store user changes and search history outside `data/`. The command-line version is available with `java -cp out Main`.

## Docker

Build and run from the repository root:

```sh
docker build -t dictionary-word-suggestion-tool .
docker run --rm -p 10000:10000 \
  -e PORT=10000 \
  -e DATA_DIR=/var/data \
  -v dictionary-data:/var/data \
  dictionary-word-suggestion-tool
```

Visit <http://localhost:10000>. The image compiles the existing Java sources, serves the existing `web/` assets, and includes the dictionary CSV and WordNet dictionary files as a fallback. Runtime updates are written to `DATA_DIR`; the bundled WordNet data is not changed.

## Deploy to Render

Deploy the repository as **one Web Service**:

1. In Render, create a **New Web Service** and connect this repository.
2. Select **Docker** as the runtime. Leave the Root Directory blank and use the root `Dockerfile`.
3. Add a persistent disk with mount path `/var/data`.
4. Add the environment variable `DATA_DIR=/var/data`.
5. Deploy. Render supplies `PORT`; the server binds to `0.0.0.0` and uses that value. If `PORT` is not set, it uses port `10000`.

The Java server serves both the frontend and API on the same Render URL, so no separate static-site service or CORS setup is required. Changes to user-added/deleted words and search history survive redeploys when the disk is mounted at `/var/data`.

### Environment variables

| Variable | Required | Default | Description |
| --- | --- | --- | --- |
| `PORT` | No locally; Render sets it | `10000` | HTTP port to listen on. Must be between 1 and 65535. |
| `DATA_DIR` | Recommended on Render | `<project>/data` | Writable directory for `user_words.csv`, `search_history.txt`, and a generated dictionary cache if needed. Set to `/var/data` when using a Render disk. |

The bundled `data/dictionary.csv` is read as the base dictionary when available. It is not replaced when `DATA_DIR` points elsewhere. WordNet source files remain available as a fallback if the CSV is absent.

## API endpoints

All API paths are served by the same Java web server as the frontend.

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/api/search?word=WORD` | Look up a word. Add `track=false` to omit it from search history. |
| `GET` | `/api/suggest?prefix=PREFIX` | Return word suggestions for a prefix. |
| `GET` | `/api/browse?letter=A&page=1` | Browse a page of words by letter; use `letter=ALL` for all words. |
| `GET` | `/api/random` | Return a random dictionary entry. |
| `GET` | `/api/stats` | Return dictionary and search statistics. |
| `GET` | `/api/history` | Return search history and total searches. |
| `DELETE` | `/api/history` | Clear search history. |
| `POST` | `/api/words` | Add a word. JSON body accepts `word`, `meaning` (or `definition`), optional `partOfSpeech`, `synonyms`, `antonyms`, and `examples`. |
| `DELETE` | `/api/words?word=WORD` | Remove a word from the live dictionary and record the removal. |

Searches for missing words return `404`; invalid request parameters return an appropriate `4xx` response.
