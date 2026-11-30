import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

public class Main {
    private static final int PAGE_SIZE = 40;
    private final Scanner scanner = new Scanner(System.in);
    private final DictionaryManager dictionary = new DictionaryManager();
    private final FileManager fileManager = new FileManager(Path.of("."));
    private final RandomWord randomWord = new RandomWord();
    private SearchManager searchManager;

    public static void main(String[] args) {
        new Main().run();
    }

    private void run() {
        try {
            fileManager.loadDictionary(dictionary);
            searchManager = new SearchManager(fileManager);
        } catch (IOException exception) {
            System.err.println("Could not load the dictionary: " + exception.getMessage());
            return;
        }

        System.out.println("Loaded " + dictionary.getWordCount() + " dictionary words.");
        boolean running = true;
        while (running) {
            displayMenu();
            String choice = scanner.nextLine().trim();
            try {
                switch (choice) {
                    case "1" -> searchWord();
                    case "2" -> showSuggestions();
                    case "3" -> displayAlphabetically();
                    case "4" -> addWord();
                    case "5" -> removeWord();
                    case "6" -> showRandomWord();
                    case "7" -> displayTotals();
                    case "8" -> displaySearchHistory();
                    case "9" -> running = false;
                    default -> System.out.println("Please enter a number from 1 to 9.");
                }
            } catch (IOException exception) {
                System.out.println("File operation failed: " + exception.getMessage());
            }
            if (running) {
                System.out.println();
            }
        }
        System.out.println("Goodbye!");
    }

    private void displayMenu() {
        System.out.println("Welcome to the English Dictionary!");
        System.out.println("1. Search a Word");
        System.out.println("2. Word Suggestions");
        System.out.println("3. Display All Words Alphabetically");
        System.out.println("4. Add a New Word");
        System.out.println("5. Remove a Word");
        System.out.println("6. Random Word");
        System.out.println("7. Display Total Words");
        System.out.println("8. Search History");
        System.out.println("9. Exit");
        System.out.print("Enter your choice: ");
    }

    private void searchWord() throws IOException {
        System.out.print("Enter word: ");
        String word = scanner.nextLine().trim();
        if (word.isEmpty()) {
            System.out.println("Please enter a word.");
            return;
        }
        searchManager.recordSearch(word);
        DictionaryEntry entry = dictionary.search(word);
        if (entry == null) {
            System.out.println("Word not found: " + word);
            return;
        }
        displayEntry(entry);
    }

    private void showSuggestions() {
        System.out.print("Enter prefix: ");
        String prefix = scanner.nextLine().trim();
        ArrayList<String> suggestions = dictionary.suggest(prefix, 10);
        if (suggestions.isEmpty()) {
            System.out.println("No words found for that prefix.");
            return;
        }
        System.out.println("Suggestions:");
        for (int index = 0; index < suggestions.size(); index++) {
            System.out.println((index + 1) + ". " + displayWord(suggestions.get(index)));
        }
    }

    private void displayAlphabetically() {
        System.out.print("Starting letter (A-Z), or press Enter for all words: ");
        String letterInput = scanner.nextLine().trim().toLowerCase(java.util.Locale.ROOT);
        if (!letterInput.isEmpty()
                && (letterInput.length() != 1 || letterInput.charAt(0) < 'a' || letterInput.charAt(0) > 'z')) {
            System.out.println("Enter one letter from A to Z, or leave it blank.");
            return;
        }

        List<String> words = new ArrayList<>();
        for (Map.Entry<String, DictionaryEntry> item : dictionary.getAlphabeticalEntries().entrySet()) {
            if (letterInput.isEmpty() || item.getKey().startsWith(letterInput)) {
                words.add(item.getKey());
            }
        }
        if (words.isEmpty()) {
            System.out.println("No words found.");
            return;
        }
        for (int start = 0; start < words.size(); start += PAGE_SIZE) {
            int end = Math.min(start + PAGE_SIZE, words.size());
            for (int index = start; index < end; index++) {
                System.out.println(words.get(index));
            }
            if (end < words.size()) {
                System.out.print("Showing " + end + " of " + words.size()
                        + ". Press Enter for the next page, or Q to stop: ");
                if (scanner.nextLine().trim().equalsIgnoreCase("q")) {
                    break;
                }
            }
        }
    }

    private void addWord() throws IOException {
        System.out.print("Word: ");
        String word = scanner.nextLine().trim();
        if (!DictionaryManager.isValidWord(word)) {
            System.out.println("Use letters, spaces, apostrophes, or hyphens in the word.");
            return;
        }
        if (dictionary.contains(word)) {
            System.out.println("That word already exists.");
            return;
        }
        System.out.print("Meaning: ");
        String meaning = scanner.nextLine().trim();
        if (meaning.isEmpty()) {
            System.out.println("A meaning is required.");
            return;
        }
        System.out.print("Part of speech: ");
        String partOfSpeech = scanner.nextLine().trim();
        System.out.print("Synonyms (comma-separated, optional): ");
        List<String> synonyms = readCommaSeparatedList(scanner.nextLine());
        System.out.print("Antonyms (comma-separated, optional): ");
        List<String> antonyms = readCommaSeparatedList(scanner.nextLine());
        System.out.print("Example sentence (optional): ");
        String example = scanner.nextLine().trim();
        List<String> examples = example.isEmpty() ? List.of() : List.of(example);

        DictionaryEntry entry = new DictionaryEntry(word);
        entry.addSense(new DictionaryEntry.Sense(meaning, partOfSpeech, synonyms, antonyms, examples));
        fileManager.appendAddition(entry);
        if (dictionary.addNew(entry)) {
            System.out.println("Word added and saved.");
        } else {
            System.out.println("The word could not be added because it already exists.");
        }
    }

    private void removeWord() throws IOException {
        System.out.print("Word to remove: ");
        String word = scanner.nextLine().trim();
        DictionaryEntry entry = dictionary.search(word);
        if (entry == null) {
            System.out.println("Word not found.");
            return;
        }
        System.out.println("Current entry:");
        displayEntry(entry);
        System.out.print("Remove this word? (y/n): ");
        if (!scanner.nextLine().trim().equalsIgnoreCase("y")) {
            System.out.println("Removal cancelled.");
            return;
        }
        fileManager.appendRemoval(word);
        dictionary.remove(word);
        System.out.println("Word removed and saved.");
    }

    private void showRandomWord() {
        DictionaryEntry entry = randomWord.choose(dictionary);
        if (entry == null) {
            System.out.println("The dictionary is empty.");
        } else {
            displayEntry(entry);
        }
    }

    private void displayTotals() {
        System.out.println("Total distinct words: " + dictionary.getWordCount());
        System.out.println("Total dictionary entries (meanings): " + dictionary.getSenseCount());
        System.out.println("Total searches: " + searchManager.getTotalSearches());
        System.out.println("Total user-added words: " + dictionary.getUserAddedCount());
    }

    private void displaySearchHistory() throws IOException {
        List<String> history = searchManager.getHistoryNewestFirst();
        if (history.isEmpty()) {
            System.out.println("Search history is empty.");
        } else {
            System.out.println("Recent searches (newest first):");
            for (String word : history) {
                System.out.println("- " + word);
            }
        }
        System.out.print("Clear search history? (y/n): ");
        if (scanner.nextLine().trim().equalsIgnoreCase("y")) {
            searchManager.clearHistory();
            System.out.println("Search history cleared.");
        }
    }

    private void displayEntry(DictionaryEntry entry) {
        System.out.println();
        System.out.println("Word: " + displayWord(entry.getWord()));
        for (int index = 0; index < entry.getSenses().size(); index++) {
            DictionaryEntry.Sense sense = entry.getSenses().get(index);
            System.out.println();
            System.out.println("Meaning " + (index + 1) + ": "
                    + (sense.getMeaning().isBlank() ? "Definition unavailable." : sense.getMeaning()));
            if (!sense.getPartOfSpeech().isBlank()) {
                System.out.println("Part of Speech: " + sense.getPartOfSpeech());
            }
            printList("Synonyms", sense.getSynonyms());
            printList("Antonyms", sense.getAntonyms());
            printList("Examples", sense.getExamples());
        }
    }

    private void printList(String label, List<String> values) {
        if (!values.isEmpty()) {
            System.out.println(label + ": " + String.join(", ", values));
        }
    }

    private List<String> readCommaSeparatedList(String value) {
        ArrayList<String> results = new ArrayList<>();
        for (String item : value.split(",")) {
            if (!item.isBlank()) {
                results.add(item.trim());
            }
        }
        return results;
    }

    private String displayWord(String word) {
        if (word.isEmpty()) {
            return word;
        }
        return Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }
}
