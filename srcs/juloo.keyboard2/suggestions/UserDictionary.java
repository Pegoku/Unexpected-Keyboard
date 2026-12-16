package juloo.keyboard2.suggestions;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import juloo.keyboard2.DirectBootAwarePreferences;

/** Words learned from the user. A word is learned when the user undoes its
    autocorrection [LEARN_THRESHOLD] times, types an unknown word twice,
    or adds it from the settings.
    Learned words are suggested as completions and are not autocorrected,
    except when the previous word makes a dictionary word clearly expected.
    The previous words after which the user undid the autocorrection are
    remembered and the word is never corrected after them. */
public final class UserDictionary
{
  /** Number of times an autocorrection must be undone for the original word
      to be learned. */
  public static final int LEARN_THRESHOLD = 2;
  /** Maximum number of words that have been rejected fewer times than
      [LEARN_THRESHOLD]. The oldest are forgotten first. */
  static final int MAX_PENDING = 200;
  /** Maximum number of previous words remembered for each word. */
  static final int MAX_CONTEXTS = 20;

  public static UserDictionary instance(Context ctx)
  {
    if (_instance == null)
    {
      // Device protected storage so the learned words are usable during
      // direct boot, like the dictionaries.
      final SharedPreferences prefs =
        DirectBootAwarePreferences.get_protected_prefs(ctx, "user_dictionary");
      _instance = new UserDictionary(new Storage()
          {
            public String load() { return prefs.getString("words", ""); }
            public void save(String s)
            {
              prefs.edit().putString("words", s).apply();
            }
          });
    }
    if (_instance.history == null)
      _instance.history = HistoryFile.open(ctx);
    return _instance;
  }

  static UserDictionary _instance = null;

  TypingHistory history;
  final Storage _storage;
  // A single typo is never written to storage.
  final LinkedHashSet<String> _seen = new LinkedHashSet<>();
  /** The words that have been rejected, in insertion order. A word is
      learned when its count reaches [LEARN_THRESHOLD]. */
  final LinkedHashMap<String, Entry> _counts =
    new LinkedHashMap<String, Entry>();
  /** Learned words indexed by [key()], for case insensitive lookup and prefix
      search. */
  final TreeMap<String, String> _learned = new TreeMap<String, String>();

  public UserDictionary(Storage storage)
  {
    _storage = storage;
    parse(storage.load());
  }

  /** The learned word that matches [typed] ignoring case and diacritics, or
      [null]. */
  public String find(String typed)
  {
    String norm = Suggestions.normalize(typed);
    SortedMap<String, String> m = _learned.subMap(norm + "\0", norm + "\1");
    if (m.isEmpty())
      return null;
    // Prefer the word with the same diacritics.
    for (String w : m.values())
      if (w.equalsIgnoreCase(typed))
        return w;
    return m.values().iterator().next();
  }

  /** Learned words that start like [typed] but are longer, at most [max]. */
  public List<String> completions(String typed, int max)
  {
    String norm = Suggestions.normalize(typed);
    List<String> ws = new ArrayList<String>();
    // The keys of longer words continue with a character greater than '\0'.
    for (Map.Entry<String, String> e :
        _learned.subMap(norm + "\1", norm + "￿").entrySet())
    {
      if (ws.size() >= max)
        break;
      ws.add(e.getValue());
    }
    return ws;
  }

  /** Whether the autocorrection of the learned word [word] has been undone
      after [previous_word]. */
  public boolean rejected_after(String word, String previous_word)
  {
    Entry e = _counts.get(word);
    return e != null && previous_word != null
      && e.contexts.contains(context_key(previous_word));
  }

  /** The autocorrection of [word] has been undone. [previous_word] is the
      word before it or [null]. Returns [true] if the word is learned as a
      result. */
  public boolean rejected(String word, String previous_word)
  {
    word = canonical(word);
    if (word.length() < 2)
      return false;
    // A learned word that differs in case is still the same word.
    String learned_w = find(word);
    if (learned_w != null)
      word = learned_w;
    boolean was_learned = is_learned(word);
    Entry e = _counts.remove(word);
    if (e == null)
      e = new Entry(0);
    if (!was_learned)
      e.count++;
    e.add_context(previous_word);
    _counts.put(word, e);
    boolean learned = !was_learned && e.count >= LEARN_THRESHOLD;
    if (learned)
      _learned.put(key(word), word);
    else
      forget_old_pending();
    save();
    return learned;
  }

  /** Don't learn numbers, codes, or fragments with dangling punctuation. */
  static boolean learnable(String word)
  {
    int len = word.length();
    if (len < 2 || len > 32 || !Character.isLetter(word.charAt(0))
        || !Character.isLetter(word.charAt(len - 1)))
      return false;
    for (int i = 1; i < len - 1; i++)
    {
      char c = word.charAt(i);
      if (!Character.isLetter(c) && c != '\'' && c != '·')
        return false;
    }
    return true;
  }

  void typed_unknown(String word)
  {
    word = canonical(word);
    if (!learnable(word) || find(word) != null)
      return;
    if (_seen.remove(word))
      add(word);
    else
    {
      _seen.add(word);
      if (_seen.size() > MAX_PENDING)
        _seen.remove(_seen.iterator().next());
    }
  }

  public void add(String word)
  {
    word = canonical(word.trim());
    // Typed words never contain spaces, which would also break [serialize].
    if (word.length() == 0 || word.matches(".*\\s.*"))
      return;
    Entry e = _counts.remove(word);
    if (e == null)
      e = new Entry(0);
    e.count = Math.max(e.count, LEARN_THRESHOLD);
    _counts.put(word, e);
    _learned.put(key(word), word);
    save();
  }

  public void remove(String word)
  {
    if (history != null)
      history.forget(word);
    _seen.remove(word);
    _counts.remove(word);
    _learned.remove(key(word));
    save();
  }

  public List<WordPair> pairs()
  {
    return history == null ? new ArrayList<>() : history.pairs();
  }

  public boolean pin_pair(String first, String next)
  {
    if (history == null || !TypingHistory.valid_context(first) || !learnable(next))
      return false;
    history.pins.put(TypingHistory.key(first), new WordPair(first, next, 0, true));
    history.changed.run();
    return true;
  }

  public void forget_pair(WordPair pair)
  {
    if (history != null)
      history.forget_pair(pair);
  }

  /** Learned words, sorted. */
  public List<String> words()
  {
    return new ArrayList<String>(_learned.values());
  }

  boolean is_learned(String word)
  {
    return _learned.containsKey(key(word));
  }

  /** Forget the oldest words that are not learned yet. */
  void forget_old_pending()
  {
    int pending = _counts.size() - _learned.size();
    Iterator<Map.Entry<String, Entry>> it = _counts.entrySet().iterator();
    while (pending > MAX_PENDING && it.hasNext())
    {
      if (it.next().getValue().count < LEARN_THRESHOLD)
      {
        it.remove();
        pending--;
      }
    }
  }

  /** Lowercase words that are only capitalized, for example at the beginning
      of a sentence. Words with other uppercase letters, like "LED" or
      "iPhone", are kept as typed. */
  static String canonical(String word)
  {
    if (word.length() > 1 && Character.isUpperCase(word.charAt(0)))
    {
      String rest = word.substring(1);
      if (rest.equals(rest.toLowerCase()))
        return word.toLowerCase();
    }
    return word;
  }

  /** Sorted by normalized form, then the exact word to keep words that differ
      only in case or diacritics distinct. */
  static String key(String word)
  {
    return Suggestions.normalize(word) + "\0" + word;
  }

  static String context_key(String previous_word)
  {
    return previous_word.toLowerCase();
  }

  /** One word per line: its count, the word and the previous words separated
      by spaces, separated by tabs. */
  void parse(String s)
  {
    if (s == null)
      return;
    for (String line : s.split("\n"))
    {
      String[] fields = line.split("\t");
      if (fields.length < 2 || fields[1].length() == 0)
        continue;
      Entry e;
      try { e = new Entry(Integer.parseInt(fields[0])); }
      catch (NumberFormatException exn) { continue; }
      if (fields.length >= 3)
        for (String c : fields[2].split(" "))
          if (c.length() > 0)
            e.contexts.add(c);
      String w = fields[1];
      _counts.put(w, e);
      if (e.count >= LEARN_THRESHOLD)
        _learned.put(key(w), w);
    }
  }

  String serialize()
  {
    StringBuilder b = new StringBuilder();
    for (Map.Entry<String, Entry> e : _counts.entrySet())
    {
      b.append(e.getValue().count).append('\t').append(e.getKey());
      String sep = "\t";
      for (String c : e.getValue().contexts)
      {
        b.append(sep).append(c);
        sep = " ";
      }
      b.append('\n');
    }
    return b.toString();
  }

  static final class Entry
  {
    int count;
    /** Previous words after which the autocorrection was undone. */
    final LinkedHashSet<String> contexts = new LinkedHashSet<String>();

    Entry(int c) { count = c; }

    void add_context(String previous_word)
    {
      if (previous_word == null || previous_word.length() == 0)
        return;
      String k = context_key(previous_word);
      contexts.remove(k);
      contexts.add(k);
      Iterator<String> it = contexts.iterator();
      while (contexts.size() > MAX_CONTEXTS)
      {
        it.next();
        it.remove();
      }
    }
  }

  void save()
  {
    _storage.save(serialize());
  }

  public static interface Storage
  {
    public String load();
    public void save(String s);
  }
}
