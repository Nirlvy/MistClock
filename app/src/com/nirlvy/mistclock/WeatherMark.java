package com.nirlvy.mistclock;

import android.graphics.*;

/** Compact, monochrome shapes for the weather field. No emoji-font dependency in either process. */
final class WeatherMark {
  private WeatherMark() {}

  static String prefix(String text) {
    if (text == null || text.isEmpty() || "☁☀☂❄ϟ≋☾".indexOf(text.charAt(0)) < 0) return "";
    return text.substring(0, text.length() > 1 && text.charAt(1) == '\ufe0e' ? 2 : 1);
  }

  static void draw(Canvas c, char type, float x, float y, float width, Paint p) {
    // 24-unit symbols. Transform the shape rather than the canvas to preserve the
    // same local material shader, stroke and opacity as the adjacent temperature.
    Path q = new Path();
    switch (type) {
      case '☁':
        cloud(q, false);
        break;
      case '☂':
        cloud(q, true);
        for (int i = 0; i < 3; i++) {
          float left = 6 + i * 5;
          q.addRoundRect(left, 16, left + 2.1f, 21, 1.05f, 1.05f, Path.Direction.CW);
        }
        break;
      case '☀':
        q.addCircle(12, 12, 6.5f, Path.Direction.CW);
        for (int i = 0; i < 8; i++) {
          Path ray = new Path();
          ray.addRoundRect(10.9f, .45f, 13.1f, 4, 1.1f, 1.1f, Path.Direction.CW);
          Matrix spin = new Matrix();
          spin.setRotate(i * 45, 12, 12);
          q.addPath(ray, spin);
        }
        break;
      case '☾':
        q.addCircle(12, 12, 10, Path.Direction.CW);
        Path hole = new Path();
        hole.addCircle(16, 8, 9, Path.Direction.CW);
        q.op(hole, Path.Op.DIFFERENCE);
        break;
      case 'ϟ':
        q.moveTo(14, 1);
        q.lineTo(4, 14);
        q.lineTo(11, 14);
        q.lineTo(8, 23);
        q.lineTo(21, 9);
        q.lineTo(14, 9);
        q.lineTo(17, 1);
        q.close();
        break;
      case '❄':
        Path branch = new Path();
        branch.moveTo(12, 1);
        branch.lineTo(12, 12);
        branch.moveTo(8.5f, 4.5f);
        branch.lineTo(12, 7.5f);
        branch.lineTo(15.5f, 4.5f);
        Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(2);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        Path filled = new Path();
        pen.getFillPath(branch, filled);
        for (int i = 0; i < 6; i++) {
          Matrix turn = new Matrix();
          turn.setRotate(60 * i, 12, 12);
          q.addPath(filled, turn);
        }
        break;
      default:
        for (int i = 0; i < 3; i++) {
          float y0 = 5 + i * 5;
          q.addRoundRect(
              2 + (i % 2) * 2, y0, 20 + (i % 2) * 2, y0 + 2.6f, 1.3f, 1.3f, Path.Direction.CW);
        }
    }
    Matrix matrix = new Matrix();
    matrix.setScale(width / 24, width / 24);
    matrix.postTranslate(x - width / 2, y - width / 2);
    q.transform(matrix);
    c.drawPath(q, p);
  }

  static void cloud(Path p, boolean rain) {
    p.moveTo(6, 19.5f);
    p.cubicTo(-1, 19.5f, -1.2f, 9, 5.4f, 8.8f);
    p.cubicTo(7.5f, 1, 18, 2.2f, 18.6f, 10);
    p.cubicTo(24.7f, 10.1f, 25.3f, 19.5f, 18.5f, 19.5f);
    p.close();
    if (rain) {
      Matrix m = new Matrix();
      m.setScale(1, .81f);
      m.postTranslate(0, -1.4f);
      p.transform(m);
    }
  }
}
