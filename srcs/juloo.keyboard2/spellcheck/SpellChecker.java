package juloo.keyboard2.spellcheck;

import android.service.textservice.SpellCheckerService;
import android.view.textservice.SuggestionsInfo;
import android.view.textservice.TextInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import juloo.cdict.Cdict;
import juloo.keyboard2.Config;
import juloo.keyboard2.dict.Dictionaries;

/** System spell checker backed by the installed dictionaries. Once selected
    in the system settings, text fields underline the misspelled words and
    offer corrections. */
public final class SpellChecker extends SpellCheckerService
{
  @Override
  public Session createSession()
  {
    return new SpellSession();
  }

  final class SpellSession extends Session
  {
    /** The dictionaries in which the words are looked up. Empty if there are
        no dictionaries for the session's language, in which case no word is
        reported as misspelled. */
    Cdict[] _dicts = new Cdict[0];

    @Override
    public void onCreate()
    {
      _dicts = dictionaries_for(getLocale());
    }

    @Override
    public SuggestionsInfo onGetSuggestions(TextInfo text_info,
        int suggestions_limit)
    {
      String word = text_info.getText();
      int cookie = text_info.getCookie();
      int seq = text_info.getSequence();
      if (_dicts.length == 0 || word == null || !is_checkable(word))
        return new SuggestionsInfo(0, null, cookie, seq);
      if (WordChecker.is_known(_dicts, word))
        return new SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY,
            null, cookie, seq);
      String[] sugg =
        WordChecker.corrections(_dicts, word, Math.max(1, suggestions_limit));
      int attrs = SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO;
      if (sugg.length > 0)
        attrs |= SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS;
      return new SuggestionsInfo(attrs, sugg, cookie, seq);
    }
  }

  /** The installed dictionaries for the language of [locale], followed by the
      dictionaries the keyboard is currently using, which lets multilingual
      users type in the other languages without getting every word
      underlined. */
  Cdict[] dictionaries_for(String locale)
  {
    Dictionaries dicts = Dictionaries.instance(this);
    List<String> names = new ArrayList<String>();
    String lang = language_of(locale);
    // Exact locale first, for example "en_GB" before "en_US".
    for (String n : dicts.get_installed())
      if (n.equalsIgnoreCase(locale))
        names.add(n);
    for (String n : dicts.get_installed())
      if (!names.contains(n) && language_of(n).equals(lang))
        names.add(n);
    Config conf = Config.globalConfig();
    if (conf != null && conf.current_dictionary_name != null)
      for (String n : Dictionaries.names_of_group(conf.current_dictionary_name))
        if (!names.contains(n))
          names.add(n);
    List<Cdict> mains = new ArrayList<Cdict>();
    for (String n : names)
    {
      Cdict[] ds = dicts.load(n);
      Cdict main = (ds == null) ? null : Dictionaries.find_by_name(ds, "main");
      if (main != null)
        mains.add(main);
    }
    return mains.toArray(new Cdict[0]);
  }

  static String language_of(String locale)
  {
    if (locale == null)
      return "";
    int i = locale.indexOf('_');
    if (i < 0)
      i = locale.indexOf('-');
    return ((i < 0) ? locale : locale.substring(0, i))
      .toLowerCase(Locale.ROOT);
  }

  /** Numbers, single letters, URLs and the like are not spell checked. */
  static boolean is_checkable(String word)
  {
    if (word.length() < 2)
      return false;
    for (int i = 0; i < word.length(); i++)
    {
      char c = word.charAt(i);
      if (!Character.isLetter(c) && !WordChecker.is_word_punct(c)
          && Character.getType(c) != Character.NON_SPACING_MARK
          && Character.getType(c) != Character.COMBINING_SPACING_MARK)
        return false;
    }
    return true;
  }
}
