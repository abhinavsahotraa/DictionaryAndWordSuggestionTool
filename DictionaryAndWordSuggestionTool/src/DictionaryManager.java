import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

public class DictionaryManager {
    private final HashMap<String, DictionaryEntry> dictionary = new HashMap<>();
    private final TreeMap<String, DictionaryEntry> alphabetical = new TreeMap<>();
    private final Trie trie = new Trie();
    private final Set<String> userAddedWords = new HashSet<>();
    
    private static final Pattern VALID_WORD_PATTERN =
        Pattern.compile("[\\p{L}]+(?:[ '-][\\p{L}]+)*");

    public static String normalize(String word) {
        return word.trim().replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
    }

    public static boolean isValidWord(String word) {
    return word != null &&
            VALID_WORD_PATTERN.matcher(word.trim()).matches();
}

    public DictionaryEntry search(String word) {
        return dictionary.get(normalize(word));
    }

    public boolean addNew(DictionaryEntry entry) {
        String key = normalize(entry.getWord());
        if (!isValidWord(key) || dictionary.containsKey(key)) {
            return false;
        }
        put(key, entry);
        userAddedWords.add(key);
        return true;
    }

    public boolean mergeImported(DictionaryEntry entry) {
        String key = normalize(entry.getWord());
        if (!isValidWord(key) || entry.getSenses().isEmpty()) {
            return false;
        }
        DictionaryEntry existing = dictionary.get(key);
        if (existing == null) {
            put(key, entry);
            userAddedWords.add(key);
        } else {
            existing.addAllSenses(entry.getSenses());
        }
        return true;
    }

    public boolean remove(String word) {
        String key = normalize(word);
        DictionaryEntry removed = dictionary.remove(key);
        if (removed == null) {
            return false;
        }
        alphabetical.remove(key);
        trie.remove(key);
        userAddedWords.remove(key);
        return true;
    }

    private void put(String key, DictionaryEntry entry) {
        dictionary.put(key, entry);
        alphabetical.put(key, entry);
        trie.insert(key);
    }

    public void addBaseEntry(DictionaryEntry entry) {
        String key = normalize(entry.getWord());
        if (!isValidWord(key)) {
            return;
        }
        DictionaryEntry existing = dictionary.get(key);
        if (existing == null) {
            put(key, entry);
        } else {
            existing.addAllSenses(entry.getSenses());
        }
    }

    public void applyUserAddition(DictionaryEntry entry) {
        mergeImported(entry);
    }

    public ArrayList<String> suggest(String prefix, int limit) {
        return trie.suggestions(normalize(prefix), limit);
    }

    public TreeMap<String, DictionaryEntry> getAlphabeticalEntries() {
        return new TreeMap<>(alphabetical);
    }

    public List<DictionaryEntry> getAllEntries() {
        return new ArrayList<>(alphabetical.values());
    }

    public int getWordCount() {
        return dictionary.size();
    }

    public int getSenseCount() {
        int count = 0;
        for (DictionaryEntry entry : dictionary.values()) {
            count += entry.getSenses().size();
        }
        return count;
    }

    public int getUserAddedCount() {
        return userAddedWords.size();
    }

    public boolean contains(String word) {
        return dictionary.containsKey(normalize(word));
    }

}
