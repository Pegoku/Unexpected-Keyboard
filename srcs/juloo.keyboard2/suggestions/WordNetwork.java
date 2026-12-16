package juloo.keyboard2.suggestions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A layered layout for the whole history. Each word has one position,
    including words shared by several branches or participating in cycles. */
public final class WordNetwork
{
  public static final class Node
  {
    public String label;
    public final List<WordPair> links = new ArrayList<>();
    public float x, y;
    int incoming;
    boolean placed;

    Node(String label) { this.label = label; }
  }

  public static final class Edge
  {
    public final Node from, to;
    public final WordPair pair;

    Edge(Node from, Node to, WordPair pair)
    {
      this.from = from;
      this.to = to;
      this.pair = pair;
    }
  }

  public final List<Node> nodes = new ArrayList<>();
  public final List<Edge> edges = new ArrayList<>();
  public float width, height;

  static Node node(Map<String, Node> index, String word, boolean pinned)
  {
    String key = TypingHistory.key(word);
    Node n = index.get(key);
    if (n == null)
      index.put(key, n = new Node(word));
    else if (pinned)
      n.label = word;
    return n;
  }

  public WordNetwork(List<WordPair> pairs)
  {
    Map<String, Node> index = new LinkedHashMap<>();
    for (WordPair pair : pairs)
    {
      Node from = node(index, pair.first, pair.pinned);
      Node to = node(index, pair.next, pair.pinned);
      edges.add(new Edge(from, to, pair));
      from.links.add(pair);
      to.incoming++;
      if (from != to)
        to.links.add(pair);
    }
    nodes.addAll(index.values());
    // Start at sources, preferring highly connected words. A cycle with
    // no source can still start at its busiest node.
    Collections.sort(nodes, (a, b) -> {
      if ((a.incoming == 0) != (b.incoming == 0))
        return a.incoming == 0 ? -1 : 1;
      return b.links.size() - a.links.size();
    });
    for (Node root : nodes)
    {
      if (root.placed)
        continue;
      if (height > 0)
        height += 0.4f;
      root.placed = true;
      List<Node> row = Collections.singletonList(root);
      while (!row.isEmpty())
      {
        width = Math.max(width, row.size());
        List<Node> next = new ArrayList<>();
        for (int i = 0; i < row.size(); i++)
        {
          Node n = row.get(i);
          n.x = i - (row.size() - 1) / 2f;
          n.y = height;
          // Traverse both ways to keep a component together. The original
          // directed edges remain intact, including back edges and loops.
          for (WordPair pair : n.links)
          {
            Node other = index.get(TypingHistory.key(pair.first));
            if (other == n)
              other = index.get(TypingHistory.key(pair.next));
            if (!other.placed)
            {
              other.placed = true;
              next.add(other);
            }
          }
        }
        height++;
        row = next;
      }
    }
  }
}
