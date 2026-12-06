package juloo.keyboard2;

import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Export and import the keyboard settings as a JSON file. Each value is
    stored with its type so that it can be restored exactly. */
public final class SettingsBackup
{
  static final String FORMAT = "unexpected-keyboard-settings";
  static final int FORMAT_VERSION = 1;

  /** Keys that describe the state of this installation rather than a user
      choice. */
  static boolean is_excluded(String key)
  {
    return key.equals("need_migration");
  }

  public static void export_to(SharedPreferences prefs, OutputStream out)
    throws Exception
  {
    JSONObject values = new JSONObject();
    for (Map.Entry<String, ?> entry : prefs.getAll().entrySet())
    {
      String k = entry.getKey();
      Object v = entry.getValue();
      if (is_excluded(k) || v == null)
        continue;
      JSONObject item = new JSONObject();
      if (v instanceof Boolean)
        item.put("type", "boolean").put("value", v);
      else if (v instanceof Float)
        item.put("type", "float").put("value", ((Float)v).doubleValue());
      else if (v instanceof Integer)
        item.put("type", "int").put("value", v);
      else if (v instanceof Long)
        item.put("type", "long").put("value", v);
      else if (v instanceof String)
        item.put("type", "string").put("value", v);
      else if (v instanceof Set)
      {
        JSONArray arr = new JSONArray();
        for (Object s : (Set<?>)v)
          arr.put(s);
        item.put("type", "string_set").put("value", arr);
      }
      else
        continue;
      values.put(k, item);
    }
    JSONObject root = new JSONObject();
    root.put("format", FORMAT);
    root.put("format_version", FORMAT_VERSION);
    root.put("settings", values);
    out.write(root.toString(2).getBytes("UTF-8"));
    out.flush();
  }

  /** Replace every setting with the content of the file. Throws without
      changing anything if the file is not a valid settings export. */
  public static void import_from(SharedPreferences prefs, InputStream inp)
    throws Exception
  {
    JSONObject root = new JSONObject(read_all(inp));
    if (!FORMAT.equals(root.optString("format")))
      throw new JSONException("Not a settings file");
    JSONObject values = root.getJSONObject("settings");
    // Parse everything before touching the preferences.
    SharedPreferences.Editor e = prefs.edit();
    boolean need_migration = prefs.getBoolean("need_migration", true);
    e.clear();
    if (prefs.contains("need_migration"))
      e.putBoolean("need_migration", need_migration);
    Iterator<String> keys = values.keys();
    while (keys.hasNext())
    {
      String k = keys.next();
      if (is_excluded(k))
        continue;
      JSONObject item = values.getJSONObject(k);
      String type = item.getString("type");
      switch (type)
      {
        case "boolean": e.putBoolean(k, item.getBoolean("value")); break;
        case "float": e.putFloat(k, (float)item.getDouble("value")); break;
        case "int": e.putInt(k, item.getInt("value")); break;
        case "long": e.putLong(k, item.getLong("value")); break;
        case "string": e.putString(k, item.getString("value")); break;
        case "string_set":
          JSONArray arr = item.getJSONArray("value");
          Set<String> set = new HashSet<String>();
          for (int i = 0; i < arr.length(); i++)
            set.add(arr.getString(i));
          e.putStringSet(k, set);
          break;
        default: throw new JSONException("Unknown type " + type);
      }
    }
    if (!e.commit())
      throw new Exception("Failed to save the settings");
  }

  static String read_all(InputStream inp) throws Exception
  {
    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    byte[] b = new byte[8192];
    int n;
    while ((n = inp.read(b)) > 0)
      buf.write(b, 0, n);
    return buf.toString("UTF-8");
  }
}
