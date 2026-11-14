package juloo.keyboard2.suggestions;

import java.util.Arrays;
import java.util.List;
import juloo.cdict.Cdict;
import juloo.keyboard2.dict.Dictionaries;
import juloo.keyboard2.Config;
import juloo.keyboard2.ComposeKey;
import juloo.keyboard2.ComposeKeyData;

/** Keep track of the word being typed and provide suggestions for
    [CandidatesView]. */
public final class Suggestions
{
  Callback _callback;
  Config _config;
  boolean _enabled;

  /** Current suggestions. The best suggestion is at index [0]. */
  public String[] suggestions = new String[MAX_COUNT];
  /** Number of suggestions at the beginning of the [suggestions] array that
      are not [null]. */
  public int count = 0;
  public String emoji_suggestion = null;
  /** Number of suggestions in [suggestions]. */
  public static final int MAX_COUNT = 3;

  public Suggestions(Callback c, Config conf)
  {
    _callback = c;
    _config = conf;
  }

  public void started()
  {
    _enabled = _config.editor_config.should_show_candidates_view;
    clear();
  }

  public void currently_typed_word(String word)
  {
    if (!_enabled)
      return;
    if (word.length() < 2 || _config.current_dictionary == null)
      clear();
    else
      query_suggestions(word);
    _callback.set_suggestions(this);
  }

  void clear()
  {
    count = 0;
    for (int i = 0; i < MAX_COUNT; i++)
      suggestions[i] = null;
    emoji_suggestion = null;
  }

  void query_suggestions(String word)
  {
    count = query_word(word);
    if (count == 0)
      query_elided_word(word);
  }

  /** Words starting with an elided article or preposition, like "l'any" in
      Catalan or "l'homme" in French, are not in the dictionaries. When the
      dictionary has no result for such a word, complete the part after the
      apostrophe and keep the elided prefix. */
  void query_elided_word(String word)
  {
    int apos = word.indexOf('\'');
    if (apos < 0 || word.length() - apos - 1 < 2)
      return;
    String prefix = word.substring(0, apos + 1);
    int n = query_word(word.substring(apos + 1));
    for (int i = 0; i < n; i++)
      suggestions[i] = prefix + suggestions[i];
    count = n;
    // Entering the emoji would remove the elided prefix.
    emoji_suggestion = null;
  }

  /** Fill [suggestions] and [emoji_suggestion] for the given word and return
      the number of suggestions. */
  int query_word(String word)
  {
    Cdict dict = _config.current_dictionary;
    boolean first_char_upper = Character.isUpperCase(word.charAt(0));
    word = apply_substitutions(word);
    Cdict.Result r = dict.find(word);
    int i = 0;
    if (r.found)
      suggestions[i++] = dict.word(r.index);
    // Query more results than needed as some might be duplicates. A word and
    // its alias without diacritics both resolve to the same word.
    int[] suffixes = dict.suffixes(r, MAX_COUNT * 2);
    // Disable distance search for small words and for words containing an
    // apostrophe, to give a chance to [query_elided_word].
    int[] dist = (word.length() < 3 || i + 1 >= MAX_COUNT
        || word.indexOf('\'') >= 0) ? NO_RESULTS :
      dict.distance(word, 1, MAX_COUNT * 2);
    for (int j = 0; i < MAX_COUNT
        && (j < suffixes.length || j < dist.length); j++)
    {
      if (suffixes.length > j)
        i = add_suggestion(dict.word(suffixes[j]), i);
      if (dist.length > j && i < MAX_COUNT)
        i = add_suggestion(dict.word(dist[j]), i);
    }
    if (first_char_upper)
      capitalize_results(suggestions, i);
    emoji_suggestion = query_emoji(word); // word with substitutions applied
    return i;
  }

  /** Add [w] at index [i] in [suggestions] unless it's already present.
      Returns the next index. */
  int add_suggestion(String w, int i)
  {
    for (int j = 0; j < i; j++)
      if (suggestions[j].equals(w))
        return i;
    suggestions[i] = w;
    return i + 1;
  }

  static void capitalize_results(String[] s, int count)
  {
    for (int i = 0; i < count; i++)
      s[i] = s[i].substring(0, 1).toUpperCase() + s[i].substring(1);
  }

  String query_emoji(String word)
  {
    Cdict dict = _config.emoji_dictionary;
    // Disable emoji suggestion for short words
    if (dict == null || word.length() < 3)
      return null;
    Cdict.Result r = dict.find(word);
    if (r.found)
      return dict.word(r.index);
    int[] s = dict.suffixes(r, 1);
    if (s.length > 0)
      return dict.word(s[0]);
    return null;
  }

  /** Apply the same substitutions that were used when building the
      dictionaries to find word aliases. This catches missing diacritics for
      example. */
  String apply_substitutions(String w)
  {
    StringBuilder b = new StringBuilder(w);
    int len = w.length();
    for (int i = 0; i < len; i++)
    {
      char r =
        ComposeKey.transform_char(ComposeKeyData.substitutions, b.charAt(i));
      if (r != 0) b.setCharAt(i, r);
    }
    return b.toString();
  }

  static final int[] NO_RESULTS = new int[0];

  public static interface Callback
  {
    public void set_suggestions(Suggestions suggestions);
  }
}
