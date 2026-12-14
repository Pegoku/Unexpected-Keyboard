package juloo.keyboard2.suggestions;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhrasesTest
{
  @Test
  public void longer_context()
  {
    Phrases model = new Phrases(("i want to\tsee 14\ttalk 14\n"
        + "want to\tsee 15\tgo 16\n"
        + "és una\tcosa 13\n").getBytes(StandardCharsets.UTF_8));
    String[] words = {"to", "want", "I"};
    Map<String, Integer> predictions = model.predictions(words, 3);
    assertEquals(3, predictions.size());
    assertEquals(Integer.valueOf(6), predictions.get("see"));
    assertEquals(Integer.valueOf(12), predictions.get("go"));
    assertFalse(model.predictions(words, 2).containsKey("talk"));
    assertTrue(model.predictions(words, 1).isEmpty());
    assertTrue(model.predictions(new String[]{"una", "És"}, 2).containsKey("cosa"));
    assertTrue(model.predictions(new String[]{"to", "unknown"}, 2).isEmpty());
  }

  @Test
  public void bundled_models() throws Exception
  {
    for (String lang : new String[]{"ca", "es", "en"})
    {
      byte[] data = Files.readAllBytes(Paths.get("assets", lang + ".phrases"));
      Phrases model = new Phrases(data);
      for (String line : new String(data, StandardCharsets.UTF_8).split("\n"))
      {
        String[] fields = line.split("\t");
        String[] words = fields[0].split(" ");
        int last = words.length - 1;
        String first = words[0];
        words[0] = words[last];
        words[last] = first;
        Map<String, Integer> predictions = model.predictions(words, words.length);
        for (int i = 1; i < fields.length; i++)
          assertTrue(line, predictions.containsKey(fields[i].split(" ")[0]));
      }
    }
  }
}
