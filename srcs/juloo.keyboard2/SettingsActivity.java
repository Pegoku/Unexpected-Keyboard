package juloo.keyboard2;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceManager;
import android.preference.PreferenceScreen;
import android.view.View;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class SettingsActivity extends PreferenceActivity
{
  static final int REQUEST_EXPORT = 1;
  static final int REQUEST_IMPORT = 2;

  @Override
  public void onCreate(Bundle savedInstanceState)
  {
    super.onCreate(savedInstanceState);
    // The preferences can't be read when in direct-boot mode. Avoid crashing
    // and don't allow changing the settings.
    // Run the config migration on this prefs as it might be different from the
    // one used by the keyboard, which have been migrated.
    try
    {
      Config.migrate(getPreferenceManager().getSharedPreferences());
    }
    catch (Exception _e) { fallbackEncrypted(); return; }
    addPreferencesFromResource(R.xml.settings);
    fit_system_windows(findViewById(android.R.id.content));

    boolean foldableDevice = FoldStateTracker.isFoldableDevice(this);
    findPreference("margin_bottom_portrait_unfolded").setEnabled(foldableDevice);
    findPreference("margin_bottom_landscape_unfolded").setEnabled(foldableDevice);
    findPreference("horizontal_margin_portrait_unfolded").setEnabled(foldableDevice);
    findPreference("horizontal_margin_landscape_unfolded").setEnabled(foldableDevice);
    findPreference("keyboard_height_unfolded").setEnabled(foldableDevice);
    findPreference("keyboard_height_landscape_unfolded").setEnabled(foldableDevice);

    findPreference("settings_export").setOnPreferenceClickListener(
        new Preference.OnPreferenceClickListener() {
          public boolean onPreferenceClick(Preference p)
          {
            start_export();
            return true;
          }
        });
    findPreference("settings_import").setOnPreferenceClickListener(
        new Preference.OnPreferenceClickListener() {
          public boolean onPreferenceClick(Preference p)
          {
            start_import();
            return true;
          }
        });
  }

  /** Nested preference screens are shown in their own dialog, which also needs
      to avoid the system bars. */
  @Override
  public boolean onPreferenceTreeClick(PreferenceScreen screen, Preference pref)
  {
    boolean r = super.onPreferenceTreeClick(screen, pref);
    if (pref instanceof PreferenceScreen)
    {
      Dialog d = ((PreferenceScreen)pref).getDialog();
      if (d != null && d.getWindow() != null)
        fit_system_windows(d.getWindow().getDecorView()
            .findViewById(android.R.id.content));
    }
    return r;
  }

  /** Pad the root view with the system bars insets. This must not be set in
      the theme, as it would apply to every preference row. */
  static void fit_system_windows(View v)
  {
    if (v == null)
      return;
    v.setFitsSystemWindows(true);
    v.requestApplyInsets();
  }

  void start_export()
  {
    String date = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
      .format(new Date());
    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("application/json");
    intent.putExtra(Intent.EXTRA_TITLE,
        "unexpected-keyboard-settings-" + date + ".json");
    startActivityForResult(intent, REQUEST_EXPORT);
  }

  void start_import()
  {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("*/*");
    startActivityForResult(intent, REQUEST_IMPORT);
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data)
  {
    if (result != RESULT_OK || data == null || data.getData() == null)
      return;
    Uri uri = data.getData();
    SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
    switch (request)
    {
      case REQUEST_EXPORT:
        try (OutputStream out = getContentResolver().openOutputStream(uri, "wt"))
        {
          SettingsBackup.export_to(prefs, out);
          toast(R.string.pref_settings_export_success);
        }
        catch (Exception e) { toast(R.string.pref_settings_export_failed); }
        break;
      case REQUEST_IMPORT:
        Set<String> old_keys = new HashSet<String>(prefs.getAll().keySet());
        try (InputStream inp = getContentResolver().openInputStream(uri))
        {
          SettingsBackup.import_from(prefs, inp);
        }
        catch (Exception e)
        {
          toast(R.string.pref_settings_import_failed);
          return;
        }
        // Files exported by older versions might need migrating.
        Config.migrate(prefs);
        // Settings absent from the imported file are back to their default
        // value. Remove them from the storage read by the keyboard too.
        if (Build.VERSION.SDK_INT >= 24)
        {
          old_keys.removeAll(prefs.getAll().keySet());
          SharedPreferences.Editor e =
            DirectBootAwarePreferences.get_protected_prefs(this).edit();
          for (String k : old_keys)
            e.remove(k);
          e.commit();
        }
        DirectBootAwarePreferences.copy_preferences_to_protected_storage(this,
            prefs);
        toast(R.string.pref_settings_import_success);
        recreate();
        break;
    }
  }

  void toast(int msg)
  {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }

  void fallbackEncrypted()
  {
    // Can't communicate with the user here.
    finish();
  }

  protected void onStop()
  {
    DirectBootAwarePreferences
      .copy_preferences_to_protected_storage(this,
          getPreferenceManager().getSharedPreferences());
    super.onStop();
  }
}
