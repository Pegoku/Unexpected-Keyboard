package juloo.keyboard2.suggestions;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Sorted UTF-8 rows of predictions or accent choices. Keep just the line offsets in
    memory alongside the file and decode only matching rows. */
public final class Phrases
{
  private final byte[] data;
  private final int[] offsets;

  public Phrases(byte[] bytes)
  {
    data = bytes;
    int rows = 0;
    for (byte b : bytes)
      if (b == '\n')
        rows++;
    offsets = new int[rows + 1];
    int row = 0;
    for (int i = 0; i < bytes.length; i++)
      if (bytes[i] == '\n')
        offsets[++row] = i + 1;
  }

  /** Words are newest first. Keep the lowest cost for shared predictions. */
  Map<String, Integer> predictions(String[] words, int length)
  {
    Map<String, Integer> result = new LinkedHashMap<>();
    String context = words[0].toLowerCase(Locale.ROOT);
    for (int i = 1; i < Math.min(length, 3); i++)
    {
      context = words[i].toLowerCase(Locale.ROOT) + " " + context;
      String row = lookup(context);
      if (row == null)
        continue;
      for (String entry : row.split("\t"))
      {
        int sep = entry.lastIndexOf(' ');
        String word = entry.substring(0, sep);
        // Give each additional matching word one bit of weight.
        int cost = Math.max(0, Integer.parseInt(entry.substring(sep + 1))
            - i * Bigrams.COST_UNIT);
        Integer old = result.get(word);
        if (old == null || cost < old)
          result.put(word, cost);
      }
    }
    return result;
  }

  String lookup(String context)
  {
    byte[] key = (context + "\t").getBytes(StandardCharsets.UTF_8);
    int lo = 0, hi = offsets.length - 2;
    while (lo <= hi)
    {
      int mid = (lo + hi) >>> 1;
      int start = offsets[mid];
      int i = 0;
      // The tab in the key never matches the newline at the end of a row.
      while (i < key.length && data[start + i] == key[i])
        i++;
      if (i == key.length)
        return new String(data, start + i, offsets[mid + 1] - start - i - 1,
            StandardCharsets.UTF_8);
      if ((data[start + i] & 255) < (key[i] & 255))
        lo = mid + 1;
      else
        hi = mid - 1;
    }
    return null;
  }
}
