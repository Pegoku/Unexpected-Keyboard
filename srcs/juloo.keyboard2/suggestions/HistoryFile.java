package juloo.keyboard2.suggestions;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import juloo.keyboard2.Logs;

/** Keep usage statistics out of direct boot storage and Android backups. */
final class HistoryFile
{
  private final AtomicFile file;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final Executor writer = Executors.newSingleThreadExecutor();
  private final TypingHistory history;
  private boolean pending;

  static TypingHistory open(Context ctx)
  {
    if (Build.VERSION.SDK_INT >= 24 && !ctx.getSystemService(UserManager.class).isUserUnlocked())
      return null;
    return new HistoryFile(ctx).history;
  }

  private HistoryFile(Context ctx)
  {
    file = new AtomicFile(new File(ctx.getNoBackupFilesDir(), "typing-history"));
    String data = "";
    try { data = new String(file.readFully(), StandardCharsets.UTF_8); }
    catch (java.io.FileNotFoundException ignored) {}
    catch (IOException e) { Logs.exn("Read typing history", e); }
    history = new TypingHistory(data, this::schedule);
  }

  private void schedule()
  {
    if (pending)
      return;
    pending = true;
    handler.postDelayed(() -> {
      pending = false;
      String snapshot = history.serialize();
      writer.execute(() -> write(snapshot));
    }, 2000);
  }

  private void write(String snapshot)
  {
    FileOutputStream out = null;
    try
    {
      out = file.startWrite();
      out.write(snapshot.getBytes(StandardCharsets.UTF_8));
      file.finishWrite(out);
    }
    catch (IOException e)
    {
      file.failWrite(out);
      Logs.exn("Save typing history", e);
    }
  }
}
