package juloo.keyboard2.dict;

import android.content.res.Resources;
import android.text.TextUtils;
import android.util.Base64;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import juloo.keyboard2.R;

/** Access arrays in [dictionaries.xml]. */
public class SupportedDictionaries
{
  public String[] locales;
  public String[] names;

  Resources _res;
  // Computed on demand
  int[] _sizes = null;
  String[] _sha256 = null;

  SupportedDictionaries(Resources res)
  {
    locales = res.getStringArray(R.array.dictionaries_locale);
    names = res.getStringArray(R.array.dictionaries_name);
    _res = res;
  }

  public static SupportedDictionaries get(Resources res)
  {
    if (_cached == null)
      _cached = new SupportedDictionaries(res);
    return _cached;
  }
  static SupportedDictionaries _cached = null;

  /** Find the index for a given dictionary name. Return [-1] if not found. */
  public int find(String dict_name)
  {
    if (dict_name == null)
      return -1;
    int i = Arrays.binarySearch(locales, dict_name);
    return (i < 0) ? -1 : i;
  }

  public int length() { return locales.length; }

  public String dict_name(int i) { return locales[i]; }
  public String display_name(int i) { return names[i]; }
  public int size(int i) { return get_sizes()[i]; }

  /** Also works for groups of dictionaries, see
      [Dictionaries.group_of_names]. */
  public String get_display_name(String dict_name)
  {
    List<String> group = Dictionaries.names_of_group(dict_name);
    if (group.size() > 1)
    {
      List<String> display_names = new ArrayList<String>();
      for (String n : group)
        display_names.add(get_display_name(n));
      return TextUtils.join(" + ", display_names);
    }
    int i = find(dict_name);
    return (i >= 0) ? names[i] : dict_name;
  }

  /** Compact label for the suggestion bar. A single dictionary uses its
      display name. A group of dictionaries uses the language codes, for
      example "CA · EN · ES". The region is kept only when two dictionaries of
      the same language are selected, for example "EN-GB · EN-US". */
  public String get_short_display_name(String dict_name)
  {
    List<String> group = Dictionaries.names_of_group(dict_name);
    if (group.size() <= 1)
      return get_display_name(dict_name);
    List<String> langs = new ArrayList<String>();
    for (String n : group)
      langs.add(language_of(n));
    List<String> labels = new ArrayList<String>();
    for (int i = 0; i < group.size(); i++)
    {
      String lang = langs.get(i);
      boolean ambiguous = langs.indexOf(lang) != langs.lastIndexOf(lang);
      String label = ambiguous ? group.get(i).replace('_', '-') : lang;
      labels.add(label.toUpperCase(java.util.Locale.ROOT));
    }
    return TextUtils.join(" \u00B7 ", labels);
  }

  static String language_of(String dict_name)
  {
    int i = dict_name.indexOf('_');
    return (i < 0) ? dict_name : dict_name.substring(0, i);
  }

  /** SHA-256 hash of the dictionary in binary format. Return [null] if not
      found. */
  public byte[] get_sha256(String dict_name)
  {
    int i = find(dict_name);
    if (i < 0)
      return null;
    return Base64.decode(get_sha256s()[i], Base64.DEFAULT);
  }

  int[] get_sizes()
  {
    if (_sizes == null)
      _sizes = _res.getIntArray(R.array.dictionaries_size);
    return _sizes;
  }

  String[] get_sha256s()
  {
    if (_sha256 == null)
      _sha256 = _res.getStringArray(R.array.dictionaries_sha256);
    return _sha256;
  }
}
