package juloo.keyboard2.suggestions;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import org.junit.Test;
import static org.junit.Assert.*;

public class WordNetworkTest
{
  @Test public void shared_nodes_and_cycles()
  {
    WordNetwork graph = new WordNetwork(Arrays.asList(
      new WordPair("good", "morning", 5, false),
      new WordPair("Morning", "coffee", 3, false),
      new WordPair("coffee", "morning", 2, false),
      new WordPair("morning", "morning", 4, false),
      new WordPair("early", "morning", 3, false),
      new WordPair("Pere", "Gomila", 0, true)));
    assertEquals(6, graph.nodes.size());
    assertEquals(6, graph.edges.size());
    WordNetwork.Node shared = graph.edges.get(0).to;
    assertSame(shared, graph.edges.get(1).from);
    assertSame(shared, graph.edges.get(2).to);
    assertSame(shared, graph.edges.get(3).to);
    assertSame(shared, graph.edges.get(4).to);
    assertEquals(5, shared.links.size());
    assertTrue(graph.edges.get(5).pair.pinned);
    HashSet<String> positions = new HashSet<>();
    for (WordNetwork.Node n : graph.nodes)
      assertTrue(positions.add(n.x + "," + n.y));
  }

  @Test public void no_source()
  {
    assertTrue(new WordNetwork(Collections.emptyList()).nodes.isEmpty());
    WordNetwork graph = new WordNetwork(Arrays.asList(
      new WordPair("one", "two", 2, false),
      new WordPair("two", "one", 2, false)));
    assertEquals(2, graph.nodes.size());
    assertEquals(2, graph.height, 0);
  }
}
