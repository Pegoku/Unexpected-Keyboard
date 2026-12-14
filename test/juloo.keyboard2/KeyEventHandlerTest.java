package juloo.keyboard2;

import org.junit.Test;
import static org.junit.Assert.*;
import static juloo.keyboard2.KeyEventHandler.autocorrection_for;

public class KeyEventHandlerTest
{
  @Test public void preserve_words_with_digits()
  {
    assertNull(autocorrection_for("2nd", "and"));
    assertNull(autocorrection_for("H2O", "who"));
    assertNull(autocorrection_for("abc3", "abc"));
    assertNull(autocorrection_for("٢nd", "and"));
  }

  @Test public void correct_only_changed_words()
  {
    assertEquals("and", autocorrection_for("amd", "and"));
    assertNull(autocorrection_for("and", "and"));
  }
}
