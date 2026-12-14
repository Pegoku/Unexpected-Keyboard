package juloo.keyboard2.suggestions;

import java.util.Locale;
import juloo.cdict.Cdict;

/** Penalties in bits. Each word votes for the dictionaries where it's
    common, so "no" can vote for several languages and a rare homograph
    doesn't cancel a vote. Regional variants can win together. */
final class LanguageBias
{
  static int[] penalties(String[] words, Bigrams[] bgs, Cdict[] dicts)
  {
    int[] votes = new int[bgs.length];
    if (bgs.length < 2)
      return votes;
    int[] costs = new int[bgs.length];
    int best = 0;
    for (String word : words)
    {
      // Single letters can be articles, conjunctions or initials.
      if (word.length() == 1)
        continue;
      String lower = word.toLowerCase(Locale.ROOT);
      int min = Bigrams.MAX_COST;
      for (int d = 0; d < bgs.length; d++)
      {
        Bigrams bg = bgs[d];
        if (bg != null)
        {
          costs[d] = bg.unigram_cost(bg.find(lower));
          if (!lower.equals(word))
            costs[d] = Math.min(costs[d], bg.unigram_cost(bg.find(word)));
          min = Math.min(min, costs[d]);
        }
        else
          // Plain dictionaries don't have comparable probabilities.
          costs[d] = dicts[d].find(Suggestions.apply_substitutions(lower)).found
            ? 0 : Bigrams.MAX_COST;
      }
      for (int d = 0; d < bgs.length; d++)
        if (costs[d] < Bigrams.MAX_COST && costs[d] <= min + 3 * Bigrams.COST_UNIT)
          best = Math.max(best, ++votes[d]);
    }
    // A strong word pair can still outweigh even a unanimous sentence.
    for (int d = 0; d < votes.length; d++)
      votes[d] = Math.min(5, 2 * (best - votes[d]));
    return votes;
  }
}
