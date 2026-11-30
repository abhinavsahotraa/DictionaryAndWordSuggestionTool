import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SearchManager {
    private static final int MAX_HISTORY = 100;
    private final FileManager fileManager;
    private final ArrayList<String> history = new ArrayList<>();
    private long totalSearches;

    public SearchManager(FileManager fileManager) throws IOException {
        this.fileManager = fileManager;
        fileManager.loadSearchHistory(history);
        totalSearches = fileManager.loadSearchCount();
    }

    public void recordSearch(String word) throws IOException {
        String normalized = DictionaryManager.normalize(word);
        totalSearches++;
        if (history.isEmpty() || !history.get(history.size() - 1).equals(normalized)) {
            history.add(normalized);
            if (history.size() > MAX_HISTORY) {
                history.remove(0);
            }
        }
        fileManager.saveSearchHistory(history, totalSearches);
    }

    public List<String> getHistoryNewestFirst() {
        ArrayList<String> newestFirst = new ArrayList<>(history);
        Collections.reverse(newestFirst);
        return newestFirst;
    }

    public void clearHistory() throws IOException {
        history.clear();
        fileManager.saveSearchHistory(history, totalSearches);
    }

    public long getTotalSearches() {
        return totalSearches;
    }
}
