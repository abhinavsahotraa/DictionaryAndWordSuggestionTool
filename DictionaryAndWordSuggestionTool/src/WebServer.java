import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;

public class WebServer {
    private static final int DEFAULT_PORT = 10000;
    private static final int PAGE_SIZE = 40;
    private static final int SUGGEST_LIMIT = 10;
    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final Object lock = new Object();
    private final DictionaryManager dictionary = new DictionaryManager();
    private final FileManager fileManager;
    private final RandomWord randomWord = new RandomWord();
    private final SearchManager searchManager;
    private final Path webRoot;

    public WebServer(Path projectRoot) throws IOException {
        Path normalizedRoot = projectRoot.toAbsolutePath().normalize();
        this.fileManager = new FileManager(normalizedRoot);
        this.webRoot = normalizedRoot.resolve("web").normalize();
        this.fileManager.loadDictionary(dictionary);
        this.searchManager = new SearchManager(fileManager);
    }

    public static void main(String[] args) {
        int port;
        try {
            port = resolvePort(args);
        } catch (IllegalArgumentException exception) {
            System.err.println("Failed to start WebServer: " + exception.getMessage());
            System.exit(1);
            return;
        }

        try {
            WebServer app = new WebServer(Path.of("."));
            app.start(port);
        } catch (IOException | RuntimeException exception) {
            System.err.println("Failed to start WebServer: " + exception.getMessage());
            System.exit(1);
        }
    }

    private static int resolvePort(String[] args) {
        String configuredPort = args.length > 0 ? args[0] : System.getenv("PORT");
        if (configuredPort == null || configuredPort.isBlank()) {
            return DEFAULT_PORT;
        }
        try {
            int port = Integer.parseInt(configuredPort);
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("Port must be between 1 and 65535: " + configuredPort);
            }
            return port;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid PORT value '" + configuredPort + "'.", exception);
        }
    }

    public void start(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/api/search", this::handleSearch);
        server.createContext("/api/suggest", this::handleSuggest);
        server.createContext("/api/browse", this::handleBrowse);
        server.createContext("/api/words", this::handleWords);
        server.createContext("/api/random", this::handleRandom);
        server.createContext("/api/stats", this::handleStats);
        server.createContext("/api/history", this::handleHistory);
        server.createContext("/", this::handleStatic);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();

        synchronized (lock) {
            System.out.println("Dictionary & Word Suggestion Tool Web Server started.");
            System.out.println("Loaded " + dictionary.getWordCount() + " distinct words and "
                    + dictionary.getSenseCount() + " meanings.");
        }
        System.out.println("Serving web/ on 0.0.0.0:" + port);
        System.out.println("Press Ctrl+C to stop.");
    }

    private void handleSearch(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) {
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed. Use GET.");
            return;
        }

        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String rawWord = query.getOrDefault("word", "").trim();
        if (rawWord.isEmpty()) {
            sendError(exchange, 400, "Query parameter 'word' is required.");
            return;
        }
        boolean trackHistory = !"false".equalsIgnoreCase(query.getOrDefault("track", "true"));

        String normalized = DictionaryManager.normalize(rawWord);
        DictionaryEntry entry;
        List<String> nearSuggestions = List.of();
        synchronized (lock) {
            entry = dictionary.search(rawWord);
            if (entry != null && trackHistory) {
                searchManager.recordSearch(rawWord);
            } else if (entry == null) {
                nearSuggestions = findNearSuggestions(normalized);
            }
        }

        if (entry == null) {
            StringBuilder json = new StringBuilder();
            json.append('{');
            json.append("\"found\":false,");
            json.append("\"word\":").append(jsonString(rawWord)).append(',');
            json.append("\"normalized\":").append(jsonString(normalized)).append(',');
            json.append("\"error\":").append(jsonString("Word not found: " + rawWord)).append(',');
            json.append("\"suggestions\":").append(jsonStringArray(nearSuggestions));
            json.append('}');
            sendJson(exchange, 404, json.toString());
            return;
        }

        sendJson(exchange, 200, entryToJson(entry));
    }

    private List<String> findNearSuggestions(String normalized) {
        if (normalized.isEmpty()) {
            return List.of();
        }
        String probe = normalized;
        while (probe.length() >= 2) {
            ArrayList<String> matches = dictionary.suggest(probe, 6);
            if (!matches.isEmpty()) {
                return matches;
            }
            probe = probe.substring(0, probe.length() - 1);
        }
        return dictionary.suggest(normalized.substring(0, 1), 6);
    }

    private void handleSuggest(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) {
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed. Use GET.");
            return;
        }

        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String prefix = query.getOrDefault("prefix", "").trim();
        List<String> suggestions;
        if (prefix.isEmpty()) {
            suggestions = List.of();
        } else {
            synchronized (lock) {
                suggestions = dictionary.suggest(prefix, SUGGEST_LIMIT);
            }
        }

        StringBuilder json = new StringBuilder();
        json.append('{');
        json.append("\"prefix\":").append(jsonString(prefix)).append(',');
        json.append("\"count\":").append(suggestions.size()).append(',');
        json.append("\"suggestions\":").append(jsonStringArray(suggestions));
        json.append('}');
        sendJson(exchange, 200, json.toString());
    }

    private void handleBrowse(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) {
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed. Use GET.");
            return;
        }

        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String rawLetter = query.getOrDefault("letter", "ALL").trim();
        String normalizedLetter = rawLetter.toLowerCase(Locale.ROOT);
        boolean filterByLetter = !normalizedLetter.isEmpty() && !"all".equals(normalizedLetter);

        if (filterByLetter && (normalizedLetter.length() != 1
                || normalizedLetter.charAt(0) < 'a' || normalizedLetter.charAt(0) > 'z')) {
            sendError(exchange, 400, "Query parameter 'letter' must be A-Z or ALL.");
            return;
        }

        int requestedPage = 1;
        String rawPage = query.getOrDefault("page", "1").trim();
        if (!rawPage.isEmpty()) {
            try {
                requestedPage = Integer.parseInt(rawPage);
            } catch (NumberFormatException exception) {
                sendError(exchange, 400, "Query parameter 'page' must be a positive integer.");
                return;
            }
            if (requestedPage < 1) {
                requestedPage = 1;
            }
        }

        List<DictionaryEntry> matching = new ArrayList<>();
        synchronized (lock) {
            for (Map.Entry<String, DictionaryEntry> item : dictionary.getAlphabeticalEntries().entrySet()) {
                if (!filterByLetter || item.getKey().startsWith(normalizedLetter)) {
                    matching.add(item.getValue());
                }
            }
        }

        int totalWords = matching.size();
        int totalPages = totalWords == 0 ? 0 : (totalWords + PAGE_SIZE - 1) / PAGE_SIZE;
        int currentPage = totalPages == 0 ? 1 : Math.min(requestedPage, totalPages);
        int start = totalWords == 0 ? 0 : (currentPage - 1) * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, totalWords);

        List<DictionaryEntry> slice = totalWords == 0 ? List.of() : matching.subList(start, end);
        List<String> wordNames = new ArrayList<>(slice.size());
        for (DictionaryEntry entry : slice) {
            wordNames.add(entry.getWord());
        }

        StringBuilder itemsJson = new StringBuilder();
        itemsJson.append('[');
        for (int i = 0; i < slice.size(); i++) {
            if (i > 0) {
                itemsJson.append(',');
            }
            DictionaryEntry entry = slice.get(i);
            itemsJson.append('{');
            itemsJson.append("\"word\":").append(jsonString(entry.getWord())).append(',');
            itemsJson.append("\"normalized\":").append(jsonString(DictionaryManager.normalize(entry.getWord()))).append(',');
            itemsJson.append("\"senseCount\":").append(entry.getSenses().size()).append(',');
            itemsJson.append("\"partsOfSpeech\":").append(jsonStringArray(distinctPartsOfSpeech(entry)));
            itemsJson.append('}');
        }
        itemsJson.append(']');

        String displayLetter = filterByLetter ? normalizedLetter.toUpperCase(Locale.ROOT) : "ALL";
        StringBuilder json = new StringBuilder();
        json.append('{');
        json.append("\"letter\":").append(jsonString(displayLetter)).append(',');
        json.append("\"page\":").append(currentPage).append(',');
        json.append("\"pageSize\":").append(PAGE_SIZE).append(',');
        json.append("\"totalWords\":").append(totalWords).append(',');
        json.append("\"totalPages\":").append(totalPages).append(',');
        json.append("\"items\":").append(itemsJson).append(',');
        json.append("\"words\":").append(jsonStringArray(wordNames));
        json.append('}');
        sendJson(exchange, 200, json.toString());
    }

    private void handleWords(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) {
            return;
        }
        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
        if ("POST".equals(method)) {
            handleAddWord(exchange);
        } else if ("DELETE".equals(method)) {
            handleDeleteWord(exchange);
        } else {
            sendError(exchange, 405, "Method not allowed. Use POST or DELETE.");
        }
    }

    private void handleAddWord(HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange);
        if (body == null) {
            sendError(exchange, 413, "Request body exceeds 64 KB limit.");
            return;
        }

        Map<String, Object> payload;
        try {
            Object parsed = JsonParser.parse(body);
            if (!(parsed instanceof Map<?, ?> rawMap)) {
                sendError(exchange, 400, "JSON body must be an object.");
                return;
            }
            payload = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                payload.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        } catch (IllegalArgumentException exception) {
            sendError(exchange, 400, "Invalid JSON payload: " + exception.getMessage());
            return;
        }

        String word = sanitizeSingleLine(asString(payload.get("word")));
        String meaning = sanitizeSingleLine(asString(
                payload.containsKey("meaning") ? payload.get("meaning") : payload.get("definition")));
        String partOfSpeech = sanitizeSingleLine(asString(payload.get("partOfSpeech")));

        if (!DictionaryManager.isValidWord(word)) {
            sendError(exchange, 400, "Use letters, spaces, apostrophes, or hyphens in the word.");
            return;
        }
        if (meaning.isEmpty()) {
            sendError(exchange, 400, "A meaning is required.");
            return;
        }

        List<String> synonyms = extractListField(payload.get("synonyms"), true);
        List<String> antonyms = extractListField(payload.get("antonyms"), true);
        Object examplesRaw = payload.containsKey("examples") ? payload.get("examples") : payload.get("example");
        List<String> examples = extractListField(examplesRaw, false);

        DictionaryEntry entry = new DictionaryEntry(word);
        entry.addSense(new DictionaryEntry.Sense(meaning, partOfSpeech, synonyms, antonyms, examples));

        String statsJson;
        synchronized (lock) {
            if (dictionary.contains(word)) {
                sendError(exchange, 409, "That word already exists in the dictionary.");
                return;
            }
            if (!dictionary.addNew(entry)) {
                sendError(exchange, 400, "Could not add the word.");
                return;
            }
            fileManager.appendAddition(entry);
            statsJson = buildStatsJson();
        }

        StringBuilder json = new StringBuilder();
        json.append('{');
        json.append("\"added\":true,");
        json.append("\"entry\":").append(entryToJson(entry)).append(',');
        json.append("\"stats\":").append(statsJson);
        json.append('}');
        sendJson(exchange, 201, json.toString());
    }

    private void handleDeleteWord(HttpExchange exchange) throws IOException {
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String word = query.getOrDefault("word", "").trim();
        if (word.isEmpty()) {
            sendError(exchange, 400, "Query parameter 'word' is required.");
            return;
        }

        String removedDisplayWord;
        String statsJson;
        synchronized (lock) {
            DictionaryEntry existing = dictionary.search(word);
            if (existing == null) {
                sendError(exchange, 404, "Word not found: " + word);
                return;
            }
            removedDisplayWord = existing.getWord();
            fileManager.appendRemoval(word);
            dictionary.remove(word);
            statsJson = buildStatsJson();
        }

        StringBuilder json = new StringBuilder();
        json.append('{');
        json.append("\"removed\":true,");
        json.append("\"word\":").append(jsonString(removedDisplayWord)).append(',');
        json.append("\"normalized\":").append(jsonString(DictionaryManager.normalize(word))).append(',');
        json.append("\"note\":").append(jsonString(
                "Removed from live dictionary and recorded in user_words.csv. Original WordNet dataset remains untouched.")).append(',');
        json.append("\"stats\":").append(statsJson);
        json.append('}');
        sendJson(exchange, 200, json.toString());
    }

    private void handleRandom(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) {
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed. Use GET.");
            return;
        }

        DictionaryEntry entry;
        synchronized (lock) {
            entry = randomWord.choose(dictionary);
        }
        if (entry == null) {
            sendError(exchange, 404, "The dictionary is empty.");
            return;
        }
        sendJson(exchange, 200, entryToJson(entry));
    }

    private void handleStats(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) {
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed. Use GET.");
            return;
        }

        String statsJson;
        synchronized (lock) {
            statsJson = buildStatsJson();
        }
        sendJson(exchange, 200, statsJson);
    }

    private void handleHistory(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) {
            return;
        }
        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
        if ("GET".equals(method)) {
            List<String> history;
            long totalSearches;
            synchronized (lock) {
                history = searchManager.getHistoryNewestFirst();
                totalSearches = searchManager.getTotalSearches();
            }
            StringBuilder json = new StringBuilder();
            json.append('{');
            json.append("\"totalSearches\":").append(totalSearches).append(',');
            json.append("\"history\":").append(jsonStringArray(history));
            json.append('}');
            sendJson(exchange, 200, json.toString());
        } else if ("DELETE".equals(method)) {
            long totalSearches;
            synchronized (lock) {
                searchManager.clearHistory();
                totalSearches = searchManager.getTotalSearches();
            }
            StringBuilder json = new StringBuilder();
            json.append('{');
            json.append("\"cleared\":true,");
            json.append("\"totalSearches\":").append(totalSearches).append(',');
            json.append("\"history\":[]");
            json.append('}');
            sendJson(exchange, 200, json.toString());
        } else {
            sendError(exchange, 405, "Method not allowed. Use GET or DELETE.");
        }
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        if (handleCorsPreflight(exchange)) {
            return;
        }
        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            sendError(exchange, 405, "Method not allowed.");
            return;
        }

        String rawPath = exchange.getRequestURI().getPath();
        if (rawPath == null || rawPath.isEmpty() || "/".equals(rawPath)) {
            rawPath = "/index.html";
        }
        if (rawPath.startsWith("/api/")) {
            sendError(exchange, 404, "Unknown API endpoint.");
            return;
        }

        String relative = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        Path target = webRoot.resolve(relative).normalize();
        if (!target.startsWith(webRoot) || !Files.isRegularFile(target)) {
            sendText(exchange, 404, "text/plain; charset=utf-8", "404 Not Found");
            return;
        }

        byte[] content = Files.readAllBytes(target);
        Headers headers = exchange.getResponseHeaders();
        addCorsHeaders(headers);
        headers.set("Content-Type", contentTypeFor(target.getFileName().toString()));
        headers.set("Cache-Control", "no-store");

        if ("HEAD".equals(method)) {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(content);
        }
    }

    private String buildStatsJson() {
        StringBuilder json = new StringBuilder();
        json.append('{');
        json.append("\"wordCount\":").append(dictionary.getWordCount()).append(',');
        json.append("\"senseCount\":").append(dictionary.getSenseCount()).append(',');
        json.append("\"totalSearches\":").append(searchManager.getTotalSearches()).append(',');
        json.append("\"userAddedCount\":").append(dictionary.getUserAddedCount());
        json.append('}');
        return json.toString();
    }

    private String entryToJson(DictionaryEntry entry) {
        List<DictionaryEntry.Sense> senses = entry.getSenses();
        List<String> posTags = distinctPartsOfSpeech(entry);

        StringBuilder json = new StringBuilder();
        json.append('{');
        json.append("\"found\":true,");
        json.append("\"word\":").append(jsonString(entry.getWord())).append(',');
        json.append("\"normalized\":").append(jsonString(DictionaryManager.normalize(entry.getWord()))).append(',');
        json.append("\"senseCount\":").append(senses.size()).append(',');
        json.append("\"partsOfSpeech\":").append(jsonStringArray(posTags)).append(',');
        json.append("\"senses\":[");
        for (int i = 0; i < senses.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            DictionaryEntry.Sense sense = senses.get(i);
            json.append('{');
            json.append("\"meaning\":").append(jsonString(sense.getMeaning())).append(',');
            json.append("\"partOfSpeech\":").append(jsonString(sense.getPartOfSpeech())).append(',');
            json.append("\"synonyms\":").append(jsonStringArray(sense.getSynonyms())).append(',');
            json.append("\"antonyms\":").append(jsonStringArray(sense.getAntonyms())).append(',');
            json.append("\"examples\":").append(jsonStringArray(sense.getExamples()));
            json.append('}');
        }
        json.append("]}");
        return json.toString();
    }

    private List<String> distinctPartsOfSpeech(DictionaryEntry entry) {
        Set<String> parts = new LinkedHashSet<>();
        for (DictionaryEntry.Sense sense : entry.getSenses()) {
            String pos = sense.getPartOfSpeech();
            if (pos != null && !pos.isBlank()) {
                parts.add(pos);
            }
        }
        return new ArrayList<>(parts);
    }

    private boolean handleCorsPreflight(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            addCorsHeaders(exchange.getResponseHeaders());
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return true;
        }
        return false;
    }

    private void addCorsHeaders(Headers headers) {
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");
    }

    private void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        addCorsHeaders(headers);
        headers.set("Content-Type", "application/json; charset=utf-8");
        headers.set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void sendText(HttpExchange exchange, int status, String contentType, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        addCorsHeaders(headers);
        headers.set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void sendError(HttpExchange exchange, int status, String message) throws IOException {
        String json = "{\"error\":" + jsonString(message) + "}";
        sendJson(exchange, status, json);
    }

    private String readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream in = exchange.getRequestBody()) {
            byte[] buffer = in.readNBytes(MAX_BODY_BYTES + 1);
            if (buffer.length > MAX_BODY_BYTES) {
                return null;
            }
            return new String(buffer, StandardCharsets.UTF_8);
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> params = new LinkedHashMap<>();
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            params.put(
                    URLDecoder.decode(key, StandardCharsets.UTF_8),
                    URLDecoder.decode(value, StandardCharsets.UTF_8)
            );
        }
        return params;
    }

    private static String contentTypeFor(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html")) return "text/html; charset=utf-8";
        if (lower.endsWith(".css")) return "text/css; charset=utf-8";
        if (lower.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".json")) return "application/json; charset=utf-8";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".ico")) return "image/x-icon";
        return "application/octet-stream";
    }

    private static String asString(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String sanitizeSingleLine(String text) {
        return text == null ? "" : text.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private static String sanitizeCsvListItem(String text) {
        return sanitizeSingleLine(text).replace(';', ',');
    }

    private static List<String> extractListField(Object value, boolean splitCommas) {
        if (value == null) {
            return List.of();
        }
        List<String> results = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                String cleaned = sanitizeCsvListItem(asString(item));
                if (!cleaned.isEmpty()) {
                    results.add(cleaned);
                }
            }
            return results;
        }
        String str = asString(value).trim();
        if (str.isEmpty()) {
            return List.of();
        }
        String pattern = splitCommas ? "[,;|\\n]+" : "[;|\\n]+";
        for (String part : str.split(pattern)) {
            String cleaned = sanitizeCsvListItem(part);
            if (!cleaned.isEmpty()) {
                results.add(cleaned);
            }
        }
        return results;
    }

    private static String jsonStringArray(List<String> items) {
        StringBuilder sb = new StringBuilder();
        sb.append('[');
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(jsonString(items.get(i)));
        }
        sb.append(']');
        return sb.toString();
    }

    private static String jsonString(String value) {
        if (value == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(value.length() + 2);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private static final class JsonParser {
        private final String src;
        private int pos;

        private JsonParser(String src) {
            this.src = src;
        }

        static Object parse(String text) {
            if (text == null || text.isBlank()) {
                throw new IllegalArgumentException("Empty JSON body.");
            }
            JsonParser parser = new JsonParser(text);
            Object value = parser.readValue();
            parser.skipWhitespace();
            if (parser.pos < parser.src.length()) {
                throw new IllegalArgumentException("Unexpected trailing character at position " + parser.pos);
            }
            return value;
        }

        private Object readValue() {
            skipWhitespace();
            if (pos >= src.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON input.");
            }
            char ch = src.charAt(pos);
            return switch (ch) {
                case '{' -> readObject();
                case '[' -> readArray();
                case '"' -> readString();
                case 't', 'f' -> readBoolean();
                case 'n' -> readNull();
                default -> {
                    if (ch == '-' || (ch >= '0' && ch <= '9')) {
                        yield readNumber();
                    }
                    throw new IllegalArgumentException("Unexpected character '" + ch + "' at position " + pos);
                }
            };
        }

        private Map<String, Object> readObject() {
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (peek('}')) {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (!peek('"')) {
                    throw new IllegalArgumentException("Expected string key at position " + pos);
                }
                String key = readString();
                skipWhitespace();
                expect(':');
                Object value = readValue();
                map.put(key, value);
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                } else if (peek('}')) {
                    pos++;
                    return map;
                } else {
                    throw new IllegalArgumentException("Expected ',' or '}' at position " + pos);
                }
            }
        }

        private List<Object> readArray() {
            expect('[');
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (peek(']')) {
                pos++;
                return list;
            }
            while (true) {
                list.add(readValue());
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                } else if (peek(']')) {
                    pos++;
                    return list;
                } else {
                    throw new IllegalArgumentException("Expected ',' or ']' at position " + pos);
                }
            }
        }

        private String readString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char ch = src.charAt(pos++);
                if (ch == '"') {
                    return sb.toString();
                }
                if (ch == '\\') {
                    if (pos >= src.length()) {
                        throw new IllegalArgumentException("Unterminated escape sequence.");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > src.length()) {
                                throw new IllegalArgumentException("Invalid unicode escape.");
                            }
                            String hex = src.substring(pos, pos + 4);
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException exception) {
                                throw new IllegalArgumentException("Invalid unicode escape: \\u" + hex);
                            }
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("Invalid escape character: \\" + esc);
                    }
                } else if (ch < 0x20) {
                    throw new IllegalArgumentException("Unescaped control character in string.");
                } else {
                    sb.append(ch);
                }
            }
            throw new IllegalArgumentException("Unterminated string literal.");
        }

        private Boolean readBoolean() {
            if (src.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (src.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            throw new IllegalArgumentException("Invalid boolean at position " + pos);
        }

        private Object readNull() {
            if (src.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            throw new IllegalArgumentException("Invalid literal at position " + pos);
        }

        private Number readNumber() {
            int start = pos;
            if (peek('-')) pos++;
            readDigits();
            boolean isDecimal = false;
            if (peek('.')) {
                isDecimal = true;
                pos++;
                readDigits();
            }
            if (peek('e') || peek('E')) {
                isDecimal = true;
                pos++;
                if (peek('+') || peek('-')) pos++;
                readDigits();
            }
            String token = src.substring(start, pos);
            try {
                return isDecimal ? Double.parseDouble(token) : Long.parseLong(token);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Invalid number: " + token);
            }
        }

        private void readDigits() {
            int start = pos;
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
            if (pos == start) {
                throw new IllegalArgumentException("Expected digit at position " + pos);
            }
        }

        private void skipWhitespace() {
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        private boolean peek(char expected) {
            return pos < src.length() && src.charAt(pos) == expected;
        }

        private void expect(char expected) {
            if (pos >= src.length() || src.charAt(pos) != expected) {
                throw new IllegalArgumentException("Expected '" + expected + "' at position " + pos);
            }
            pos++;
        }
    }
}
