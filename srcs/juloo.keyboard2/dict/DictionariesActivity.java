package juloo.keyboard2.dict;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;
import java.util.zip.GZIPInputStream;
import juloo.cdict.Cdict;
import juloo.keyboard2.Logs;
import juloo.keyboard2.R;
import juloo.keyboard2.Utils;
import juloo.keyboard2.suggestions.Bigrams;
import juloo.keyboard2.suggestions.UserDictionary;

public class DictionariesActivity extends Activity
{
  static final int REQUEST_OPEN_FILE = 1;

  @Override
  public void onCreate(Bundle savedInstanceState)
  {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.dictionaries_activity);
    View combinations = findViewById(R.id.combinations);
    if (android.os.Build.VERSION.SDK_INT >= 24
        && !getSystemService(android.os.UserManager.class).isUserUnlocked())
      combinations.setVisibility(View.GONE);
    else
      combinations.setOnClickListener(v -> startActivity(new Intent(this, CombinationsActivity.class)));
  }

  /** Called from the layout. */
  public void install_from_file(View v)
  {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("*/*");
    startActivityForResult(intent, REQUEST_OPEN_FILE);
  }

  /** Called from the layout. List the learned words, tapping a word offers
      to forget it. */
  public void manage_user_dictionary(View v)
  {
    final UserDictionary ud = UserDictionary.instance(this);
    List<String> ws = ud.words();
    final String[] words = ws.toArray(new String[ws.size()]);
    AlertDialog.Builder b = new AlertDialog.Builder(this)
      .setTitle(R.string.user_dictionary_manage)
      .setNegativeButton(android.R.string.cancel, null)
      .setNeutralButton(R.string.user_dictionary_add,
          new DialogInterface.OnClickListener()
          {
            public void onClick(DialogInterface d, int which)
            {
              add_user_word();
            }
          });
    if (words.length == 0)
      b.setMessage(R.string.user_dictionary_empty);
    else
      b.setItems(words, new DialogInterface.OnClickListener()
          {
            public void onClick(DialogInterface d, int which)
            {
              confirm_remove_user_word(words[which]);
            }
          });
    b.show();
  }

  void confirm_remove_user_word(final String word)
  {
    new AlertDialog.Builder(this)
      .setMessage(getString(R.string.user_dictionary_remove, word))
      .setNegativeButton(android.R.string.cancel,
          new DialogInterface.OnClickListener()
          {
            public void onClick(DialogInterface d, int which)
            {
              manage_user_dictionary(null);
            }
          })
      .setPositiveButton(android.R.string.ok,
          new DialogInterface.OnClickListener()
          {
            public void onClick(DialogInterface d, int which)
            {
              UserDictionary.instance(DictionariesActivity.this).remove(word);
              manage_user_dictionary(null);
            }
          })
      .show();
  }

  void add_user_word()
  {
    final EditText input = new EditText(this);
    input.setSingleLine(true);
    new AlertDialog.Builder(this)
      .setTitle(R.string.user_dictionary_add)
      .setView(input)
      .setNegativeButton(android.R.string.cancel,
          new DialogInterface.OnClickListener()
          {
            public void onClick(DialogInterface d, int which)
            {
              manage_user_dictionary(null);
            }
          })
      .setPositiveButton(android.R.string.ok,
          new DialogInterface.OnClickListener()
          {
            public void onClick(DialogInterface d, int which)
            {
              UserDictionary.instance(DictionariesActivity.this)
                .add(input.getText().toString());
              manage_user_dictionary(null);
            }
          })
      .show();
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data)
  {
    if (request != REQUEST_OPEN_FILE || result != RESULT_OK || data == null
        || data.getData() == null)
      return;
    Uri uri = data.getData();
    String file_name = query_display_name(uri);
    String dict_name = dict_name_of_file_name(file_name);
    if (dict_name == null)
    {
      String msg = getString(R.string.dictionaries_from_file_unknown_name,
          file_name);
      Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
      return;
    }
    new Thread()
    {
      public void run()
      {
        final boolean ok = install(uri, dict_name);
        runOnUiThread(new Runnable()
            {
              public void run()
              {
                Toast.makeText(DictionariesActivity.this,
                    ok ? R.string.dictionaries_download_success :
                    R.string.dictionaries_from_file_failed,
                    Toast.LENGTH_SHORT).show();
                refresh_lists();
              }
            });
      }
    }.start();
  }

  boolean install(Uri uri, String dict_name)
  {
    try
    {
      InputStream inp = getContentResolver().openInputStream(uri);
      byte[] data = Utils.read_all_bytes(inp);
      inp.close();
      // Accept dictionaries compressed with gzip, as distributed.
      if (data.length >= 2 && (data[0] & 0xFF) == 0x1F
          && (data[1] & 0xFF) == 0x8B)
        data = Utils.read_all_bytes(
            new GZIPInputStream(new ByteArrayInputStream(data)));
      // Bigrams files go along a dictionary, for example "ca.bigrams".
      if (data.length >= 4 && data[0] == 'U' && data[1] == 'K'
          && data[2] == 'B' && data[3] == 'G')
      {
        Bigrams.of_bytes(data); // Check that the file can load.
        Dictionaries.instance(this).install_bigrams(dict_name, data);
        return true;
      }
      Cdict.of_bytes(data); // Check that the dictionary can load.
      Dictionaries.instance(this).install(dict_name, data);
      return true;
    }
    catch (Exception e)
    {
      Logs.exn("Install dictionary from file", e);
      return false;
    }
  }

  void refresh_lists()
  {
    int[] ids = new int[]{ R.id.dictionaries_device_locales,
      R.id.dictionaries_all };
    for (int id : ids)
    {
      DictionaryListView v = (DictionaryListView)findViewById(id);
      if (v != null)
        v.refresh();
    }
  }

  String query_display_name(Uri uri)
  {
    String name = null;
    Cursor c = getContentResolver().query(uri,
        new String[]{ OpenableColumns.DISPLAY_NAME }, null, null, null);
    if (c != null)
    {
      if (c.moveToFirst())
        name = c.getString(0);
      c.close();
    }
    return (name != null) ? name : uri.getLastPathSegment();
  }

  /** Find the supported dictionary whose name is the longest prefix of
      [file_name], for example "ca.dict" or "pt_BR (1).dict". Returns [null]
      if there's none. */
  String dict_name_of_file_name(String file_name)
  {
    if (file_name == null)
      return null;
    SupportedDictionaries ds = SupportedDictionaries.get(getResources());
    String best = null;
    for (int i = 0; i < ds.length(); i++)
    {
      String n = ds.dict_name(i);
      if (file_name.startsWith(n)
          && (file_name.length() == n.length()
            || !Character.isLetter(file_name.charAt(n.length())))
          && (best == null || n.length() > best.length()))
        best = n;
    }
    return best;
  }
}
