package juloo.keyboard2.dict;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RadioGroup;
import android.widget.SearchView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import juloo.keyboard2.R;
import juloo.keyboard2.suggestions.UserDictionary;
import juloo.keyboard2.suggestions.WordNetwork;
import juloo.keyboard2.suggestions.WordPair;

public final class CombinationsActivity extends Activity
{
  UserDictionary dictionary;
  SearchView search;
  ListView map;
  WordNetworkView network;
  TextView help;
  List<WordPair> pairs;
  final List<List<WordPair>> groups = new ArrayList<>();
  final PairAdapter adapter = new PairAdapter();

  @Override
  public void onCreate(Bundle state)
  {
    super.onCreate(state);
    setContentView(R.layout.combinations_activity);
    dictionary = UserDictionary.instance(this);
    map = findViewById(R.id.pairs);
    help = findViewById(R.id.pairs_help);
    search = findViewById(R.id.search_pairs);
    map.setAdapter(adapter);
    network = findViewById(R.id.network);
    network.onWord = this::connections;
    RadioGroup mode = findViewById(R.id.display_mode);
    mode.setOnCheckedChangeListener((group, id) -> {
      boolean show = id == R.id.show_network;
      map.setVisibility(show ? View.GONE : View.VISIBLE);
      network.setVisibility(show ? View.VISIBLE : View.GONE);
      search.clearFocus();
      filter(search.getQuery().toString());
    });
    findViewById(R.id.pin_pair).setOnClickListener(v -> pin(search.getQuery().toString(), ""));
    reload();
    search.setOnQueryTextListener(new SearchView.OnQueryTextListener()
    {
      public boolean onQueryTextChange(String query) { filter(query); return true; }
      public boolean onQueryTextSubmit(String query) { search.clearFocus(); return true; }
    });
  }

  void reload()
  {
    pairs = dictionary.pairs();
    Collections.sort(pairs, (a, b) ->
    {
      int order = a.first.compareToIgnoreCase(b.first);
      if (order != 0)
        return order;
      return a.pinned == b.pinned ? b.count - a.count : a.pinned ? -1 : 1;
    });
    network.setPairs(pairs);
    filter(search.getQuery().toString());
  }

  void filter(String query)
  {
    groups.clear();
    String key = query.trim().toLowerCase(Locale.ROOT);
    List<WordPair> group = null;
    for (WordPair pair : pairs)
    {
      if (!pair.first.toLowerCase(Locale.ROOT).contains(key)
          && !pair.next.toLowerCase(Locale.ROOT).contains(key))
        continue;
      // Repeat the source on long branches so it stays visible while scrolling.
      if (group == null || group.size() == 5 || !group.get(0).first.equals(pair.first))
      {
        group = new ArrayList<>();
        groups.add(group);
      }
      group.add(pair);
    }
    boolean show = network.getVisibility() == View.VISIBLE;
    if (show)
      network.focusWord(key);
    help.setText(pairs.isEmpty() ? R.string.pairs_empty :
        groups.isEmpty() ? R.string.pairs_missing : show ? R.string.network_help : R.string.pairs_help);
    adapter.notifyDataSetChanged();
    map.setSelection(0);
  }

  void connections(WordNetwork.Node node)
  {
    String[] choices = new String[node.links.size()];
    for (int i = 0; i < choices.length; i++)
    {
      WordPair pair = node.links.get(i);
      choices[i] = pair.first + " → " + pair.next
          + (pair.count > 0 ? "  ×" + pair.count : "")
          + (pair.pinned ? "  · " + getString(R.string.pinned) : "");
    }
    new AlertDialog.Builder(this)
      .setTitle(node.label)
      .setItems(choices, (d, i) -> manage(node.links.get(i)))
      .setNegativeButton(android.R.string.cancel, null)
      .show();
  }

  void manage(WordPair pair)
  {
    new AlertDialog.Builder(this)
      .setTitle(pair.first + " → " + pair.next)
      .setNegativeButton(android.R.string.cancel, null)
      .setNeutralButton(R.string.forget_pair, (d, i) -> {
        dictionary.forget_pair(pair);
        reload();
      })
      .setPositiveButton(R.string.pin_pair, (d, i) -> pin(pair.first, pair.next))
      .show();
  }

  EditText field(int hint, String value)
  {
    EditText input = new EditText(this);
    input.setSingleLine();
    input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
    input.setInputType(EditorInfo.TYPE_CLASS_TEXT | EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    input.setHint(hint);
    input.setText(value);
    return input;
  }

  void pin(String first, String next)
  {
    LinearLayout form = new LinearLayout(this);
    form.setOrientation(LinearLayout.VERTICAL);
    form.setPadding(dp(20), 0, dp(20), 0);
    EditText from = field(R.string.first_word, first);
    EditText to = field(R.string.next_word, next);
    form.addView(from);
    form.addView(to);
    AlertDialog dialog = new AlertDialog.Builder(this)
      .setTitle(R.string.pin_pair)
      .setMessage(R.string.pin_help)
      .setView(form)
      .setNegativeButton(android.R.string.cancel, null)
      .setPositiveButton(android.R.string.ok, null)
      .show();
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      String word = from.getText().toString().trim();
      if (!dictionary.pin_pair(word, to.getText().toString().trim()))
      {
        to.setError(getString(R.string.invalid_pair));
        return;
      }
      dialog.dismiss();
      search.setQuery(word, false);
      search.clearFocus();
      reload();
    });
  }

  int dp(int value)
  {
    return Math.round(value * getResources().getDisplayMetrics().density);
  }

  final class PairAdapter extends BaseAdapter
  {
    public int getCount() { return groups.size(); }
    public List<WordPair> getItem(int i) { return groups.get(i); }
    public long getItemId(int i) { return i; }
    public boolean isEnabled(int i) { return false; }

    public View getView(int i, View recycled, ViewGroup parent)
    {
      Branch branch = recycled == null ? new Branch() : (Branch)recycled;
      branch.bind(getItem(i));
      return branch;
    }
  }

  /** Real text controls keep the nodes accessible and let long words wrap. */
  final class Branch extends LinearLayout
  {
    final TextView source;
    final LinearLayout targets;
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();

    Branch()
    {
      super(CombinationsActivity.this);
      setLayoutDirection(LAYOUT_DIRECTION_LTR);
      setGravity(Gravity.CENTER_VERTICAL);
      setPadding(dp(4), dp(6), dp(4), dp(6));
      source = node(0xff285583);
      addView(source, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 4));
      targets = new LinearLayout(getContext());
      targets.setOrientation(VERTICAL);
      LayoutParams params = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 5);
      params.leftMargin = dp(52);
      addView(targets, params);
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeCap(Paint.Cap.ROUND);
    }

    TextView node(int color)
    {
      TextView view = new TextView(getContext());
      view.setGravity(Gravity.CENTER);
      view.setTextSize(16);
      view.setTextColor(0xffffffff);
      view.setMinHeight(dp(48));
      view.setPadding(dp(8), dp(6), dp(8), dp(6));
      GradientDrawable shape = new GradientDrawable();
      shape.setCornerRadius(dp(18));
      shape.setColor(color);
      view.setBackground(new android.graphics.drawable.RippleDrawable(
          android.content.res.ColorStateList.valueOf(0x55ffffff), shape, null));
      return view;
    }

    void bind(List<WordPair> links)
    {
      String first = links.get(0).first;
      source.setText(first);
      source.setOnClickListener(v -> search.setQuery(first, true));
      targets.removeAllViews();
      for (WordPair pair : links)
      {
        TextView next = node(pair.pinned ? 0xff804318 : 0xff126759);
        String count = pair.count == 0 ? "" : "  ×" + pair.count;
        next.setText(pair.next + count + (pair.pinned ? "\n" + getString(R.string.pinned) : ""));
        next.setTag(pair);
        next.setOnClickListener(v -> manage(pair));
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = params.bottomMargin = dp(4);
        targets.addView(next, params);
      }
    }

    @Override
    protected void dispatchDraw(Canvas canvas)
    {
      float x = source.getRight(), y = source.getTop() + source.getHeight() / 2f;
      float end = targets.getLeft(), mid = (x + end) / 2;
      for (int i = 0; i < targets.getChildCount(); i++)
      {
        View target = targets.getChildAt(i);
        WordPair pair = (WordPair)target.getTag();
        float cy = targets.getTop() + target.getTop() + target.getHeight() / 2f;
        paint.setColor(pair.pinned ? 0xffc67833 : 0xff599e99);
        paint.setStrokeWidth(dp(2) + dp(3) * Math.min(1f, pair.count / 12f));
        path.reset();
        path.moveTo(x, y);
        path.cubicTo(mid, y, mid, cy, end - dp(4), cy);
        path.moveTo(end - dp(9), cy - dp(5));
        path.lineTo(end - dp(3), cy);
        path.lineTo(end - dp(9), cy + dp(5));
        canvas.drawPath(path, paint);
      }
      super.dispatchDraw(canvas);
    }
  }
}
