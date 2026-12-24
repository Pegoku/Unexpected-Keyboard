package juloo.keyboard2;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build.VERSION;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class ClipboardHistoryService
{
  /** Start the service on startup and start listening to clipboard changes. */
  public static void on_startup(Context ctx, ClipboardPasteCallback cb)
  {
    get_service(ctx);
    _paste_callback = cb;
  }

  /** Start the service if it hasn't been started before. Returns [null] if the
      feature is unsupported. */
  public static ClipboardHistoryService get_service(Context ctx)
  {
    if (VERSION.SDK_INT <= 11)
      return null;
    if (_service == null)
      _service = new ClipboardHistoryService(ctx);
    return _service;
  }

  public static void set_history_enabled(boolean e)
  {
    Config.globalConfig().set_clipboard_history_enabled(e);
    if (_service == null)
      return;
    if (e)
      _service.add_current_clip(false);
    else
      _service.clear_history();
  }

  /** Send the given string to the editor. */
  public static void paste(String clip)
  {
    if (_paste_callback != null)
      _paste_callback.paste_from_clipboard_pane(clip);
  }

  /** The maximum size limits the amount of user data stored in memory but also
      gives a sense to the user that the history is not persisted and can be
      forgotten as soon as the app stops. */
  public static final int MAX_HISTORY_SIZE = 6;

  static ClipboardHistoryService _service = null;
  static ClipboardPasteCallback _paste_callback = null;

  ClipboardManager _cm;
  final History _history = new History();
  OnClipboardHistoryChange _listener = null;

  ClipboardHistoryService(Context ctx)
  {
    _cm = (ClipboardManager)ctx.getSystemService(Context.CLIPBOARD_SERVICE);
    _cm.addPrimaryClipChangedListener(this.new SystemListener());
  }

  public synchronized List<String> clear_expired_and_get_history()
  {
    return _history.entries(System.currentTimeMillis());
  }

  /** Recover a missed notification when the keyboard regains clipboard access. */
  public static void refresh()
  {
    if (_service != null)
      _service.add_current_clip(false);
  }

  /** This will call [on_clipboard_history_change]. */
  public synchronized void remove_history_entry(String clip)
  {
    _history.remove(clip);
    // A missed callback can leave even the newest row out of sync with Android.
    ClipData current = current_clip();
    if (current != null && current.getItemCount() == 1 &&
        android.text.TextUtils.equals(clip, current.getItemAt(0).getText()))
    {
      if (VERSION.SDK_INT >= 28)
        _cm.clearPrimaryClip();
      else
        _cm.setText("");
    }
    if (_listener != null)
      _listener.on_clipboard_history_change();
  }

  public synchronized void clear_history()
  {
    _history.clear();
    if (_listener != null)
      _listener.on_clipboard_history_change();
  }

  public void set_on_clipboard_history_change(OnClipboardHistoryChange l) { _listener = l; }

  public static interface OnClipboardHistoryChange
  {
    public void on_clipboard_history_change();
  }

  private ClipData current_clip()
  {
    // Access can fail while the keyboard is disconnected. Retry on next refresh.
    try { return _cm.getPrimaryClip(); } catch (Exception e) { return null; }
  }

  /** Add what is currently in the system clipboard into the history. */
  synchronized void add_current_clip(boolean notified)
  {
    Config config = Config.globalConfig();
    if (!config.clipboard_history_enabled)
      return;
    ClipData clip = current_clip();
    if (clip == null)
      return;
    long timestamp = VERSION.SDK_INT >= 26 ? clip.getDescription().getTimestamp() : 0;
    List<String> texts = new ArrayList<String>();
    for (int i = 0; i < clip.getItemCount(); i++)
    {
      CharSequence text = clip.getItemAt(i).getText();
      if (text != null && text.length() > 0)
        texts.add(text.toString());
    }
    if (_history.record(texts, timestamp, notified, System.currentTimeMillis(),
          config.clipboard_history_duration) && _listener != null)
      _listener.on_clipboard_history_change();
  }

  final class SystemListener implements ClipboardManager.OnPrimaryClipChangedListener
  {
    public SystemListener() {}

    @Override
    public void onPrimaryClipChanged()
    {
      add_current_clip(true);
    }
  }

  static final class History
  {
    private final List<HistoryEntry> items = new ArrayList<HistoryEntry>();
    private long last_timestamp = -1;
    private int last_hash;

    void clear()
    {
      items.clear();
      last_timestamp = -1;
    }

    void remove(String clip)
    {
      Iterator<HistoryEntry> it = items.iterator();
      while (it.hasNext())
        if (it.next().content.equals(clip))
          it.remove();
    }

    boolean record(List<String> texts, long timestamp, boolean notified,
        long now, int ttl_minutes)
    {
      // Remember the last clip even after pinning or expiry, without retaining
      // its text. Older Android versions only signal a fresh copy via callbacks.
      int hash = texts.hashCode();
      if (timestamp == last_timestamp && hash == last_hash &&
          (timestamp > 0 || !notified))
        return false;
      last_timestamp = timestamp;
      last_hash = hash;
      long copied = timestamp > 0 ? timestamp : now;
      long expiry = ttl_minutes < 0 ? Long.MAX_VALUE :
        copied + TimeUnit.MINUTES.toMillis(ttl_minutes);
      if (expiry <= now || texts.isEmpty())
        return false;
      for (String text : texts)
      {
        // Copying the same text again renews its lifetime without adding a row.
        if (!items.isEmpty() && items.get(0).content.equals(text))
          items.remove(0);
        if (items.size() >= MAX_HISTORY_SIZE)
          items.remove(items.size() - 1);
        items.add(0, new HistoryEntry(text, expiry));
      }
      return true;
    }

    List<String> entries(long now)
    {
      List<String> result = new ArrayList<String>();
      Iterator<HistoryEntry> it = items.iterator();
      while (it.hasNext())
      {
        HistoryEntry entry = it.next();
        if (entry.expiry_timestamp <= now)
          it.remove();
        else
          result.add(entry.content);
      }
      return result;
    }
  }

  static final class HistoryEntry
  {
    final String content;
    final long expiry_timestamp;

    HistoryEntry(String text, long expiry)
    {
      content = text;
      expiry_timestamp = expiry;
    }
  }

  public interface ClipboardPasteCallback
  {
    public void paste_from_clipboard_pane(String content);
  }
}
