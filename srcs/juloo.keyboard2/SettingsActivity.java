package juloo.keyboard2;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.preference.PreferenceActivity;
import android.preference.Preference;
import android.preference.PreferenceManager;
import android.preference.PreferenceScreen;
import android.view.View;

public class SettingsActivity extends PreferenceActivity
{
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
