package juloo.keyboard2;

import org.junit.Test;
import static org.junit.Assert.*;

public class CurrentlyTypedWordTest
{
  public CurrentlyTypedWordTest() {}

  static CurrentlyTypedWord typed(String... chunks)
  {
    CurrentlyTypedWord w = new CurrentlyTypedWord(null,
        new CurrentlyTypedWord.Callback() {
          public void currently_typed_word(String word) {}
        });
    w._enabled = true;
    for (String c : chunks)
      w.typed(c);
    return w;
  }

  static void check(String word, String prev, CurrentlyTypedWord w)
  {
    assertEquals(word, w.get());
    assertEquals(prev, w.previous_word());
  }

  @Test
  public void only_direct_input_is_learnable()
  {
    CurrentlyTypedWord w = typed();
    w.typed("pasted");
    w.typed("s", true);
    assertFalse(w._typed_here);
    w.typed(" ", true);
    w.typed("a", true);
    w.typed("b", true);
    assertTrue(w._typed_here);
    w.set_current_word("editor");
    w.typed("s", true);
    assertFalse(w._typed_here);
    w.typed(" ", true);
    w.typed("z", true);
    w.typed("macro");
    assertFalse(w._typed_here);
  }

  @Test
  public void previous_word()
  {
    check("bon", null, typed("bon"));
    check("di", "bon", typed("bon di"));
    check("di", "bon", typed("b", "o", "n", " ", "d", "i"));
    check("", "bon", typed("bon "));
    check("ho", "fer", typed("fer-ho"));
    check("molt", "és", typed("Això és molt"));
    // Two spaces don't lose the previous word.
    check("dia", "bon", typed("bon  dia"));
    // Punctuation starts a new phrase.
    check("però", null, typed("Sí, però"));
    check("Bon", null, typed("Això. Bon"));
    check("", null, typed("Això."));
    check("x", null, typed("a\nx"));
  }

  @Test
  public void sentence_words()
  {
    CurrentlyTypedWord w = typed("Old text. I ", "don't", " know,  ");
    check("", null, w);
    String[] words = w.sentence_words();
    assertArrayEquals(new String[]{"know", "don't", "I"}, words);
    w.typed("ye");
    assertSame(words, w.sentence_words());
    w.typed("t! Bon dia ");
    assertArrayEquals(new String[]{"dia", "Bon"}, w.sentence_words());
    w.set_current_word("a long line\nnew text");
    assertArrayEquals(new String[]{"new"}, w.sentence_words());
    w.set_current_word((CharSequence)null);
    assertEquals(0, w.sentence_words().length);
    w.typed("one ".repeat(20) + "last ");
    assertEquals(CurrentlyTypedWord.MAX_SENTENCE_WORDS, w.sentence_words().length);
    assertEquals("last", w.sentence_words()[0]);
  }

  @Test
  public void phrase_length()
  {
    CurrentlyTypedWord w = typed("I think we should ");
    assertEquals(3, w.phrase_length());
    w.typed(", ");
    assertEquals(0, w.phrase_length());
    assertEquals(4, w.sentence_words().length);
    w.typed("you  know ");
    assertEquals(2, w.phrase_length());
    w.set_current_word("Yes. Now ");
    assertEquals(1, w.phrase_length());
    assertEquals(1, w.sentence_words().length);
  }

  @Test
  public void editor_text()
  {
    CurrentlyTypedWord w = typed();
    w.set_current_word("bon di");
    check("di", "bon", w);
    // Truncated text: the first word might be incomplete and is not used.
    String pad = "x".repeat(CurrentlyTypedWord.TEXT_BEFORE_CURSOR_LENGTH);
    w.set_current_word(pad + "ció és");
    check("és", null, w);
    w.set_current_word(pad + "ció és molt");
    check("molt", "és", w);
    w.set_current_word((CharSequence)null);
    check("", null, w);
  }
}
