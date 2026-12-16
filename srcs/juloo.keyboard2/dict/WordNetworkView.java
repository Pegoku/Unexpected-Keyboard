package juloo.keyboard2.dict;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import java.util.List;
import java.util.Locale;
import juloo.keyboard2.suggestions.WordNetwork;
import juloo.keyboard2.suggestions.WordNetwork.Node;
import juloo.keyboard2.suggestions.WordPair;

/** Pan and zoom in density-independent graph coordinates. */
public final class WordNetworkView extends View
{
  interface Listener { void open(Node node); }
  Listener onWord;
  static final float DX = 120, DY = 94, W = 50, H = 21;
  final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  final Path path = new Path();
  final RectF rect = new RectF();
  final GestureDetector gestures;
  final ScaleGestureDetector pinch;
  WordNetwork graph;
  List<WordPair> pairs;
  Node focus;
  float zoom, left, top;

  public WordNetworkView(Context context, AttributeSet attrs)
  {
    super(context, attrs);
    paint.setTextAlign(Paint.Align.CENTER);
    paint.setStrokeCap(Paint.Cap.ROUND);
    gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener()
    {
      @Override public boolean onDown(MotionEvent e) { return true; }

      @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy)
      {
        if (!pinch.isInProgress())
        {
          left -= dx;
          top -= dy;
          constrain();
        }
        return true;
      }

      @Override public boolean onSingleTapUp(MotionEvent e)
      {
        float x = (e.getX() - left) / zoom, y = (e.getY() - top) / zoom;
        for (Node node : graph.nodes)
          if (Math.abs(x - node.x * DX) <= W && Math.abs(y - node.y * DY) <= H + 3)
          {
            onWord.open(node);
            break;
          }
        return true;
      }
    });
    pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener()
    {
      @Override public boolean onScale(ScaleGestureDetector d)
      {
        float density = getResources().getDisplayMetrics().density;
        float scale = Math.max(0.15f * density, Math.min(3 * density, zoom * d.getScaleFactor()));
        left = d.getFocusX() + (left - d.getFocusX()) * scale / zoom;
        top = d.getFocusY() + (top - d.getFocusY()) * scale / zoom;
        zoom = scale;
        constrain();
        return true;
      }
    });
  }

  @Override public boolean onTouchEvent(MotionEvent event)
  {
    if (graph == null || zoom == 0)
      return false;
    pinch.onTouchEvent(event);
    gestures.onTouchEvent(event);
    return true;
  }

  void setPairs(List<WordPair> data)
  {
    pairs = data;
    graph = null;
    focus = null;
  }

  void focusWord(String key)
  {
    if (graph == null)
      graph = new WordNetwork(pairs);
    focus = null;
    if (!key.isEmpty())
      for (Node n : graph.nodes)
      {
        String word = n.label.toLowerCase(Locale.ROOT);
        if (word.equals(key))
        {
          focus = n;
          break;
        }
        if (focus == null && word.contains(key))
          focus = n;
      }
    center();
  }

  @Override protected void onSizeChanged(int w, int h, int oldW, int oldH)
  {
    center();
  }

  void center()
  {
    if (graph == null || graph.nodes.isEmpty() || getWidth() == 0 || getHeight() == 0)
    {
      invalidate();
      return;
    }
    float density = getResources().getDisplayMetrics().density;
    float fit = Math.min(getWidth() / (graph.width * DX), getHeight() / (graph.height * DY));
    zoom = focus != null ? density : Math.max(0.68f * density, Math.min(density, fit));
    left = getWidth() / 2f - (focus == null ? 0 : focus.x * DX * zoom);
    top = focus == null ? DY * zoom / 2 : getHeight() / 2f - focus.y * DY * zoom;
    constrain();
  }

  void constrain()
  {
    float dx = (graph.width - 1) * DX * zoom / 2;
    float dy = (graph.height - 1) * DY * zoom;
    left = Math.max(getWidth() / 2f - dx, Math.min(getWidth() / 2f + dx, left));
    top = Math.max(getHeight() / 2f - dy, Math.min(getHeight() / 2f, top));
    invalidate();
  }

  @Override protected void onDraw(Canvas canvas)
  {
    if (graph == null || zoom == 0)
      return;
    canvas.save();
    canvas.translate(left, top);
    canvas.scale(zoom, zoom);
    float minY = -top / zoom - DY, maxY = (getHeight() - top) / zoom + DY;
    for (WordNetwork.Edge edge : graph.edges)
    {
      float y = edge.from.y * DY;
      if (y >= minY && y <= maxY)
        arrow(canvas, edge);
    }
    for (Node n : graph.nodes)
    {
      float x = n.x * DX, y = n.y * DY;
      if (y < minY || y > maxY || left + (x + W) * zoom < 0 || left + (x - W) * zoom > getWidth())
        continue;
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(n == focus ? 0xff804318 : n.links.size() > 1 ? 0xff285583 : 0xff126759);
      rect.set(x - W, y - H, x + W, y + H);
      canvas.drawRoundRect(rect, 16, 16, paint);
      paint.setColor(0xffffffff);
      paint.setTextSize(16);
      paint.setTextSize(Math.max(11, Math.min(16, 16 * (2 * W - 12) / paint.measureText(n.label))));
      String label = TextUtils.ellipsize(n.label, paint, 2 * W - 12, TextUtils.TruncateAt.END).toString();
      canvas.drawText(label, x, y - (paint.ascent() + paint.descent()) / 2, paint);
    }
    canvas.restore();
  }

  void arrow(Canvas canvas, WordNetwork.Edge edge)
  {
    float x = edge.from.x * DX, y = edge.from.y * DY;
    float u = edge.to.x * DX, v = edge.to.y * DY;
    paint.setColor(edge.pair.pinned ? 0xffc67833 : 0xff599e99);
    paint.setStrokeWidth(2 + Math.min(3, edge.pair.count / 4f));
    paint.setStyle(Paint.Style.STROKE);
    path.reset();
    // Opposite directions use different tracks. Same-row links arch
    // above or below the row, including a word that follows itself.
    float dir = y == v ? (u >= x ? -1 : 1) : Math.signum(v - y);
    float sx = x + dir * 12, ex = u + dir * 12;
    float sy = y + dir * H, ey = v - dir * (H + 3);
    float bend = (sy + ey) / 2;
    if (y == v)
    {
      sx = x - dir * 18;
      ex = u + dir * 18;
      ey = v + dir * (H + 3);
      bend = y + dir * 52;
      dir = -dir;
    }
    path.moveTo(sx, sy);
    path.cubicTo(sx, bend, ex, bend, ex, ey);
    path.moveTo(ex - 5, ey - dir * 6);
    path.lineTo(ex, ey);
    path.lineTo(ex + 5, ey - dir * 6);
    canvas.drawPath(path, paint);
  }
}
