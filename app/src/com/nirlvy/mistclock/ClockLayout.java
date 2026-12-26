package com.nirlvy.mistclock;

import android.graphics.RectF;
import com.nirlvy.mistclock.Design.Layer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Operations that change editable geometry. Export never silently resizes a saved design. */
final class ClockLayout {
  private ClockLayout() {}

  private static float scale(float width, float height) {
    return Math.min(width / 400f, height / 212f);
  }

  static void resize(Design d, int width, int height) {
    // Relative to one reference frame, so changing aspect ratio and back cancels out.
    float k = scale(width, height) / scale(d.width, d.height);
    float sx = width / d.width, sy = height / d.height;
    for (Layer l : d.layers) {
      if ("right".equals(l.anchor)) l.x += width - d.width;
      else if (!"left".equals(l.anchor)) l.x *= sx;
      if ("bottom".equals(l.anchor)) l.y += height - d.height;
      else if (!"top".equals(l.anchor)) l.y *= sy;
      l.x = Design.clamp(l.x, 0, width);
      l.y = Design.clamp(l.y, 0, height);
      l.size = Design.clamp(l.size * k, 5, 300);
      l.spacing = Design.clamp(l.spacing * k, -20, 80);
      l.maxWidth = Math.min(width, l.maxWidth * sx);
    }
    d.width = width;
    d.height = height;
  }

  static void fitGlass(Design design, Art art, List<Layer> changed) {
    ThemeWriter.Frame frame = new ThemeWriter.Frame(design);
    for (Layer l : changed) {
      if (l.angle != 0) continue;
      RectF bounds = art.bounds(l);
      float y = frame.y + l.y * frame.sy;
      float room = Math.min(Math.min(l.y, design.height - l.y),
          Math.min(y, ThemeWriter.H - y) / frame.sy);
      for (Layer neighbor : design.layers) {
        if (neighbor == l || neighbor.hidden || neighbor.alpha < .01f
            || !Design.clock(neighbor.type) || neighbor.y == l.y) continue;
        RectF other = art.bounds(neighbor);
        if (bounds.right <= other.left || bounds.left >= other.right) continue;
        float distance = Math.abs(l.y - neighbor.y);
        float spare = changed.contains(neighbor) ? distance / 2 : distance - other.height() / 2;
        if (spare > 0) room = Math.min(room, spare);
      }
      // Account for the soft rim and leave a gap between stacked rows.
      float max = (room - 3f) * 2 * l.stretch / Math.max(1f, bounds.height());
      l.stretch = Math.min(l.stretch, Math.max(.2f, (float)Math.floor(100f * max) / 100f));
    }
  }

  private static final Pattern CLOCK =
      Pattern.compile("(HH|H|hh|h)([:. \\n])mm(:ss)?( a)?");

  private static Layer part(Layer original, String type, String format) {
    Layer l = original.copy();
    l.uid = Design.uuid();
    l.label = "";
    l.group = "";
    l.type = type;
    l.format = format;
    return l;
  }

  private static void place(Design d, Layer part, RectF box, float dx, float dy) {
    double angle = Math.toRadians(part.angle);
    float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
    part.x = Design.clamp(box.centerX() + dx * cos - dy * sin, 0, d.width);
    part.y = Design.clamp(box.centerY() + dx * sin + dy * cos, 0, d.height);
  }

  /** An unsupported custom pattern stays intact instead of losing fields. */
  static List<Layer> split(Design d, Layer l, Art art, Data values) {
    String pattern = ThemeFields.dateFormat(l);
    List<Layer> parts = new ArrayList<>();
    boolean stacked = false;
    if ("time".equals(l.type)) {
      Matcher m = CLOCK.matcher(pattern);
      if (!m.matches()) return parts;
      stacked = "\n".equals(m.group(2));
      parts.add(part(l,"hour","HH".equals(m.group(1)) ? "" : m.group(1)));
      if (!stacked) parts.add(part(l,"colon",":".equals(m.group(2)) ? "" : m.group(2)));
      parts.add(part(l,"minute",""));
      if (m.group(3) != null) {
        parts.add(part(l,"colon",""));
        parts.add(part(l,"second",""));
      }
      if (m.group(4) != null) parts.add(part(l,"ampm"," a"));
      if (stacked && parts.size() != 2) return Collections.emptyList();
    } else if ("hour".equals(l.type) && pattern.equals("HH")) {
      parts.add(part(l,"h1",""));
      parts.add(part(l,"h2",""));
    } else if ("minute".equals(l.type) && pattern.equals("mm")) {
      parts.add(part(l,"m1",""));
      parts.add(part(l,"m2",""));
    } else return parts;

    RectF box = art.bounds(l);
    if (stacked) {
      float half = l.size * l.lineSpacing * l.stretch * art.scale(l) / 2;
      place(d, parts.get(0), box, 0, -half);
      place(d, parts.get(1), box, 0, half);
      return parts;
    }
    // Tabular digits have a fixed advance. Keep gaps between parts out of their width caps.
    DigitLayout row = art.digitLayout(l);
    if (row != null) {
      float scale = l.wide * art.scale(l);
      float cursor = -row.width / 2;
      for (Layer item : parts) {
        String text = values.text(item);
        float width = "colon".equals(item.type) ? art.advance(l, text)
            : row.digitWidth * text.length() + l.spacing * (text.length() - 1);
        place(d, item, box, (cursor + width / 2) * scale, 0);
        item.maxWidth = Math.min(d.width, Math.max(1, width) * scale);
        cursor += width + l.spacing;
      }
      return parts;
    }
    float[] widths = new float[parts.size()];
    float sum = 0;
    for (int i=0; i<parts.size(); i++) {
      String text = values.text(parts.get(i));
      widths[i] = Math.max(1, art.advance(l, text));
      sum += widths[i];
    }
    float cursor = box.left;
    for (int i=0; i<parts.size(); i++) {
      Layer item = parts.get(i);
      float width = box.width() * widths[i] / sum;
      place(d, item, box, cursor + width / 2 - box.centerX(), 0);
      item.maxWidth = Math.min(d.width, width);
      cursor += width;
    }
    return parts;
  }
}
