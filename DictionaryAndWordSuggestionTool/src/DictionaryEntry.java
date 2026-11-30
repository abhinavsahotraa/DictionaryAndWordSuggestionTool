import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class DictionaryEntry {
    private final String word;
    private final ArrayList<Sense> senses = new ArrayList<>();

    public DictionaryEntry(String word) {
        this.word = word.trim();
    }

    public String getWord() {
        return word;
    }

    public List<Sense> getSenses() {
        return Collections.unmodifiableList(senses);
    }

    public void addSense(Sense sense) {
        if (!senses.contains(sense)) {
            senses.add(sense);
        }
    }

    public void addAllSenses(List<Sense> newSenses) {
        for (Sense sense : newSenses) {
            addSense(sense);
        }
    }

    public static class Sense {
        private final String meaning;
        private final String partOfSpeech;
        private final ArrayList<String> synonyms;
        private final ArrayList<String> antonyms;
        private final ArrayList<String> examples;

        public Sense(String meaning, String partOfSpeech, List<String> synonyms,
                     List<String> antonyms, List<String> examples) {
            this.meaning = meaning == null ? "" : meaning.trim();
            this.partOfSpeech = partOfSpeech == null ? "" : partOfSpeech.trim();
            this.synonyms = new ArrayList<>(synonyms);
            this.antonyms = new ArrayList<>(antonyms);
            this.examples = new ArrayList<>(examples);
        }

        public String getMeaning() {
            return meaning;
        }

        public String getPartOfSpeech() {
            return partOfSpeech;
        }

        public List<String> getSynonyms() {
            return Collections.unmodifiableList(synonyms);
        }

        public List<String> getAntonyms() {
            return Collections.unmodifiableList(antonyms);
        }

        public List<String> getExamples() {
            return Collections.unmodifiableList(examples);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Sense sense)) {
                return false;
            }
            return meaning.equals(sense.meaning)
                    && partOfSpeech.equals(sense.partOfSpeech)
                    && synonyms.equals(sense.synonyms)
                    && antonyms.equals(sense.antonyms)
                    && examples.equals(sense.examples);
        }

        @Override
        public int hashCode() {
            return Objects.hash(meaning, partOfSpeech, synonyms, antonyms, examples);
        }
    }
}
