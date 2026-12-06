package juloo.keyboard2.spellcheck;

import java.util.ArrayList;
import java.util.List;
import juloo.cdict.Cdict;
import juloo.keyboard2.suggestions.Suggestions;

/** Decide whether a word is correctly spelled according to a list of
    dictionaries and find corrections for it. */
public final class WordChecker
{
  /** Whether [word] is spelled correctly in any of [dicts]. A word written
      with a capital letter or in all caps is also correct if its lowercase
      form is. Words with an elided article like "l'any" and hyphenated words
      are correct if all their parts are. */
  public static boolean is_known(Cdict[] dicts, String word)
  {
    word = normalize_apostrophes(word);
    if (is_known_word(dicts, word))
      return true;
    int apos = word.indexOf('\'');
    if (apos > 0 && apos <= MAX_ELIDED_LENGTH && apos + 1 < word.length()
        && is_known_word(dicts, word.substring(apos + 1)))
      return true;
    if (word.indexOf('-') > 0 && !word.endsWith("-"))
    {
      for (String part : word.split("-"))
        if (!is_known(dicts, part))
          return false;
      return true;
    }
    return false;
  }

  /** Corrections for a misspelled word, at most [max]. The word with the
      right diacritics comes first, then the most frequent words one edit
      away. */
  public static String[] corrections(Cdict[] dicts, String word, int max)
  {
    word = normalize_apostrophes(word);
    // Correct the part after an elided article and keep the article.
    String prefix = "";
    int apos = word.indexOf('\'');
    if (apos > 0 && apos <= MAX_ELIDED_LENGTH && apos + 1 < word.length())
    {
      prefix = word.substring(0, apos + 1);
      word = word.substring(apos + 1);
    }
    boolean all_caps = word.length() > 1 && word.equals(upper(word));
    boolean first_upper = Character.isUpperCase(word.charAt(0));
    String norm = Suggestions.apply_substitutions(word);
    List<String> res = new ArrayList<String>();
    // A word differing only in diacritics or case resolves to the right
    // word.
    for (Cdict d : dicts)
    {
      Cdict.Result r = d.find(norm);
      if (r.found)
        add_unique(res, d.word(r.index), word);
    }
    for (int dist = 1; dist <= 2 && res.size() < max; dist++)
    {
      int[][] found = new int[dicts.length][];
      for (int i = 0; i < dicts.length; i++)
        found[i] = dicts[i].distance(norm, dist, max * 2);
      for (String w : Suggestions.merge_by_freq(dicts, found))
        add_unique(res, w, word);
      // Words at distance 2 are only useful for longer words.
      if (norm.length() < 5)
        break;
    }
    int n = Math.min(max, res.size());
    String[] out = new String[n];
    for (int i = 0; i < n; i++)
    {
      String w = res.get(i);
      if (all_caps)
        w = upper(w);
      else if (first_upper)
        w = upper(w.substring(0, 1)) + w.substring(1);
      out[i] = prefix + w;
    }
    return out;
  }

  /** Characters that can appear inside words. */
  public static boolean is_word_punct(char c)
  {
    return c == '\'' || c == '’' || c == '-' || c == '·';
  }

  /** Private */

  /** Longest elided article or preposition, like "qu'" in French. */
  static final int MAX_ELIDED_LENGTH = 3;

  static boolean is_known_word(Cdict[] dicts, String word)
  {
    if (word.length() == 0)
      return false;
    String lower = lower(word);
    String capitalized = upper(lower.substring(0, 1)) + lower.substring(1);
    // "Hello" at the start of a sentence or "HELLO" in all caps. A proper
    // noun like "Paris" is also accepted as "PARIS" but not as "paris".
    String rest = word.substring(1);
    boolean try_variants = !lower.equals(word)
      && (rest.equals(upper(rest)) || rest.equals(lower(rest)));
    for (Cdict d : dicts)
    {
      if (has_exact(d, word))
        return true;
      if (try_variants && (has_exact(d, lower) || has_exact(d, capitalized)))
        return true;
    }
    return false;
  }

  /** Whether [w] is in [d] with exactly this spelling. The lookup also
      resolves aliases, like a word written without its diacritics, which
      must not be accepted. */
  static boolean has_exact(Cdict d, String w)
  {
    Cdict.Result r = d.find(w);
    if (r.found && d.word(r.index).equals(w))
      return true;
    // The dictionary might only index the words by their normalized form.
    r = d.find(Suggestions.apply_substitutions(w));
    return r.found && d.word(r.index).equals(w);
  }

  static void add_unique(List<String> res, String w, String typed)
  {
    if (w.equals(typed) || res.contains(w))
      return;
    res.add(w);
  }

  static String normalize_apostrophes(String w)
  {
    return w.replace('’', '\'');
  }

  static String lower(String s) { return s.toLowerCase(); }
  static String upper(String s) { return s.toUpperCase(); }
}
