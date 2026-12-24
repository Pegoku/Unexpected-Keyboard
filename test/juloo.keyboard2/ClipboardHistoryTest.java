package juloo.keyboard2;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ClipboardHistoryTest
{
  private final ClipboardHistoryService.History history =
    new ClipboardHistoryService.History();
  private final List<String> clip = Arrays.asList("copy");

  @Test public void refresh_recovers_missed_copy_once()
  {
    history.record(clip, 1000, true, 1000, 1);
    List<String> next = Arrays.asList("one", "two");
    assertTrue(history.record(next, 2000, false, 3000, 1));
    assertFalse(history.record(next, 2000, true, 4000, 1));
    assertFalse(history.record(next, 2000, false, 5000, 1));
    assertEquals(Arrays.asList("two", "one", "copy"), history.entries(5000));
    assertTrue(history.entries(62000).isEmpty());
  }

  @Test public void pinning_keeps_newer_copies_and_refresh_skips_pinned_text()
  {
    history.record(clip, 1000, true, 1000, 1);
    List<String> next = Arrays.asList("new");
    history.record(next, 2000, true, 2000, 1);
    history.remove("copy");
    assertEquals(next, history.entries(3000));
    history.remove("new");
    assertFalse(history.record(next, 2000, false, 4000, 1));
    assertTrue(history.entries(4000).isEmpty());
  }

  @Test public void refresh_does_not_restore_expired_text()
  {
    assertFalse(history.record(clip, 1000, false, 61000, 1));
    assertTrue(history.entries(61000).isEmpty());
  }

  @Test public void copying_again_renews_a_single_row()
  {
    history.record(clip, 1000, true, 1000, 1);
    history.record(clip, 60000, false, 60000, 1);
    assertEquals(clip, history.entries(61000));
    assertTrue(history.entries(120000).isEmpty());
  }

  @Test public void without_timestamp_only_a_new_copy_renews_expired_text()
  {
    history.record(clip, 0, false, 1000, 1);
    assertTrue(history.entries(61000).isEmpty());
    assertFalse(history.record(clip, 0, false, 62000, 1));
    assertTrue(history.record(clip, 0, true, 63000, 1));
    assertEquals(clip, history.entries(63000));
  }
}
