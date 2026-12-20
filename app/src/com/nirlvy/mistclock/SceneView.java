package com.nirlvy.mistclock;

import static com.nirlvy.mistclock.Design.clamp;

import android.content.*;
import android.graphics.*;
import android.view.*;
import com.nirlvy.mistclock.Design.Layer;
import java.util.*;

final class SceneView extends View {
  final PreviewActivity owner;
  float scale = 1, x0, y0;
  Art art;
  float vx = Float.NaN, hy = Float.NaN;
  float sx, sy, distance, angle;
  int mode;
  private static final int WIDTH=4, HEIGHT=5;
  private float initialWidth,initialHeight,initialFit;
  boolean changed;
  LinkedHashMap<Layer, Layer> originals = new LinkedHashMap<>();

  SceneView(PreviewActivity a) {
    super(a);
    owner = a;
    setContentDescription("排版画布，拖动元素定位，拖右边或底边拉伸，拖圆点或双指缩放");
    setClickable(true);
    setLayerType(LAYER_TYPE_SOFTWARE, null);
  }

  static final int[][] COLORS = {
    {0xfffff5eb, 0xfff5dcdf, 0xffcbbdda, 0xffecbcb0},
    {0xffdfeeff, 0xffc6dcff, 0xffb6bcf0, 0xffe2daf6},
    {0xffdff9f6, 0xffd6ebdb, 0xff9bcbc3, 0xffb9d9ed},
    {0xff2a3457, 0xff49466b, 0xff786082, 0xff252740},
    {0xff181b30, 0xff263550, 0xff364f61, 0xff182035},
    {0xfffaf6f5, 0xffe5e5f3, 0xffd9d9e5, 0xffe2d3ce}
  };

  static void wall(Canvas c, float w, float h, int style) {
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    int[] t = COLORS[style % COLORS.length];
    int save = c.save();
    c.scale(w / 400, h / 212);
    p.setShader(new LinearGradient(10, 0, 315, 220, t[0], t[1], Shader.TileMode.CLAMP));
    c.drawRect(0, 0, 400, 212, p);
    for (int i = 0; i < 3; i++) {
      Path path = new Path();
      path.moveTo(-20, 205 + 42 * i);
      path.cubicTo(114 + 11 * i, 172, 98 + i * 86, 32 + i * 58, 248 + i * 47, 22 + i * 63);
      path.quadTo(343 + i * 57, 15 + i * 62, 377 + 65 * i, -50 + i * 30);
      path.lineTo(540, 226);
      path.lineTo(-20, 256);
      path.close();
      p.setShader(
          new LinearGradient(
              100,
              212,
              321,
              22,
              new int[] {t[2], i == 0 ? t[1] : t[3], i == 2 ? t[3] : t[2]},
              null,
              Shader.TileMode.CLAMP));
      p.setStyle(Paint.Style.FILL);
      p.setAlpha(i == 0 ? 115 : 155);
      c.drawPath(path, p);
      p.setShader(null);
      p.setColor(0x82ffffff);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(i == 0 ? 1.8f : 1);
      c.drawPath(path, p);
    }
    c.restoreToCount(save);
  }

  void map() {
    Design d = owner.d;
    scale = Math.max(.01f, Math.min(getWidth() / d.width, getHeight() / d.height));
    x0 = (getWidth() - d.width * scale) / 2;
    y0 = (getHeight() - d.height * scale) / 2;
  }

  float unit(float dp) {
    return owner.px(dp) / scale;
  }

  @Override
  protected void onDraw(Canvas c) {
    Design d = owner.d;
    map();
    int save = c.save();
    c.translate(x0, y0);
    c.scale(scale, scale);
    Path mask = new Path();
    mask.addRoundRect(new RectF(0, 0, d.width, d.height), unit(20), unit(20), Path.Direction.CW);
    c.clipPath(mask);
    wall(c, d.width, d.height, owner.wall);
    art = owner.art(d);
    art.background(c);
    if (!owner.clean && owner.grid > 0) {
      Paint g = new Paint();
      g.setStrokeWidth(unit(.5f));
      int line =
          new int[] {
                owner.lightPaper() ? 0xff323e69 : 0xffffffff,
                0xff323e69,
                0xffffffff,
                0xffc84912,
                0xff75fff8
              }
              [owner.gridColor];
      g.setColor(line);
      g.setAlpha(owner.gridAlpha);
      for (float x = d.width / 2 % (float) owner.grid; x < d.width; x += owner.grid)
        c.drawLine(x, 0, x, d.height, g);
      for (float y = d.height / 2 % (float) owner.grid; y < d.height; y += owner.grid)
        c.drawLine(0, y, d.width, y, g);
      g.setAlpha(Math.min(165, owner.gridAlpha * 2));
      c.drawLine(d.width / 2, 0, d.width / 2, d.height, g);
      c.drawLine(0, d.height / 2, d.width, d.height / 2, g);
    }
    art.paint(c, false);
    if (!owner.clean) {
      Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
      p.setStrokeWidth(unit(1));
      p.setColor(0xd3386fef);
      if (Float.isFinite(vx)) c.drawLine(vx, 0, vx, d.height, p);
      if (Float.isFinite(hy)) c.drawLine(0, hy, d.width, hy, p);
      for (Layer l : owner.marked()) {
        if (l.hidden) continue;
        RectF b = box(l);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(l.locked ? 0x99878787 : 0xb03669eb);
        c.drawRoundRect(b, unit(6), unit(6), p);
        if (l == owner.selected() && !l.locked) {
          p.setStyle(Paint.Style.FILL);
          if (stretchable(l,b)) {
            grip(c,p,b.right,b.centerY(),3,11);
            grip(c,p,b.centerX(),b.bottom,11,3);
          }
          p.setColor(Color.WHITE);
          c.drawCircle(b.right, b.bottom, unit(7), p);
          p.setColor(Ui.BLUE);
          c.drawCircle(b.right, b.bottom, unit(5), p);
        }
      }
      if (owner.measure && changed && owner.selected() != null) {
        Layer curr = owner.selected();
        String msg =
            mode == 1
                ? "X " + Math.round(curr.x) + "    Y " + Math.round(curr.y)
                : mode == WIDTH || mode == HEIGHT
                    ? "宽 " + Math.round(curr.wide*100) + "%    高 " + Math.round(curr.stretch*100) + "%"
                    : "字号 " + Math.round(curr.size) + "   " + Math.round(curr.angle) + "°";
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(Math.min(unit(11), d.height / 6));
        p.setTypeface(Typeface.DEFAULT_BOLD);
        float h = p.getTextSize(), w = p.measureText(msg);
        if (w > d.width - 2 * h) {
          p.setTextSize(h * (d.width - 2 * h) / w);
          w = p.measureText(msg);
          h = p.getTextSize();
        }
        float x = d.width / 2 - w / 2, y = curr.y > d.height / 2 ? h * 1.8f : d.height - h;
        p.setColor(0xdf17223c);
        c.drawRoundRect(x - h * .7f, y - h * 1.34f, x + w + h * .7f, y + h * .60f, h, h, p);
        p.setColor(Color.WHITE);
        c.drawText(msg, x, y, p);
      }
    }
    c.restoreToCount(save);
  }

  private void grip(Canvas c,Paint p,float x,float y,int w,int h) {
    float dx=unit(w),dy=unit(h),rim=unit(1.5f);
    p.setColor(Color.WHITE);
    c.drawRoundRect(x-dx-rim,y-dy-rim,x+dx+rim,y+dy+rim,unit(5),unit(5),p);
    p.setColor(Ui.BLUE);
    c.drawRoundRect(x-dx,y-dy,x+dx,y+dy,unit(4),unit(4),p);
  }

  private boolean stretchable(Layer l,RectF b){
    return l.angle==0 && l.group.isEmpty() && owner.multi.isEmpty()
        && b.width()>unit(40) && b.height()>unit(40);
  }

  RectF box(Layer l) {
    RectF r = art.bounds(l);
    if (l.angle != 0) {
      Matrix m = new Matrix();
      m.setRotate(l.angle, r.centerX(), r.centerY());
      m.mapRect(r);
    }
    r.inset(-unit(4), -unit(4));
    return r;
  }

  Layer hit(float x, float y) {
    Layer best = null;
    float score = Float.MAX_VALUE;
    for (int i = owner.d.layers.size() - 1; i >= 0; i--) {
      Layer l = owner.d.layers.get(i);
      if (l.hidden || !art.visible(l) && !l.uid.equals(owner.sel)) continue;
      RectF r = box(l);
      if (r.contains(x, y)) return l;
      float dist = (float) Math.hypot(x - clamp(x, r.left, r.right), y - clamp(y, r.top, r.bottom));
      if (dist <= unit(10) && dist < score) {
        score = dist;
        best = l;
      }
    }
    return best;
  }

  float guide(float v, boolean horizontal) {
    Design d = owner.d;
    float mid = (horizontal ? d.width : d.height) / 2,
        best = Float.NaN,
        tolerance = unit(owner.snapDistance);
    if (owner.snap && owner.grid > 0) best = mid + Math.round((v - mid) / owner.grid) * owner.grid;
    if (owner.guides) {
      if (Math.abs(v - mid) <= tolerance) return mid;
      tolerance *= .65f;
      for (Layer l : d.layers)
        if (!originals.containsKey(l) && art.visible(l)) {
          float val = horizontal ? l.x : l.y;
          if (Math.abs(v - val) < tolerance) {
            best = val;
            tolerance = Math.abs(v - val);
          }
        }
    }
    return best;
  }

  private void startMove() {
    if (!changed) {
      changed = true;
      owner.before();
      if (art.fixPositions()) originals.replaceAll((k, v) -> k.copy());
    }
  }

  private void endMove() {
    mode = 0;
    originals.clear();
    vx = hy = Float.NaN;
    getParent().requestDisallowInterceptTouchEvent(false);
    if (changed) {
      changed = false;
      owner.finishGesture();
    }
    invalidate();
  }

  @Override
  public boolean performClick() {
    super.performClick();
    return true;
  }

  @Override
  public boolean onTouchEvent(MotionEvent e) {
    map();
    if (owner.clean) {
      if (e.getActionMasked() == MotionEvent.ACTION_UP) owner.preview();
      return true;
    }
    int act = e.getActionMasked();
    float x = (e.getX() - x0) / scale, y = (e.getY() - y0) / scale;
    Layer l = owner.selected();
    if (act == MotionEvent.ACTION_DOWN) {
      art = owner.art(owner.d);
      changed = false;
      sx = x;
      sy = y;
      mode = 0;
      originals.clear();
      int handle = 0;
      if (l != null && !l.locked && !l.hidden) {
        RectF r = box(l);
        if(Math.hypot(x-r.right,y-r.bottom)<unit(15))handle=2;
        else if(stretchable(l,r)){
          if(Math.hypot(x-r.right,y-r.centerY())<unit(16)) handle=WIDTH;
          else if(Math.hypot(x-r.centerX(),y-r.bottom)<unit(16)) handle=HEIGHT;
          RectF bounds=art.bounds(l);
          initialWidth=bounds.width();
          initialHeight=bounds.height();
          initialFit=art.scale(l);
        }
      }
      Layer touched = handle != 0 ? l : hit(x, y);
      if (touched == null) {
        performClick();
        return true;
      }
      owner.select(touched, true);
      l = touched;
      if (l.locked) {
        owner.openLayer();
        owner.toast("位置已锁定，可在图层菜单解锁");
        return true;
      }
      getParent().requestDisallowInterceptTouchEvent(true);
      for (Layer a : owner.marked()) if (!a.locked) originals.put(a, a.copy());
      mode = handle != 0 ? handle : 1;
      distance =
          Math.max(
              10, (float) Math.hypot(x - art.bounds(l).centerX(), y - art.bounds(l).centerY()));
      invalidate();
      return true;
    }
    if (mode == 0 || l == null || !originals.containsKey(l)) return true;
    Layer old = originals.get(l);
    if (act == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() == 2) {
      mode = 3;
      distance = Math.max(1, spacing(e));
      angle = rotation(e);
      originals.replaceAll((k, v) -> k.copy());
      return true;
    }
    if (act == MotionEvent.ACTION_MOVE) {
      float dx = x - sx, dy = y - sy;
      if (mode != 3 && !changed && Math.hypot(dx, dy) < unit(2.5f)) return true;
      startMove();
      old = originals.get(l);
      if (mode == 1) {
        float lastX = vx, lastY = hy;
        vx = Math.abs(dx) < unit(2) ? Float.NaN : guide(old.x + dx, true);
        hy = Math.abs(dy) < unit(2) ? Float.NaN : guide(old.y + dy, false);
        if (owner.snapBuzz
            && ((Float.isFinite(vx) && vx != lastX) || (Float.isFinite(hy) && hy != lastY)))
          performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (Float.isFinite(vx)) dx = vx - old.x;
        else if (Math.abs(dx) < unit(2)) dx = 0;
        if (Float.isFinite(hy)) dy = hy - old.y;
        else if (Math.abs(dy) < unit(2)) dy = 0;
        for (Layer o : originals.values()) {
          dx = clamp(dx, -o.x, owner.d.width - o.x);
          dy = clamp(dy, -o.y, owner.d.height - o.y);
        }
        for (Layer a : originals.keySet()) {
          Layer o = originals.get(a);
          a.x = o.x + dx;
          a.y = o.y + dy;
        }
      } else if (mode==WIDTH || mode==HEIGHT) {
        // Resize about the centre. Move the cap with the width so the height stays put.
        if(mode==WIDTH) {
          float room=2*Math.min(old.x,owner.d.width-old.x)-unit(10);
          float ratio=clamp((initialWidth+2*dx)/initialWidth,.2f/old.wide,
              Math.min(4/old.wide,Math.max(1,room/initialWidth)));
          l.wide=old.wide*ratio;
          if(old.maxWidth>0)l.maxWidth=Math.min(owner.d.width,
              initialFit<1 ? old.maxWidth*ratio : Math.max(old.maxWidth,initialWidth*ratio));
        } else {
          float room=2*Math.min(old.y,owner.d.height-old.y)-unit(10);
          l.stretch=clamp(old.stretch*(initialHeight+2*dy)/initialHeight,.2f,
              Math.min(4,old.stretch*Math.max(1,room/initialHeight)));
        }
      } else {
        if (mode == 3 && e.getPointerCount() < 2) return true;
        float ratio =
            clamp(
                (mode == 3 ? spacing(e) : (float) Math.hypot(x - l.x, y - l.y)) / distance, .2f, 5);
        float turn = mode == 3 ? rotation(e) - angle : 0;
        if (Math.abs(turn) < 4) turn = 0;
        double rad = Math.toRadians(turn);
        for (Layer a : originals.keySet()) {
          Layer o = originals.get(a);
          a.size = clamp(o.size * ratio, 5, 300);
          if (o.maxWidth > 0) a.maxWidth = Math.min(owner.d.width, o.maxWidth * ratio);
          a.angle = (o.angle + turn) % 360;
          a.x =
              clamp(
                  old.x
                      + ratio
                          * (float) ((o.x - old.x) * Math.cos(rad) - (o.y - old.y) * Math.sin(rad)),
                  0,
                  owner.d.width);
          a.y =
              clamp(
                  old.y
                      + ratio
                          * (float) ((o.x - old.x) * Math.sin(rad) + (o.y - old.y) * Math.cos(rad)),
                  0,
                  owner.d.height);
        }
      }
      invalidate();
    } else if (act == MotionEvent.ACTION_UP
        || act == MotionEvent.ACTION_CANCEL
        || act == MotionEvent.ACTION_POINTER_UP) {
      boolean tap = !changed && act == MotionEvent.ACTION_UP;
      endMove();
      if (tap) {
        performClick();
        owner.openLayer();
      }
    }
    return true;
  }

  float spacing(MotionEvent e) {
    return (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
  }

  float rotation(MotionEvent e) {
    return (float) Math.toDegrees(Math.atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0)));
  }
}
