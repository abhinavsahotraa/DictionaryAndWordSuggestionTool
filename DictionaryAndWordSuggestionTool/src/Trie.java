import java.util.ArrayList;

public class Trie {
    private final TrieNode root = new TrieNode();

    public void insert(String word) {
        TrieNode current = root;
        for (char character : word.toCharArray()) {
            current = current.children.computeIfAbsent(character, key -> new TrieNode());
        }
        current.isWord = true;
    }

    public void remove(String word) {
        remove(root, word, 0);
    }

    private boolean remove(TrieNode node, String word, int index) {
        if (index == word.length()) {
            node.isWord = false;
        } else {
            char character = word.charAt(index);
            TrieNode child = node.children.get(character);
            if (child == null || !remove(child, word, index + 1)) {
                return false;
            }
            node.children.remove(character);
        }
        return !node.isWord && node.children.isEmpty();
    }

    public ArrayList<String> suggestions(String prefix, int limit) {
        ArrayList<String> matches = new ArrayList<>();
        TrieNode current = root;
        for (char character : prefix.toCharArray()) {
            current = current.children.get(character);
            if (current == null) {
                return matches;
            }
        }
        collect(current, new StringBuilder(prefix), matches, limit);
        return matches;
    }

    private void collect(TrieNode node, StringBuilder word, ArrayList<String> matches, int limit) {
        if (matches.size() >= limit) {
            return;
        }
        if (node.isWord) {
            matches.add(word.toString());
        }
        for (var child : node.children.entrySet()) {
            if (matches.size() >= limit) {
                break;
            }
            word.append(child.getKey());
            collect(child.getValue(), word, matches, limit);
            word.deleteCharAt(word.length() - 1);
        }
    }
}
