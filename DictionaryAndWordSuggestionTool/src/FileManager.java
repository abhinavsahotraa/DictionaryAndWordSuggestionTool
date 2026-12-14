import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FileManager {
    private static final String[] BASE_HEADER =
            {"word", "part_of_speech", "definition", "synonyms", "antonyms", "examples"};
    private static final String[] PATCH_HEADER =
            {"operation", "word", "part_of_speech", "definition", "synonyms", "antonyms", "examples"};
    private static final Pattern EXAMPLE_PATTERN = Pattern.compile("\"([^\"]+)\"");

    private final Path dataDirectory;
    private final Path sourceDataDirectory;
    private final Path baseFile;
    private final Path cachedBaseFile;
    private final Path userFile;
    private final Path historyFile;

    public FileManager(Path projectDirectory) {
        Path projectRoot = projectDirectory.toAbsolutePath().normalize();
        sourceDataDirectory = projectRoot.resolve("data");
        String configuredDataDirectory = System.getenv("DATA_DIR");
        if (configuredDataDirectory == null || configuredDataDirectory.isBlank()) {
            dataDirectory = sourceDataDirectory;
        } else {
            Path configuredPath = Path.of(configuredDataDirectory);
            dataDirectory = (configuredPath.isAbsolute()
                    ? configuredPath : projectRoot.resolve(configuredPath)).normalize();
        }
        baseFile = sourceDataDirectory.resolve("dictionary.csv");
        cachedBaseFile = dataDirectory.resolve("dictionary.csv");
        userFile = dataDirectory.resolve("user_words.csv");
        historyFile = dataDirectory.resolve("search_history.txt");
    }

    public void loadDictionary(DictionaryManager manager) throws IOException {
        Files.createDirectories(dataDirectory);
        if (Files.isRegularFile(baseFile) && hasDataRows(baseFile)) {
            loadBaseCsv(manager, baseFile);
        } else if (Files.isRegularFile(cachedBaseFile) && hasDataRows(cachedBaseFile)) {
            loadBaseCsv(manager, cachedBaseFile);
        } else {
            loadWordNet(manager);
            saveBaseDictionary(manager, cachedBaseFile);
        }
        ensurePatchHeader();
        if (!Files.exists(historyFile)) {
            saveSearchHistory(List.of(), 0);
        }
        loadUserChanges(manager);
    }

    private boolean hasDataRows(Path path) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return reader.readLine() != null && reader.readLine() != null;
        }
    }

    private void loadBaseCsv(DictionaryManager manager, Path dictionaryFile) throws IOException {
        readDictionaryCsv(dictionaryFile, (word, sense) -> {
            DictionaryEntry entry = new DictionaryEntry(word);
            entry.addSense(sense);
            manager.addBaseEntry(entry);
        });
    }

    private void loadWordNet(DictionaryManager manager) throws IOException {
        Path dictionaryDirectory = findWordNetDirectory();
        if (dictionaryDirectory == null) {
            throw new IOException("WordNet dictionary files were not found. See README.md for the official "
                    + "download and extraction instructions.");
        }

        ArrayList<Synset> synsets = new ArrayList<>();
        Map<String, Synset> byOffset = new HashMap<>();
        String[] extensions = {"noun", "verb", "adj", "adv"};
        for (String extension : extensions) {
            Path file = dictionaryDirectory.resolve("data." + extension);
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
                String line;
                int lineNumber = 0;
                while ((line = reader.readLine()) != null) {
                    lineNumber++;
                    if (line.isBlank() || !Character.isDigit(line.charAt(0))) {
                        continue;
                    }
                    try {
                        Synset synset = parseSynset(line, extension);
                        synsets.add(synset);
                        byOffset.put(extension + ":" + synset.offset, synset);
                    } catch (RuntimeException exception) {
                        throw new IOException("Invalid WordNet record at " + file + ":" + lineNumber, exception);
                    }
                }
            }
        }

        for (Synset synset : synsets) {
            ArrayList<String> synonyms = new ArrayList<>();
            for (String lemma : synset.lemmas) {
                String display = displayLemma(lemma);
                if (DictionaryManager.isValidWord(display)) {
                    synonyms.add(display);
                }
            }
            ArrayList<String> antonyms = new ArrayList<>();
            for (AntonymPointer pointer : synset.antonymPointers) {
                Synset antonymSynset = byOffset.get(pointer.offsetKey);
                if (antonymSynset != null) {
                    int from = pointer.targetWordNumber > 0
                            ? pointer.targetWordNumber - 1 : 0;
                    int to = pointer.targetWordNumber > 0
                            ? Math.min(pointer.targetWordNumber, antonymSynset.lemmas.size())
                            : antonymSynset.lemmas.size();
                    for (int index = from; index < to; index++) {
                        String lemma = antonymSynset.lemmas.get(index);
                        String display = displayLemma(lemma);
                        if (DictionaryManager.isValidWord(display) && !antonyms.contains(display)) {
                            antonyms.add(display);
                        }
                    }
                }
            }
            ArrayList<String> examples = new ArrayList<>();
            Matcher matcher = EXAMPLE_PATTERN.matcher(synset.gloss);
            while (matcher.find()) {
                examples.add(matcher.group(1).trim());
            }
            String definition = matcher.replaceAll(" ").replaceAll("(?:\\s*;\\s*)+$", "").trim();
            if (definition.isEmpty()) {
                definition = synset.gloss.trim();
            }
            for (String lemma : synset.lemmas) {
                String word = displayLemma(lemma);
                if (!DictionaryManager.isValidWord(word)) {
                    continue;
                }
                ArrayList<String> ownSynonyms = new ArrayList<>(synonyms);
                ownSynonyms.removeIf(value -> DictionaryManager.normalize(value)
                        .equals(DictionaryManager.normalize(word)));
                DictionaryEntry entry = new DictionaryEntry(word);
                entry.addSense(new DictionaryEntry.Sense(definition, synset.partOfSpeech,
                        ownSynonyms, antonyms, examples));
                manager.addBaseEntry(entry);
            }
        }
    }

    private Path findWordNetDirectory() {
        List<Path> candidates = List.of(
                sourceDataDirectory.resolve("WordNet-3.0/dict"),
                sourceDataDirectory.resolve("WordNet-3.1/dict"),
                sourceDataDirectory.resolve("dict"));
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate.resolve("data.noun"))
                    && Files.isRegularFile(candidate.resolve("data.verb"))
                    && Files.isRegularFile(candidate.resolve("data.adj"))
                    && Files.isRegularFile(candidate.resolve("data.adv"))) {
                return candidate;
            }
        }
        return null;
    }

    private Synset parseSynset(String line, String extension) {
        String[] halves = line.split("\\|", 2);
        String[] fields = halves[0].trim().split("\\s+");
        int cursor = 3;
        int wordCount = Integer.parseInt(fields[cursor++], 16);
        ArrayList<String> lemmas = new ArrayList<>();
        for (int index = 0; index < wordCount; index++) {
            lemmas.add(fields[cursor++]);
            cursor++;
        }
        int pointerCount = Integer.parseInt(fields[cursor++]);
        ArrayList<AntonymPointer> antonymPointers = new ArrayList<>();
        for (int index = 0; index < pointerCount; index++) {
            String symbol = fields[cursor++];
            String offset = fields[cursor++];
            String targetPartOfSpeech = fields[cursor++];
            String sourceTarget = fields[cursor++];
            if (symbol.equals("!")) {
                int targetWordNumber = Integer.parseInt(sourceTarget.substring(2), 16);
                antonymPointers.add(new AntonymPointer(
                        fileExtension(targetPartOfSpeech) + ":" + offset, targetWordNumber));
            }
        }
        String partOfSpeech = switch (fields[2]) {
            case "n" -> "Noun";
            case "v" -> "Verb";
            case "a", "s" -> "Adjective";
            case "r" -> "Adverb";
            default -> "Other";
        };
        String gloss = halves.length > 1 ? halves[1].trim() : "";
        return new Synset(fields[0], lemmas, antonymPointers, partOfSpeech, gloss);
    }

    private String fileExtension(String wordNetPartOfSpeech) {
        return switch (wordNetPartOfSpeech) {
            case "n" -> "noun";
            case "v" -> "verb";
            case "a", "s" -> "adj";
            case "r" -> "adv";
            default -> wordNetPartOfSpeech;
        };
    }

    private String displayLemma(String lemma) {
        return lemma.replace('_', ' ');
    }

    private void loadUserChanges(DictionaryManager manager) throws IOException {
        if (!Files.isRegularFile(userFile)) {
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(userFile, StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            if (line == null) {
                return;
            }
            while ((line = reader.readLine()) != null) {
                List<String> fields = parseCsv(line);
                if (fields.size() < PATCH_HEADER.length) {
                    continue;
                }
                String operation = fields.get(0).trim().toUpperCase(Locale.ROOT);
                String word = fields.get(1).trim();
                if (operation.equals("REMOVE")) {
                    manager.remove(word);
                } else if (operation.equals("ADD")) {
                    DictionaryEntry entry = entryFromFields(fields, 1);
                    if (entry != null) {
                        manager.applyUserAddition(entry);
                    }
                }
            }
        }
    }

    public void appendAddition(DictionaryEntry entry) throws IOException {
        ensurePatchHeader();
        try (BufferedWriter writer = Files.newBufferedWriter(userFile, StandardCharsets.UTF_8,
                StandardOpenOption.APPEND)) {
            for (DictionaryEntry.Sense sense : entry.getSenses()) {
                writeCsvRow(writer, List.of("ADD", entry.getWord(), sense.getPartOfSpeech(),
                        sense.getMeaning(), String.join(";", sense.getSynonyms()),
                        String.join(";", sense.getAntonyms()), String.join(";", sense.getExamples())));
            }
        }
    }

    public void appendRemoval(String word) throws IOException {
        ensurePatchHeader();
        try (BufferedWriter writer = Files.newBufferedWriter(userFile, StandardCharsets.UTF_8,
                StandardOpenOption.APPEND)) {
            writeCsvRow(writer, List.of("REMOVE", word, "", "", "", "", ""));
        }
    }

    private void saveBaseDictionary(DictionaryManager manager, Path destination) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(destination, StandardCharsets.UTF_8)) {
            writeCsvRow(writer, Arrays.asList(BASE_HEADER));
            for (DictionaryEntry entry : manager.getAllEntries()) {
                for (DictionaryEntry.Sense sense : entry.getSenses()) {
                    writeCsvRow(writer, List.of(entry.getWord(), sense.getPartOfSpeech(),
                            sense.getMeaning(), String.join(";", sense.getSynonyms()),
                            String.join(";", sense.getAntonyms()), String.join(";", sense.getExamples())));
                }
            }
        }
    }

    private void ensurePatchHeader() throws IOException {
        Files.createDirectories(dataDirectory);
        if (!Files.exists(userFile) || Files.size(userFile) == 0) {
            try (BufferedWriter writer = Files.newBufferedWriter(userFile, StandardCharsets.UTF_8)) {
                writeCsvRow(writer, Arrays.asList(PATCH_HEADER));
            }
        }
    }

    private void readDictionaryCsv(Path path, SenseConsumer consumer) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String header = reader.readLine();
            if (header == null) {
                return;
            }
            Map<String, Integer> columns = headerColumns(parseCsv(header));
            String line;
            while ((line = reader.readLine()) != null) {
                List<String> fields = parseCsv(line);
                DictionaryEntry entry = entryFromCsvRow(fields, columns);
                if (entry != null && !entry.getSenses().isEmpty()) {
                    consumer.accept(entry.getWord(), entry.getSenses().get(0));
                }
            }
        }
    }

    private Map<String, Integer> headerColumns(List<String> fields) {
        HashMap<String, Integer> columns = new HashMap<>();
        for (int index = 0; index < fields.size(); index++) {
            columns.put(fields.get(index).trim().toLowerCase(Locale.ROOT), index);
        }
        if (columns.containsKey("word")
                && (columns.containsKey("definition") || columns.containsKey("meaning"))) {
            return columns;
        }
        return null;
    }

    private DictionaryEntry entryFromCsvRow(List<String> fields, Map<String, Integer> columns) {
        String word;
        String partOfSpeech = "";
        String definition;
        String synonyms = "";
        String antonyms = "";
        String examples = "";
        if (columns != null) {
            word = value(fields, columns, "word");
            partOfSpeech = value(fields, columns, "part_of_speech");
            if (partOfSpeech.isEmpty()) {
                partOfSpeech = value(fields, columns, "part of speech");
            }
            definition = value(fields, columns, "definition");
            if (definition.isEmpty()) {
                definition = value(fields, columns, "meaning");
            }
            synonyms = value(fields, columns, "synonyms");
            antonyms = value(fields, columns, "antonyms");
            examples = value(fields, columns, "examples");
        } else {
            if (fields.size() < 2) {
                return null;
            }
            word = fields.get(0).trim();
            definition = fields.get(1).trim();
            if (fields.size() > 2) partOfSpeech = fields.get(2).trim();
            if (fields.size() > 3) synonyms = fields.get(3).trim();
            if (fields.size() > 4) antonyms = fields.get(4).trim();
            if (fields.size() > 5) examples = fields.get(5).trim();
        }
        if (!DictionaryManager.isValidWord(word) || definition.isBlank()) {
            return null;
        }
        DictionaryEntry entry = new DictionaryEntry(word);
        entry.addSense(new DictionaryEntry.Sense(definition, partOfSpeech,
                splitList(synonyms), splitList(antonyms), splitList(examples)));
        return entry;
    }

    private DictionaryEntry entryFromFields(List<String> fields, int start) {
        if (fields.size() < start + 6) {
            return null;
        }
        String word = fields.get(start);
        if (!DictionaryManager.isValidWord(word) || fields.get(start + 2).isBlank()) {
            return null;
        }
        DictionaryEntry entry = new DictionaryEntry(word);
        entry.addSense(new DictionaryEntry.Sense(fields.get(start + 2), fields.get(start + 1),
                splitList(fields.get(start + 3)), splitList(fields.get(start + 4)),
                splitList(fields.get(start + 5))));
        return entry;
    }

    private String value(List<String> fields, Map<String, Integer> columns, String column) {
        Integer index = columns.get(column);
        return index == null || index >= fields.size() ? "" : fields.get(index).trim();
    }

    private ArrayList<String> splitList(String value) {
        ArrayList<String> results = new ArrayList<>();
        for (String part : value.split("[;|]")) {
            if (!part.isBlank()) {
                results.add(part.trim());
            }
        }
        return results;
    }

    private List<String> parseCsv(String line) {
        ArrayList<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < line.length(); index++) {
            char character = line.charAt(index);
            if (character == '"') {
                if (quoted && index + 1 < line.length() && line.charAt(index + 1) == '"') {
                    field.append('"');
                    index++;
                } else {
                    quoted = !quoted;
                }
            } else if (character == ',' && !quoted) {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(character);
            }
        }
        fields.add(field.toString());
        return fields;
    }

    private void writeCsvRow(BufferedWriter writer, List<String> fields) throws IOException {
        for (int index = 0; index < fields.size(); index++) {
            if (index > 0) {
                writer.write(',');
            }
            String field = fields.get(index) == null ? "" : fields.get(index);
            writer.write('"');
            writer.write(field.replace("\"", "\"\""));
            writer.write('"');
        }
        writer.newLine();
    }

    public void loadSearchHistory(List<String> history) throws IOException {
        if (!Files.isRegularFile(historyFile)) {
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(historyFile, StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    history.add(line.trim());
                }
            }
        }
        if (history.size() > 100) {
            history.subList(0, history.size() - 100).clear();
        }
    }

    public long loadSearchCount() throws IOException {
        if (!Files.isRegularFile(historyFile)) {
            return 0;
        }
        try (BufferedReader reader = Files.newBufferedReader(historyFile, StandardCharsets.UTF_8)) {
            String firstLine = reader.readLine();
            if (firstLine != null && firstLine.startsWith("#TOTAL=")) {
                try {
                    return Long.parseLong(firstLine.substring(7));
                } catch (NumberFormatException exception) {
                    throw new IOException("Invalid search count in " + historyFile, exception);
                }
            }
        }
        return 0;
    }

    public void saveSearchHistory(List<String> history, long totalSearches) throws IOException {
        Files.createDirectories(dataDirectory);
        try (BufferedWriter writer = Files.newBufferedWriter(historyFile, StandardCharsets.UTF_8)) {
            writer.write("#TOTAL=" + totalSearches);
            writer.newLine();
            for (String word : history) {
                writer.write(word);
                writer.newLine();
            }
        }
    }

    @FunctionalInterface
    private interface SenseConsumer {
        void accept(String word, DictionaryEntry.Sense sense) throws IOException;
    }

    private static class Synset {
        private final String offset;
        private final ArrayList<String> lemmas;
        private final ArrayList<AntonymPointer> antonymPointers;
        private final String partOfSpeech;
        private final String gloss;

        private Synset(String offset, ArrayList<String> lemmas, ArrayList<AntonymPointer> antonymPointers,
                       String partOfSpeech, String gloss) {
            this.offset = offset;
            this.lemmas = lemmas;
            this.antonymPointers = antonymPointers;
            this.partOfSpeech = partOfSpeech;
            this.gloss = gloss;
        }
    }

    private static class AntonymPointer {
        private final String offsetKey;
        private final int targetWordNumber;

        private AntonymPointer(String offsetKey, int targetWordNumber) {
            this.offsetKey = offsetKey;
            this.targetWordNumber = targetWordNumber;
        }
    }

}
