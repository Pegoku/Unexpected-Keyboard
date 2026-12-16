package juloo.keyboard2.suggestions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import juloo.cdict.Cdict;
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
  /** Words learned from the user. Might be [null]. */
  public UserDictionary user_dict = null;

  /** Current suggestions. The best suggestion is at index [0]. */
  public String[] suggestions = new String[MAX_COUNT];
  /** Number of suggestions at the beginning of the [suggestions] array that
      are not [null]. */
  public int count = 0;
  public String emoji_suggestion = null;
  /** Whether [suggestions] are predictions of the next word, made while no
      word is being typed. They are not meant to replace the typed word. */
  public boolean is_prediction = false;
  /** Number of suggestions in [suggestions]. */
  public static final int MAX_COUNT = 3;

  public Suggestions(Callback c, Config conf)
  {
    _callback = c;
    _config = conf;
  }

  public void started()
  {
    _last_committed = null;
    _sentence = new String[0];
    _phrase_length = 0;
    _dicts = null;
    _enabled = _config.editor_config.should_show_candidates_view;
    clear();
  }

  /** [previous_word] is the word before [word] in the same phrase or [null].
      It is used to rank the suggestions when the dictionaries have a bigrams
      file. */
  public void currently_typed_word(String word, String previous_word,
      String[] sentence, int phrase_length)
  {
    _last_typed_word = word;
    _last_previous_word = previous_word;
    if (!_enabled)
      return;
    if (_sentence != sentence || _dicts != _config.current_dictionaries
        || _phrase_length != phrase_length)
    {
      _sentence = sentence;
      _dicts = _config.current_dictionaries;
      _phrase_length = phrase_length;
      Bigrams[] bgs = _config.current_dictionaries_bigrams;
      _penalties = LanguageBias.penalties(sentence, bgs, _dicts);
      _phrases.clear();
      for (Bigrams bg : bgs)
        _phrases.add(phrase_length >= 2 && bg != null && bg.phrases != null
            ? bg.phrases.predictions(sentence, phrase_length)
            : Collections.emptyMap());
    }
    if (word.length() == 0 && _config.current_dictionary != null)
      predict_next_word(previous_word);
    else if (word.length() < 2 || _config.current_dictionary == null)
      clear();
    else
    {
      int[] contexts = contexts(previous_word);
      if (contexts != null)
        query_suggestions_in_context(word, previous_word, contexts);
      // Ranking in context might find nothing, for example when the typed
      // word is not in the bigrams files.
      if (contexts == null || count == 0)
        query_suggestions(word);
    }
    _callback.set_suggestions(this);
  }

  String[] _sentence;
  Cdict[] _dicts;
  int[] _penalties;
  int _phrase_length;
  final List<Map<String, Integer>> _phrases = new ArrayList<>();
  String _last_typed_word = "";
  String _last_previous_word = null;
  String _last_committed;

  boolean can_learn()
  {
    return _enabled && _config.suggestions_enabled
      && _config.editor_config.allow_learning && user_dict != null;
  }

  /** Count direct input and explicit selections. Only use a previous word
      that was itself committed by the user in this editor. */
  public void word_committed(String word, String previous, boolean selected)
  {
    String context = _last_committed;
    _last_committed = null;
    if (!can_learn() || _config.current_dictionary == null
        || !TypingHistory.valid_context(word))
      return;
    _last_committed = word;
    if (word.length() == 1)
      return;
    if (!selected && !word_in_dictionary(normalize(word)))
      user_dict.typed_unknown(word);
    if (user_dict.history != null)
      user_dict.history.record(UserDictionary.canonical(word),
          previous != null && previous.equalsIgnoreCase(context) ? context : null);
  }

  boolean word_in_dictionary(String key)
  {
    for (Cdict dict : _config.current_dictionaries)
      if (dict.find(key).found)
        return true;
    return false;
  }

  /** Include favorites even when they fall outside the small set of
      completions returned by a dictionary. Empty prefix predicts a word. */
  void personal_candidates(String typed, String previous)
  {
    if (can_learn() && user_dict.history != null)
      add_personal_candidates(user_dict.history, typed, previous);
  }

  void add_personal_candidates(TypingHistory history, String typed, String previous)
  {
    boolean prediction = typed.isEmpty();
    if (prediction && previous == null)
      return;
    String prefix = normalize(typed);
    String context = previous == null ? null : TypingHistory.key(previous);
    WordPair pin = prediction ? history.pins.get(context) : null;
    if (pin != null)
      add_candidate_with_cost(pin.next, 0);
    for (TypingHistory.Usage u : history.words.values())
    {
      if (pin != null && pin.next.equalsIgnoreCase(u.word))
        continue;
      if (u.count < 2 || !u.prefix.startsWith(prefix)
          || u.prefix.length() <= prefix.length())
        continue;
      int cost = u.cost(context, prediction);
      if (cost == Bigrams.MAX_COST)
        continue;
      if (!prediction)
        cost += PENALTY_PREFIX;
      String learned = user_dict.find(u.word);
      if (learned != null && learned.equalsIgnoreCase(u.word))
        add_candidate_with_cost(learned, cost);
      else
      {
        // Check the spelling and language before reusing a word learned
        // under a different dictionary selection.
        for (int d = 0; d < _dicts.length; d++)
        {
          Cdict.Result r = _dicts[d].find(u.prefix);
          if (!r.found)
            continue;
          String w = _dicts[d].word(r.index);
          if (w.equalsIgnoreCase(u.word))
            add_candidate_with_cost(w, cost + _penalties[d] * Bigrams.COST_UNIT);
        }
      }
    }
  }

  /** The autocorrection of [word], typed after [previous_word], has been
      undone. Refresh the suggestions as the word might not be corrected
      anymore. */
  public void word_rejected(String word, String previous_word)
  {
    if (!can_learn())
      return;
    user_dict.rejected(word, previous_word);
    currently_typed_word(_last_typed_word, _last_previous_word, _sentence,
        _phrase_length);
  }

  void clear()
  {
    count = 0;
    is_prediction = false;
    for (int i = 0; i < MAX_COUNT; i++)
      suggestions[i] = null;
    emoji_suggestion = null;
  }

  /** The index of [previous_word] in the bigrams file of each of the current
      dictionaries, [-1] for the dictionaries in which it can't be used as a
      context. Returns [null] if it can't be used in any dictionary. */
  int[] contexts(String previous_word)
  {
    Bigrams[] bgs = _config.current_dictionaries_bigrams;
    int[] contexts = new int[bgs.length];
    boolean any = false;
    for (int d = 0; d < bgs.length; d++)
    {
      contexts[d] = (bgs[d] == null) ? -1 : context_index(bgs[d], previous_word);
      any |= contexts[d] >= 0 || !_phrases.get(d).isEmpty();
    }
    return any ? contexts : null;
  }

  /** Suggest the words that most commonly follow [previous_word] when no
      word is being typed. Personal pairs also work without a bigrams file. */
  void predict_next_word(String previous_word)
  {
    clear();
    int[] contexts = contexts(previous_word);
    Bigrams[] bgs = _config.current_dictionaries_bigrams;
    _cand_words.clear();
    _cand_costs.clear();
    personal_candidates("", previous_word);
    String[] words = new String[MAX_COUNT];
    for (int d = 0; contexts != null && d < bgs.length; d++)
    {
      for (Map.Entry<String, Integer> entry : _phrases.get(d).entrySet())
        add_candidate_with_cost(entry.getKey(),
            entry.getValue() + _penalties[d] * Bigrams.COST_UNIT);
      if (contexts[d] < 0)
        continue;
      int n = most_likely_next_words(bgs[d], contexts[d], words);
      for (int i = 0; i < n; i++)
        add_candidate_with_cost(words[i],
            bgs[d].cost(contexts[d], bgs[d].find(words[i]))
            + _penalties[d] * Bigrams.COST_UNIT);
    }
    count = select_best_candidates();
    is_prediction = (count > 0);
  }

  /** Store the words that most commonly follow the word [context] into
      [dst], most likely first. Return the number of words stored. */
  static int most_likely_next_words(Bigrams bg, int context, String[] dst)
  {
    int max = dst.length;
    int[] best = new int[max]; // Entries, sorted by increasing cost
    int n = 0;
    int end = bg.entries_start(context + 1);
    // The entries are sorted by word index, not by cost.
    for (int e = bg.entries_start(context); e < end; e++)
    {
      int c = bg.entry_cost(e);
      if (n == max && c >= bg.entry_cost(best[max - 1]))
        continue;
      int j = (n < max) ? n++ : max - 1;
      for (; j > 0 && bg.entry_cost(best[j - 1]) > c; j--)
        best[j] = best[j - 1];
      best[j] = e;
    }
    for (int i = 0; i < n; i++)
      dst[i] = bg.word(bg.entry_word(best[i]));
    return n;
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
    String typed = word;
    Cdict[] dicts = _config.current_dictionaries;
    int n = dicts.length;
    boolean first_char_upper = Character.isUpperCase(word.charAt(0));
    word = apply_substitutions(word);
    String learned = learned_word(typed);
    List<String> learned_sfx = learned_completions(typed);
    int[][] exact = new int[n][];
    int[][] suffixes = new int[n][];
    int exact_count = (learned != null) ? 1 : 0;
    for (int d = 0; d < n; d++)
    {
      Cdict.Result r = dicts[d].find(word);
      exact[d] = r.found ? new int[]{ r.index } : NO_RESULTS;
      exact_count += exact[d].length;
      // Query more results than needed as some might be duplicates. A word
      // and its alias without diacritics both resolve to the same word.
      suffixes[d] = dicts[d].suffixes(r, MAX_COUNT * 2);
    }
    // Disable distance search for small words and for words containing an
    // apostrophe, to give a chance to [query_elided_word].
    boolean no_dist = word.length() < 3 || exact_count + 1 >= MAX_COUNT
      || word.indexOf('\'') >= 0;
    int[][] dist = new int[n][];
    for (int d = 0; d < n; d++)
      dist[d] = no_dist ? NO_RESULTS :
        dicts[d].distance(word, 1, MAX_COUNT * 2);
    // The typed word is a known word in any of the dictionaries: keep it
    // first.
    int i = 0;
    if (learned != null)
      i = add_suggestion(learned, i);
    for (String w : merge_by_freq(dicts, exact, _penalties))
      i = add_suggestion(w, i);
    // Reserve one slot for a frequent completion after exact matches.
    if (i < MAX_COUNT - 1)
    {
      _cand_words.clear();
      _cand_costs.clear();
      personal_candidates(typed, _last_previous_word);
      if (!_cand_words.isEmpty())
      {
        int best = _cand_costs.indexOf(Collections.min(_cand_costs));
        i = add_suggestion(_cand_words.get(best), i);
      }
    }
    // The words learned from the user are suggested before the other
    // completions but leave room for at least one of them.
    for (String w : learned_sfx)
      if (i < MAX_COUNT - 1)
        i = add_suggestion(w, i);
    List<String> sfx = merge_by_freq(dicts, suffixes, _penalties);
    List<String> dst = merge_by_freq(dicts, dist, _penalties);
    for (int j = 0; i < MAX_COUNT && (j < sfx.size() || j < dst.size()); j++)
    {
      if (sfx.size() > j)
        i = add_suggestion(sfx.get(j), i);
      if (dst.size() > j && i < MAX_COUNT)
        i = add_suggestion(dst.get(j), i);
    }
    if (first_char_upper)
      capitalize_results(suggestions, i);
    emoji_suggestion = query_emoji(word); // word with substitutions applied
    return i;
  }

  /** Merge the results obtained from several dictionaries into a list of
      words. The order of the results of each dictionary is kept and the more
      frequent words are picked first. In case of equal frequencies, the
      earlier dictionaries are preferred. */
  public static List<String> merge_by_freq(Cdict[] dicts, int[][] results)
  {
    return merge_by_freq(dicts, results, null);
  }

  static List<String> merge_by_freq(Cdict[] dicts, int[][] results, int[] penalties)
  {
    int n = dicts.length;
    if (n == 1) // Fast path
    {
      List<String> ws = new ArrayList<String>(results[0].length);
      for (int idx : results[0])
        ws.add(dicts[0].word(idx));
      return ws;
    }
    int[] pos = new int[n];
    List<String> ws = new ArrayList<String>();
    while (true)
    {
      int best = -1;
      int best_freq = Integer.MIN_VALUE;
      for (int d = 0; d < n; d++)
      {
        if (pos[d] >= results[d].length)
          continue;
        int f = dicts[d].freq(results[d][pos[d]]);
        if (penalties != null)
          f -= penalties[d];
        if (f > best_freq)
        {
          best = d;
          best_freq = f;
        }
      }
      if (best < 0)
        return ws;
      ws.add(dicts[best].word(results[best][pos[best]]));
      pos[best]++;
    }
  }

  /** Add [w] at index [i] in [suggestions] unless it's already present or
      [suggestions] is full. Returns the next index. */
  int add_suggestion(String w, int i)
  {
    if (i >= MAX_COUNT)
      return i;
    for (int j = 0; j < i; j++)
      if (suggestions[j].equals(w))
        return i;
    suggestions[i] = w;
    return i + 1;
  }

  /** Penalties added to the cost of candidates depending on how they match
      the typed word. The typed word is kept unless another word is much more
      likely after the previous word. */
  static final int PENALTY_TYPED = 0;
  static final int PENALTY_DIACRITICS = 2 * Bigrams.COST_UNIT;
  static final int PENALTY_PREFIX = 3 * Bigrams.COST_UNIT;
  static final int PENALTY_TYPO = 7 * Bigrams.COST_UNIT;

  final ArrayList<String> _cand_words = new ArrayList<String>();
  final ArrayList<Integer> _cand_costs = new ArrayList<Integer>();

  /** Like [query_suggestions] but rank the candidates by how likely they are
      after the previous word. Words that commonly follow the previous word
      are also suggested if they start like the typed word, even if they
      differ in diacritics, for example "és" for "es". [contexts] is the
      result of [contexts()]. */
  void query_suggestions_in_context(String typed, String previous_word,
      int[] contexts)
  {
    Cdict[] dicts = _config.current_dictionaries;
    Bigrams[] bgs = _config.current_dictionaries_bigrams;
    boolean first_char_upper = Character.isUpperCase(typed.charAt(0));
    String word = apply_substitutions(typed);
    String norm = normalize(typed);
    _cand_words.clear();
    _cand_costs.clear();
    for (String w : learned_completions(typed))
      add_candidate_with_cost(w, PENALTY_PREFIX + LEARNED_COST);
    for (Cdict dict : dicts)
    {
      Cdict.Result r = dict.find(word);
      if (r.found)
        add_candidate(dict.word(r.index), typed, norm, contexts);
      for (int s : dict.suffixes(r, CONTEXT_QUERY_COUNT))
        add_candidate(dict.word(s), typed, norm, contexts);
      if (word.length() >= 3)
        for (int d : dict.distance(word, 1, CONTEXT_QUERY_COUNT))
          add_candidate(dict.word(d), typed, norm, contexts);
    }
    for (int d = 0; d < bgs.length; d++)
    {
      for (String w : _phrases.get(d).keySet())
        if (normalize(w).startsWith(norm))
          add_candidate(w, typed, norm, contexts);
      if (contexts[d] < 0)
        continue;
      Bigrams bg = bgs[d];
      if (bg.accents != null)
        add_accent_choice(bg.accents, previous_word, typed, _penalties[d]);
      int end = bg.entries_start(contexts[d] + 1);
      for (int e = bg.entries_start(contexts[d]); e < end; e++)
      {
        String w = bg.word(bg.entry_word(e));
        if (normalize(w).startsWith(norm))
          add_candidate(w, typed, norm, contexts);
      }
    }
    personal_candidates(typed, previous_word);
    String learned = learned_word(typed);
    if (learned != null)
      add_candidate_with_cost(learned,
          learned_word_cost(learned, previous_word, contexts));
    int i = select_best_candidates();
    if (first_char_upper)
      capitalize_results(suggestions, i);
    emoji_suggestion = query_emoji(word);
    count = i;
  }

  /** Match the literal spelling so a typed accent never triggers a
      replacement here. The table already includes the diacritic cost. */
  void add_accent_choice(Phrases accents, String previous, String typed, int penalty)
  {
    String entry = accents.lookup(previous.toLowerCase(Locale.ROOT) + " "
        + typed.toLowerCase(Locale.ROOT));
    if (entry == null)
      return;
    int sep = entry.lastIndexOf(' ');
    add_candidate_with_cost(entry.substring(0, sep),
        Integer.parseInt(entry.substring(sep + 1)) + penalty * Bigrams.COST_UNIT);
  }

  /** Add a candidate unless already present. Its cost is how unlikely it is
      after the context word plus a penalty depending on how it matches the
      typed word. When several languages are used, the language in which the
      word is the most likely is used. */
  void add_candidate(String w, String typed, String typed_norm, int[] contexts)
  {
    if (_cand_words.contains(w))
      return;
    String norm = normalize(w);
    int penalty;
    if (w.equalsIgnoreCase(typed))
      penalty = PENALTY_TYPED;
    else if (norm.equals(typed_norm))
      penalty = PENALTY_DIACRITICS;
    else if (norm.startsWith(typed_norm))
      penalty = PENALTY_PREFIX;
    else
      penalty = PENALTY_TYPO;
    Bigrams[] bgs = _config.current_dictionaries_bigrams;
    int cost = Bigrams.MAX_COST;
    for (int d = 0; d < bgs.length; d++)
      if (bgs[d] != null)
      {
        int pair = bgs[d].cost(contexts[d], bgs[d].find(w));
        Integer phrase = _phrases.get(d).get(w);
        int score = phrase == null ? pair : Math.min(pair, phrase);
        cost = Math.min(cost, score + _penalties[d] * Bigrams.COST_UNIT);
      }
    add_candidate_with_cost(w, cost + penalty);
  }

  /** Cost given to the words learned from the user, which are not in the
      bigrams files. About the cost of a common word. */
  static final int LEARNED_COST = 10 * Bigrams.COST_UNIT;

  /** A learned word is kept unless a candidate commonly follows the previous
      word, for example "led" in "the lvd". It's always kept after the
      previous words after which the user undid its autocorrection. */
  int learned_word_cost(String learned, String previous_word, int[] contexts)
  {
    if (user_dict.rejected_after(learned, previous_word))
      return 0;
    Bigrams[] bgs = _config.current_dictionaries_bigrams;
    for (String w : _cand_words)
    {
      if (w.equals(learned))
        continue;
      for (int d = 0; d < bgs.length; d++)
        if (bgs[d] != null && bgs[d].has_entry(contexts[d], bgs[d].find(w)))
          return Bigrams.MAX_COST;
    }
    return 0;
  }

  /** The learned word that matches the typed word, or [null]. */
  String learned_word(String typed)
  {
    return (user_dict == null) ? null : user_dict.find(typed);
  }

  static final List<String> NO_WORDS = new ArrayList<String>();

  /** The learned words that start like the typed word. */
  List<String> learned_completions(String typed)
  {
    return (user_dict == null) ? NO_WORDS :
      user_dict.completions(typed, MAX_COUNT - 1);
  }

  void add_candidate_with_cost(String w, int cost)
  {
    int i = _cand_words.indexOf(w);
    if (i < 0)
    {
      _cand_words.add(w);
      _cand_costs.add(cost);
    }
    else if (cost < _cand_costs.get(i))
      _cand_costs.set(i, cost);
  }

  /** Store the best candidates into [suggestions] and return their number.
      Insertion order breaks ties, which favors the dictionary order. */
  int select_best_candidates()
  {
    int i = 0;
    for (; i < MAX_COUNT && i < _cand_words.size(); i++)
    {
      int best = i;
      for (int j = i + 1; j < _cand_words.size(); j++)
        if (_cand_costs.get(j) < _cand_costs.get(best))
          best = j;
      String w = _cand_words.get(best);
      Integer c = _cand_costs.get(best);
      _cand_words.remove(best);
      _cand_costs.remove(best);
      _cand_words.add(i, w);
      _cand_costs.add(i, c);
      suggestions[i] = w;
    }
    for (int j = i; j < MAX_COUNT; j++)
      suggestions[j] = null;
    return i;
  }

  /** Index of the previous word in [bg] or [-1] if it can't be used as a
      context. */
  static int context_index(Bigrams bg, String prev)
  {
    if (prev == null || prev.length() == 0)
      return -1;
    int i = bg.find(prev);
    if (i < 0)
      i = bg.find(prev.toLowerCase());
    // Elided articles like in "l'any" are not part of the context.
    int apos = prev.indexOf('\'');
    if (i < 0 && apos >= 0 && apos + 1 < prev.length())
      return context_index(bg, prev.substring(apos + 1));
    if (i < 0 || bg.entries_start(i) == bg.entries_start(i + 1))
      return -1;
    return i;
  }

  /** Lowercase and remove diacritics, using the same substitutions as the
      dictionaries. */
  static String normalize(String w)
  {
    return apply_substitutions(w.toLowerCase());
  }

  /** Number of results queried from the dictionary when ranking in
      context. */
  static final int CONTEXT_QUERY_COUNT = 8;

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
  public static String apply_substitutions(String w)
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
