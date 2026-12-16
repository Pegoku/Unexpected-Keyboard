package juloo.keyboard2.suggestions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Bounded personal frequencies. Only repeated words and pairs are saved. */
final class TypingHistory
{
  static final int MAX_WORDS = 1024;
  static final int MAX_CONTEXTS = 8;
  final LinkedHashMap<String, Usage> words = new LinkedHashMap<>();
  // One explicit first choice per context, independent of frequency decay.
  final LinkedHashMap<String, WordPair> pins = new LinkedHashMap<>();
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
      if (fields.length == 3 && fields[0].equals("*"))
      {
        if (valid_context(fields[1]) && UserDictionary.learnable(fields[2]))
          pins.put(key(fields[1]), new WordPair(fields[1], fields[2], 0, true));
        continue;
      }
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

  List<WordPair> pairs()
  {
    List<WordPair> result = new ArrayList<>();
    for (WordPair pin : pins.values())
    {
      Usage u = words.get(key(pin.next));
      Integer n = u == null ? null : u.after.get(key(pin.first));
      result.add(new WordPair(pin.first, pin.next, n == null ? 0 : n, true));
    }
    for (Usage u : words.values())
      for (Map.Entry<String, Integer> entry : u.after.entrySet())
      {
        String first = entry.getKey();
        WordPair pin = pins.get(first);
        if (entry.getValue() >= 2 && (pin == null || !pin.next.equalsIgnoreCase(u.word)))
          result.add(new WordPair(pin == null ? first : pin.first, u.word, entry.getValue(), false));
      }
    return result;
  }

  void forget_pair(WordPair pair)
  {
    String first = key(pair.first);
    WordPair pin = pins.get(first);
    if (pin != null && pin.next.equalsIgnoreCase(pair.next))
      pins.remove(first);
    Usage u = words.get(key(pair.next));
    if (u != null)
      u.after.remove(first);
    changed.run();
  }

  void forget(String word)
  {
    String k = key(word);
    words.remove(k);
    java.util.Iterator<WordPair> it = pins.values().iterator();
    while (it.hasNext())
    {
      WordPair pin = it.next();
      if (key(pin.first).equals(k) || key(pin.next).equals(k))
        it.remove();
    }
    for (Usage u : words.values())
      u.after.remove(k);
    changed.run();
  }

  String serialize()
  {
    StringBuilder out = new StringBuilder();
    for (WordPair pin : pins.values())
      out.append("*\t").append(pin.first).append('\t').append(pin.next).append('\n');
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
