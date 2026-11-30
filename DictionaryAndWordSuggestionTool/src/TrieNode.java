import java.util.TreeMap;

public class TrieNode {
    final TreeMap<Character, TrieNode> children = new TreeMap<>();
    boolean isWord;
}
