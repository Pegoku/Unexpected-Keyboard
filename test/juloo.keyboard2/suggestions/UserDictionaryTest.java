package juloo.keyboard2.suggestions;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class UserDictionaryTest
{
  public UserDictionaryTest() {}

  static final class MemStorage implements UserDictionary.Storage
  {
    String data = "";
    public String load() { return data; }
    public void save(String s) { data = s; }
  }

  @Test
  public void typed_unknown()
  {
    MemStorage st = new MemStorage();
    UserDictionary d = new UserDictionary(st);
    d.typed_unknown("Xupixat");
    assertEquals("", st.data);
    d.typed_unknown("xupixat");
    assertEquals("xupixat", new UserDictionary(st).find("xupixat"));
    d.remove("xupixat");
    d.typed_unknown("xupixat");
    assertNull(d.find("xupixat"));
    for (String invalid : new String[]{"", "x", "a7b", "123", "'hi", "hi'",
          "a b", "a@b", "z".repeat(33)})
    {
      d.typed_unknown(invalid);
      d.typed_unknown(invalid);
    }
    assertTrue(d.words().isEmpty());
    assertTrue(UserDictionary.learnable("l'avi"));
    assertTrue(UserDictionary.learnable("col·legi"));
  }

  @Test
  public void learns_after_threshold()
  {
    UserDictionary d = new UserDictionary(new MemStorage());
    assertFalse(d.rejected("lvd", null));
    assertNull(d.find("lvd"));
    assertTrue(d.rejected("lvd", null));
    assertEquals("lvd", d.find("lvd"));
    assertEquals("lvd", d.find("LVD"));
    assertFalse(d.rejected("lvd", null)); // Already learned
  }

  @Test
  public void capitalization()
  {
    UserDictionary d = new UserDictionary(new MemStorage());
    d.rejected("Lvd", null);
    d.rejected("lvd", null);
    assertEquals(Arrays.asList("lvd"), d.words());
    d.add("LED");
    d.add("iPhone");
    assertEquals("LED", d.find("led"));
    assertEquals("iPhone", d.find("iphone"));
    d.add("two words");
    d.add("  ");
    assertEquals(Arrays.asList("iPhone", "LED", "lvd"), d.words());
  }

  @Test
  public void completions()
  {
    UserDictionary d = new UserDictionary(new MemStorage());
    d.add("lvd");
    d.add("lvds");
    d.add("lvdsx");
    d.add("other");
    assertEquals(Arrays.asList("lvd", "lvds"), d.completions("lv", 2));
    assertEquals(Arrays.asList("lvds", "lvdsx"), d.completions("lvd", 5));
    assertTrue(d.completions("x", 5).isEmpty());
  }

  @Test
  public void persists()
  {
    MemStorage st = new MemStorage();
    UserDictionary d = new UserDictionary(st);
    d.rejected("pending", null);
    d.add("learned");
    UserDictionary d2 = new UserDictionary(st);
    assertEquals(Arrays.asList("learned"), d2.words());
    assertTrue(d2.rejected("pending", null));
    d2.remove("learned");
    assertEquals(Arrays.asList("pending"),
        new UserDictionary(st).words());
  }

  @Test
  public void forgets_old_pending()
  {
    UserDictionary d = new UserDictionary(new MemStorage());
    d.add("kept");
    for (int i = 0; i < UserDictionary.MAX_PENDING + 10; i++)
      d.rejected("w" + i, null);
    assertEquals(UserDictionary.MAX_PENDING + 1, d._counts.size());
    assertFalse(d._counts.containsKey("w0"));
    assertEquals(Arrays.asList("kept"), d.words());
  }

  @Test
  public void contexts()
  {
    MemStorage st = new MemStorage();
    UserDictionary d = new UserDictionary(st);
    d.rejected("lvd", "the");
    d.rejected("lvd", "an");
    assertTrue(d.rejected_after("lvd", "The"));
    assertTrue(d.rejected_after("lvd", "an"));
    assertFalse(d.rejected_after("lvd", "on"));
    assertFalse(d.rejected_after("lvd", null));
    // Rejecting a learned word in a new context remembers the context.
    assertFalse(d.rejected("LVD", "on"));
    UserDictionary d2 = new UserDictionary(st);
    assertTrue(d2.rejected_after("lvd", "on"));
    assertTrue(d2.rejected_after("lvd", "the"));
  }
}
