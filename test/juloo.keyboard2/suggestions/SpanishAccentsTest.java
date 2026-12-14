package juloo.keyboard2.suggestions;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.Test;
import static org.junit.Assert.*;

public class SpanishAccentsTest
{
  final byte[] data = Files.readAllBytes(Paths.get("assets", "es.accents"));
  final Phrases accents = new Phrases(data);

  public SpanishAccentsTest() throws Exception {}

  @Test
  public void shipping()
  {
    Suggestions s = new Suggestions(null, null);
    // Spanish backoff scores after "si pagas el", including match penalties.
    s.add_candidate_with_cost("envió", 58 + 5 + Suggestions.PENALTY_DIACRITICS);
    s.add_candidate_with_cost("envíos", 76 + 5 + Suggestions.PENALTY_PREFIX);
    s.add_accent_choice(accents, "El", "envio", 0);
    assertEquals(3, s.select_best_candidates());
    assertEquals("envío", s.suggestions[0]);
    assertEquals("envió", s.suggestions[1]);
  }

  @Test
  public void context_and_typed_spelling()
  {
    Suggestions s = new Suggestions(null, null);
    s.add_accent_choice(accents, "ella", "envio", 0);
    s.add_accent_choice(accents, "el", "envió", 0);
    s.add_accent_choice(accents, "el", "envi", 0);
    s.add_accent_choice(accents, "te", "envio", 0);
    assertEquals(1, s.select_best_candidates());
    assertEquals("envió", s.suggestions[0]);
    assertTrue(accents.lookup("el calculo").startsWith("cálculo "));
    assertTrue(accents.lookup("después trabajo").startsWith("trabajó "));
  }

  @Test
  public void respect_stronger_candidates_and_language_bias()
  {
    Suggestions s = new Suggestions(null, null);
    s.add_candidate_with_cost("envió", 71);
    s.add_accent_choice(accents, "el", "envio", 1);
    s.select_best_candidates();
    assertEquals("envió", s.suggestions[0]);
    s.add_candidate_with_cost("envio", 0);
    s.add_accent_choice(accents, "el", "envio", 0);
    s.select_best_candidates();
    assertEquals("envio", s.suggestions[0]);
  }

  @Test
  public void bundled_table()
  {
    for (String line : new String(data, StandardCharsets.UTF_8).split("\n"))
    {
      String[] fields = line.split("\t");
      assertEquals(line, fields[1], accents.lookup(fields[0]));
      String[] choice = fields[1].split(" ");
      assertEquals(line, Suggestions.normalize(fields[0].split(" ")[1]),
          Suggestions.normalize(choice[0]));
      int cost = Integer.parseInt(choice[1]);
      assertTrue(line, cost >= 0 && cost <= Bigrams.MAX_COST);
    }
  }
}
