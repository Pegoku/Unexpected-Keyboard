package juloo.keyboard2.suggestions;

/** A snapshot of a directed link in the personal typing history. */
public final class WordPair
{
  public final String first, next;
  public final int count;
  public final boolean pinned;

  WordPair(String first, String next, int count, boolean pinned)
  {
    this.first = first;
    this.next = next;
    this.count = count;
    this.pinned = pinned;
  }
}
