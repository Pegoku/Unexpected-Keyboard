package juloo.keyboard2.suggestions;

import org.junit.Test;
import static org.junit.Assert.*;

public class TypingHistoryTest
{
  TypingHistory history = new TypingHistory("", () -> {});

  @Test
  public void repeated_pairs()
  {
    history.record("coffee", "Morning");
    assertEquals("", history.serialize());
    history.record("coffee", "my");
    TypingHistory.Usage u = history.words.get("coffee");
    assertEquals(Bigrams.MAX_COST, u.cost("morning", true));
    assertTrue(u.cost(null, false) < Bigrams.MAX_COST);
    history.record("coffee", "morning");
    history.record("coffee", "morning");
    String data = history.serialize();
    assertFalse(data.contains("my"));
    u = new TypingHistory(data, () -> {}).words.get("coffee");
    assertTrue(u.cost("morning", true) < u.cost(null, false));
    assertEquals(Bigrams.MAX_COST, u.cost("evening", true));
    history.forget("Morning");
    assertFalse(history.serialize().contains("morning"));
    history.forget("COFFEE");
    assertEquals("", history.serialize());
  }

  @Test
  public void bounded_and_decaying()
  {
    for (int i = 0; i < TypingHistory.MAX_WORDS; i++)
      history.record("today", "word" + i);
    TypingHistory.Usage u = history.words.get("today");
    assertEquals(128, u.count);
    assertEquals(TypingHistory.MAX_CONTEXTS, u.after.size());
    for (int i = 0; i < TypingHistory.MAX_WORDS; i++)
      history.record("word" + i, null);
    assertEquals(TypingHistory.MAX_WORDS, history.words.size());
    assertFalse(history.words.containsKey("today"));
  }

  @Test
  public void invalid_rows()
  {
    history = new TypingHistory("broken\ntest\tbad\nword\t4\n123\t5\n", () -> {});
    assertEquals("word\t4\n", history.serialize());
  }
}
