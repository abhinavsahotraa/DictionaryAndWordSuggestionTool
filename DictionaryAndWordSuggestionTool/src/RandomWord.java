import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class RandomWord {
    public DictionaryEntry choose(DictionaryManager manager) {
        List<DictionaryEntry> entries = manager.getAllEntries();
        if (entries.isEmpty()) {
            return null;
        }
        return entries.get(ThreadLocalRandom.current().nextInt(entries.size()));
    }
}
