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
  public void personalized_ranking()
  {
    UserDictionary dictionary = new UserDictionary(new UserDictionaryTest.MemStorage());
    dictionary.add("café");
    dictionary.add("cake");
    history.record("café", "I");
    history.record("café", "I");
    history.record("cake", "more");
    history.record("cake", "more");
    history.record("cake", "more");
    dictionary.history = new TypingHistory(history.serialize(), () -> {});
    Suggestions s = new Suggestions(null, null);
    s.user_dict = dictionary;
    s.add_personal_candidates(dictionary.history, "ca", "I");
    assertEquals(2, s.select_best_candidates());
    assertEquals("café", s.suggestions[0]);
    s._cand_words.clear();
    s._cand_costs.clear();
    s.add_personal_candidates(dictionary.history, "", "more");
    assertEquals(1, s.select_best_candidates());
    assertEquals("cake", s.suggestions[0]);
    dictionary.remove("cake");
    s._cand_words.clear();
    s._cand_costs.clear();
    s.add_personal_candidates(dictionary.history, "", "more");
    assertEquals(0, s.select_best_candidates());
  }

  @Test
  public void invalid_rows()
  {
    history = new TypingHistory("broken\ntest\tbad\nword\t4\n123\t5\n", () -> {});
    assertEquals("word\t4\n", history.serialize());
  }
}
