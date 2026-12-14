package juloo.keyboard2;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import org.junit.Test;
import static org.junit.Assert.*;

public class EditorConfigTest
{
  @Test
  public void private_input()
  {
    int text = InputType.TYPE_CLASS_TEXT;
    assertTrue(EditorConfig.can_learn(text, 0));
    assertTrue(EditorConfig.can_learn(text | InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, 0));
    assertFalse(EditorConfig.can_learn(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING));
    assertFalse(EditorConfig.can_learn(InputType.TYPE_CLASS_NUMBER, 0));
    for (int variation : new int[]{InputType.TYPE_TEXT_VARIATION_PASSWORD,
          InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
          InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
          InputType.TYPE_TEXT_VARIATION_URI, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
          InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT})
      assertFalse(EditorConfig.can_learn(text | variation, 0));
  }
}
