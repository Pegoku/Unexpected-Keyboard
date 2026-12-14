package juloo.keyboard2.suggestions;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Bounded personal frequencies. Only repeated words and pairs are saved. */
final class TypingHistory
{
  static final int MAX_WORDS = 1024;
  static final int MAX_CONTEXTS = 8;
  final LinkedHashMap<String, Usage> words = new LinkedHashMap<>();
  final Runnable changed;
  int updates;

  static String key(String word)
  {
    return word.toLowerCase(Locale.ROOT);
  }

  // A single letter can introduce a phrase ("I like", "a casa") even
  // though we never add single letters to the learned vocabulary.
  static boolean valid_context(String word)
  {
    return word.length() == 1 ? Character.isLetter(word.charAt(0))
      : UserDictionary.learnable(word);
  }

  static final class Usage
  {
    final String word, prefix;
    int count;
    final LinkedHashMap<String, Integer> after = new LinkedHashMap<>();

    Usage(String w)
    {
      word = w;
      prefix = Suggestions.normalize(w);
    }

    /** Costs in quarter bits. A repeated pair carries more weight than
        overall frequency. No next-word prediction from frequency alone. */
    int cost(String previous, boolean prediction)
    {
      Integer pair = previous == null ? null : after.get(previous);
      if (pair != null && pair >= 2)
        return Math.max(4, 20 - 3 * pair);
      if (prediction || count < 2)
        return Bigrams.MAX_COST;
      return Math.max(20, 40 - 2 * count);
    }
  }

  TypingHistory(String data, Runnable on_change)
  {
    changed = on_change;
    for (String line : data.split("\n"))
    {
      String[] fields = line.split("\t");
      if (fields.length < 2 || !UserDictionary.learnable(fields[0]))
        continue;
      try
      {
        Usage u = new Usage(fields[0]);
        u.count = Integer.parseInt(fields[1]);
        if (u.count < 2 || u.count > 255)
          continue;
        for (int i = 2; i + 1 < fields.length && u.after.size() < MAX_CONTEXTS; i += 2)
        {
          int n = Integer.parseInt(fields[i + 1]);
          if (n >= 2 && n <= u.count && valid_context(fields[i]))
            u.after.put(fields[i], n);
        }
        words.put(key(u.word), u);
        if (words.size() == MAX_WORDS)
          break;
      }
      catch (NumberFormatException ignored) {}
    }
  }

  void record(String word, String previous)
  {
    String k = key(word);
    Usage u = words.remove(k);
    if (u == null)
      u = new Usage(word);
    u.count = Math.min(255, u.count + 1);
    if (previous != null)
    {
      String prev = key(previous);
      Integer n = u.after.remove(prev);
      u.after.put(prev, n == null ? 1 : Math.min(255, n + 1));
      if (u.after.size() > MAX_CONTEXTS)
        u.after.remove(u.after.keySet().iterator().next());
    }
    words.put(k, u);
    if (words.size() > MAX_WORDS)
      words.remove(words.keySet().iterator().next());
    // Let newer habits overtake older ones, even for frequent words.
    if (++updates == MAX_WORDS)
    {
      updates = 0;
      for (Usage entry : words.values())
      {
        entry.count = (entry.count + 1) / 2;
        for (Map.Entry<String, Integer> pair : entry.after.entrySet())
          pair.setValue((pair.getValue() + 1) / 2);
      }
    }
    if (u.count >= 2 || updates == 0 || words.size() == MAX_WORDS)
      changed.run();
  }

  void forget(String word)
  {
    String k = key(word);
    words.remove(k);
    for (Usage u : words.values())
      u.after.remove(k);
    changed.run();
  }

  String serialize()
  {
    StringBuilder out = new StringBuilder();
    for (Usage u : words.values())
    {
      if (u.count < 2)
        continue;
      out.append(u.word).append('\t').append(u.count);
      for (Map.Entry<String, Integer> pair : u.after.entrySet())
        if (pair.getValue() >= 2)
          out.append('\t').append(pair.getKey()).append('\t').append(pair.getValue());
      out.append('\n');
    }
    return out.toString();
  }
}
