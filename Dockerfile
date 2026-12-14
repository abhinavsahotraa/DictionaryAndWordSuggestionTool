FROM eclipse-temurin:21-jdk AS build

WORKDIR /app
COPY DictionaryAndWordSuggestionTool/src/ ./src/
RUN mkdir -p out && javac --release 21 -d out src/*.java

FROM eclipse-temurin:21-jdk

WORKDIR /app
COPY --from=build /app/out ./out/
COPY DictionaryAndWordSuggestionTool/web/ ./web/
COPY DictionaryAndWordSuggestionTool/data/dictionary.csv ./data/dictionary.csv
COPY DictionaryAndWordSuggestionTool/data/WordNet-3.0/dict/ ./data/WordNet-3.0/dict/

EXPOSE 10000
ENV PORT=10000

CMD ["java", "-cp", "out", "WebServer"]
