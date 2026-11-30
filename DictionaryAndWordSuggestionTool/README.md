# Dictionary and Word Suggestion Tool

A Java 17+ terminal application using a local Princeton WordNet dataset. It uses no external libraries, services, database, or GUI.

## Dataset

The project includes the official Princeton WordNet 3.0 source archive and extracted files in `data/WordNet-3.0/`. WordNet is a large lexical database with real noun, verb, adjective, and adverb synsets, definitions, synonyms, examples in some glosses, and antonym links where provided by the source.

The application reads `data/WordNet-3.0/dict/data.noun`, `data.verb`, `data.adj`, and `data.adv` on first launch, then creates `data/dictionary.csv` as a normalized local cache. Subsequent launches load the cache. User additions and removals are kept separately in `data/user_words.csv`; the original WordNet files are not changed. The first load can take a little longer while the cache is written.

If you do not have the included data, download the official Princeton archive:

```sh
curl -L --fail https://wordnetcode.princeton.edu/3.0/WordNet-3.0.tar.gz \
  -o data/WordNet-3.0.tar.gz
tar -xzf data/WordNet-3.0.tar.gz -C data
```

Official source: [Princeton WordNet 3.0](https://wordnetcode.princeton.edu/3.0/WordNet-3.0.tar.gz). Keep the included WordNet `LICENSE` and `COPYING` files with the dataset.

## Run on macOS in VS Code

The project is already arranged in `DictionaryAndWordSuggestionTool/`. To create the expected folders from its parent directory if starting from a fresh copy:

```sh
mkdir -p DictionaryAndWordSuggestionTool/src \
  DictionaryAndWordSuggestionTool/data
```

Open the project folder in VS Code, then open its integrated terminal. Run commands from `DictionaryAndWordSuggestionTool/`:

```sh
cd DictionaryAndWordSuggestionTool
java -version
code .
javac -d out src/*.java
java -cp out Main
```

The `javac` and `java` commands use the JDK already installed on macOS. If Java is missing, install a Java 17+ JDK, then restart VS Code.

From the parent folder, the equivalent open command is:

```sh
code "DictionaryAndWordSuggestionTool"
```

The included source dataset is already extracted. If restoring from only the archive, load it with `tar -xzf data/WordNet-3.0.tar.gz -C data`. The first launch initializes `data/dictionary.csv` from the official WordNet files automatically. Keep the current working directory at the project root when launching so the relative `data/` paths resolve correctly.

## Features

- Search all definitions, parts of speech, synonyms, antonyms, and source examples available for a word.
- Trie prefix suggestions (up to 10 words).
- Alphabetical listing filtered by starting letter and shown in 40-word pages.
- Add and remove entries with append-only persistence separate from the source dataset.
- Random word, word/meaning totals, and persisted search history.

## Quick functionality check

Run `java -cp out Main`, then exercise the menu:

1. Search for `happy` and check its multiple senses and antonym.
2. Request suggestions for `app`.
3. List words beginning with `a` and stop after the first page with `q`.
4. Add a temporary word, search for it, then remove it.
5. Try a random word, review totals, and inspect search history.
6. Exit and restart; confirm user-added entries and totals remain saved.
