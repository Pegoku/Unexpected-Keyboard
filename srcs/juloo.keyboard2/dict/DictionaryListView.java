package juloo.keyboard2.dict;

import android.content.Context;
import android.util.AttributeSet;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.security.MessageDigest;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import juloo.cdict.Cdict;
import juloo.keyboard2.DeviceLocales;
import juloo.keyboard2.Logs;
import juloo.keyboard2.R;
import juloo.keyboard2.Utils;
import juloo.keyboard2.suggestions.Bigrams;

public class DictionaryListView extends LinearLayout
{
  List<DictView> _dict_views;
  Dictionaries _dictionaries;
  Set<String> _pending = new HashSet<String>();

  public DictionaryListView(Context ctx, AttributeSet attrs)
  {
    super(ctx, attrs);
    setOrientation(LinearLayout.VERTICAL);
    _dictionaries = Dictionaries.instance(ctx);
    _dict_views = new ArrayList<DictView>();
    boolean device_locales =
      attrs.getAttributeBooleanValue(null, "device_locales", true);
    if (device_locales)
      inflate_views_device_locales(ctx);
    else
      inflate_views_all(ctx);
    refresh();
  }

  void inflate_views_device_locales(Context ctx)
  {
    SupportedDictionaries ds = SupportedDictionaries.get(ctx.getResources());
    DeviceLocales locales = DeviceLocales.load(ctx);
    for (DeviceLocales.Loc loc : locales.installed)
    {
      if (loc.dictionary != null)
      {
        int idx = ds.find(loc.dictionary);
        if (idx >= 0)
          inflate_item(ctx, ds, idx);
      }
    }
  }

  void inflate_views_all(Context ctx)
  {
    SupportedDictionaries ds = SupportedDictionaries.get(ctx.getResources());
    for (int i = 0; i < ds.length(); i++)
      inflate_item(ctx, ds, i);
  }

  void inflate_item(Context ctx, SupportedDictionaries ds, int i)
  {
    View v = LayoutInflater.from(ctx)
      .inflate(R.layout.dictionary_download_item, this, false);
    _dict_views.add(this.new DictView(v, ds, i));
    addView(v);
  }

  /** Update the "installed" status of item views. Meaning whether the
      "download" or "delete" button is shown. */
  void refresh()
  {
    Set<String> installed = _dictionaries.get_installed();
    for (DictView d : _dict_views)
      d.refresh(installed);
  }

  void toggle_installed(String dict_name)
  {
    run_dictionary_action(dict_name, new Runnable()
        {
          public void run()
          {
            if (_dictionaries.get_installed().contains(dict_name))
              _dictionaries.uninstall(dict_name);
            else
            {
              try
              {
                install_dictionary_from_internet(dict_name);
                post_toast(getContext().getString(R.string.dictionaries_download_success));
              }
              catch (Exception e)
              {
                Logs.exn(dict_name, e);
                post_toast(getContext().getString(R.string.dictionaries_download_failed)
                    + " (" + e.getMessage() + ")");
              }
            }
          }
        });
  }

  /** Run action [r] for dictionary [name] if no action is already running for
      that dictionary. Calls [refresh] after the action completed. */
  void run_dictionary_action(String name, Runnable r)
  {
    if (_pending.contains(name))
      return;
    _pending.add(name);
    (new Thread()
     {
       public void run()
       {
         r.run();
         post(new Runnable()
             {
               public void run()
               {
                 _pending.remove(name);
                 refresh();
               }
             });
       }
     }).start();
    refresh();
  }

  final class DictView implements View.OnClickListener
  {
    public final String dict_name;
    public final ImageView download_button;

    public DictView(View view, SupportedDictionaries ds, int dict_index)
    {
      dict_name = ds.dict_name(dict_index);
      float size_mb = ds.size(dict_index) / 1048576.f;
      ((TextView)view.findViewById(R.id.dictionary_download_locale))
        .setText(ds.display_name(dict_index));
      ((TextView)view.findViewById(R.id.dictionary_download_size))
        .setText(NumberFormat.getInstance().format(size_mb) + "MB");
      download_button =
        (ImageView)view.findViewById(R.id.dictionary_download_button);
      download_button.setOnClickListener(this);
    }

    public void refresh(Set<String> installed)
    {
      int res =
        _pending.contains(dict_name) ? 0 :
        installed.contains(dict_name) ? R.drawable.ic_delete :
        R.drawable.ic_download;
      download_button.setImageResource(res);
    }

    @Override
    public void onClick(View v)
    {
      toggle_installed(dict_name);
    }
  }

  static final String DICT_REPO_URL =
    "https://raw.githubusercontent.com/Julow/Unexpected-Keyboard-dictionaries/refs/heads/main";
  /** Improved dictionaries with a bigrams file, for the languages listed in
      [dictionaries_extended.xml]. */
  static final String EXTENDED_DICT_REPO_URL =
    "https://raw.githubusercontent.com/Pegoku/Unexpected-Keyboard-dictionaries/refs/heads/main";

  URL url_of_file(String dict_name, String ext) throws MalformedURLException
  {
    int format_version = Cdict.format_version();
    String repo = (extended_index(dict_name) >= 0) ?
      EXTENDED_DICT_REPO_URL : DICT_REPO_URL;
    return new URL(repo + "/v" + format_version + "/" + dict_name + ext);
  }

  /** Download a file that is compressed with gzip at rest. */
  byte[] download(URL url) throws Exception
  {
    // Do not use server side compression and force decompression.
    URLConnection con = url.openConnection();
    con.setRequestProperty("Accept-Encoding", "identity");
    return Utils.read_all_bytes(new GZIPInputStream(con.getInputStream()));
  }

  void install_dictionary_from_internet(String dict_name) throws Exception
  {
    byte[] data = download(url_of_file(dict_name, ".dict"));
    SupportedDictionaries ds = SupportedDictionaries.get(getResources());
    checksum(ds.get_sha256(dict_name), data);
    Cdict.of_bytes(data); // Check that the dictionary can load.
    int ext = extended_index(dict_name);
    byte[] bigrams = null;
    if (ext >= 0)
    {
      bigrams = download(url_of_file(dict_name, ".bigrams"));
      String[] sums =
        getResources().getStringArray(R.array.extended_bigrams_sha256);
      checksum(Base64.decode(sums[ext], Base64.DEFAULT), bigrams);
      Bigrams.of_bytes(bigrams); // Check that the file can load.
    }
    _dictionaries.install(dict_name, data);
    if (bigrams != null)
      _dictionaries.install_bigrams(dict_name, bigrams);
  }

  /** Index of the dictionary in [dictionaries_extended.xml] or [-1]. */
  int extended_index(String dict_name)
  {
    return Arrays.asList(getResources()
        .getStringArray(R.array.extended_dictionaries)).indexOf(dict_name);
  }

  void checksum(byte[] expected, byte[] data) throws Exception
  {
    if (expected == null)
      throw new Exception("Unknown dict name");
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    md.update(data);
    byte[] got = md.digest();
    if (!MessageDigest.isEqual(expected, got))
      throw new Exception("Checksum mismatch");
  }

  void post_toast(String msg)
  {
    post(new Runnable()
        {
          public void run()
          {
            Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
          }
        });
  }
}
