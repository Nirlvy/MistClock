package com.nirlvy.mistclock;

import android.content.Context;
import android.graphics.*;
import android.text.TextUtils;
import android.util.LruCache;
import com.nirlvy.mistclock.Design.Layer;
import java.io.File;
import java.text.BreakIterator;
import java.util.IdentityHashMap;
import java.util.Locale;

/**
 * A frame of the editor or the widget. Positions are in design units; all drawing therefore scales
 * uniformly with the editor's zoom and widget size. Only the editor asks for a background. Even the
 * photo material is clipped to glyph coverage, so the finished widget never draws a wallpaper
 * panel.
 */
final class Art {
  private final Context context;
  private final Design d;
  private final Data data;
  private final boolean bright;
  private final IdentityHashMap<Layer, Run> runs = new IdentityHashMap<>();
  private final RectF paper = new RectF();
  private Bitmap photo;
  private String photoId;

  private static final LruCache<String, Typeface> fonts = new LruCache<>(48);
  private static final LruCache<String, Bitmap> images =
      new LruCache<String, Bitmap>(16 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
          return 1 + value.getAllocationByteCount() / 1024;
        }
      };
  private static final int FLAGS =
      Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.FILTER_BITMAP_FLAG;

  Art(Context c, Design design, Data values, boolean brightWallpaper) {
    context = c;
    d = design;
    data = values;
    bright = brightWallpaper;
    File path = privateFile(d.wallpaper);
    if (path != null) {
      photoId = key(path);
      photo = readImage(photoId, path);
      if (photo != null) {
        float z =
            Math.max(d.width / photo.getWidth(), d.height / photo.getHeight())
                * Math.max(1, d.photoZoom);
        float w = photo.getWidth() * z, h = photo.getHeight() * z;
        float x = clamp(d.width / 2 - d.photoX * w, d.width - w, 0);
        float y = clamp(d.height / 2 - d.photoY * h, d.height - h, 0);
        paper.set(x, y, x + w, y + h);
      }
    }
    if ("collapse".equals(d.empty)) compactPreset();
  }

  /**
   * Preserve the optical centre when a row loses its weather reading. Only move a matching original
   * composition, never a hand-placed cluster.
   */
  private void compactPreset() {
    if (d.width != 400 || d.height != 212) return;
    boolean sawWeather = false;
    for (Layer l : d.layers)
      if (Design.weather(l.type)) {
        if (l.alpha >= .01f && visible(l)) return;
        sawWeather = true;
      }
    if (!sawWeather) return;
    switch (d.family) {
      case "小米 HyperOS":
        shift(45, true, 36, 88, 166, 243);
        shift(26, true, 36, 88, 166, 243);
        break;
      case "vivo OriginOS":
        shift(276, false, 23, 58, 103);
        break;
      case "一加 OxygenOS":
        shift(165, true, 32, 83, 172);
        shift(174, true, 61, 83, 172);
        break;
      case "中兴 MyOS":
        shift(83, false, 9, 71, 122);
        break;
      case "三星 One UI":
        shift(157, true, 16, 85, 198);
        shift(176, true, 36, 84, 188);
        break;
      case "谷歌 Pixel":
        shift(287, false, 17, 70, 108);
        shift(287, false, 17, 64, 105);
        break;
      case "场景 通勤":
        for (Layer l : d.layers)
          if (!Design.weather(l.type) && l.x == 144 && !l.locked && (l.y == 79 || l.y == 155))
            run(l).cx = 200;
        break;
      default:
        break;
    }
  }

  private void shift(float axis, boolean horizontal, float delta, float... expected) {
    int matched = 0;
    for (Layer l : d.layers) {
      if (Design.weather(l.type) || (horizontal ? l.y : l.x) != axis) continue;
      if (l.locked || !visible(l)) return;
      for (float value : expected) if ((horizontal ? l.x : l.y) == value) matched++;
    }
    if (matched != expected.length) return;
    for (Layer l : d.layers) {
      if (Design.weather(l.type) || (horizontal ? l.y : l.x) != axis) continue;
      if (horizontal) run(l).cx += delta;
      else run(l).cy += delta;
    }
  }

  /** Commit the currently visible centre before the first hand adjustment. */
  boolean fixPositions() {
    if (!"collapse".equals(d.empty)) return false;
    boolean moved = false;
    for (Layer l : d.layers) {
      Run r = runs.get(l);
      if (r != null && (r.cx != l.x || r.cy != l.y)) {
        l.x = r.cx;
        l.y = r.cy;
        moved = true;
      }
    }
    if (moved) d.empty = "reserve";
    return moved;
  }

  private File privateFile(String name) {
    if (!Design.asset(name)) return null;
    File f = new File(context.getFilesDir(), name);
    return f.isFile() ? f : null;
  }

  private static String key(File f) {
    return f.getAbsolutePath() + ":" + f.length() + ":" + f.lastModified();
  }

  private static Bitmap readImage(String id, File path) {
    Bitmap b = images.get(id);
    if (b != null) return b;
    try {
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      BitmapFactory.decodeFile(path.getPath(), o);
      if (o.outWidth < 1 || o.outHeight < 1) return null;
      o.inSampleSize = 1;
      while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1920) o.inSampleSize *= 2;
      o.inJustDecodeBounds = false;
      o.inPreferredConfig = Bitmap.Config.ARGB_8888;
      b = BitmapFactory.decodeFile(path.getPath(), o);
      if (b != null) images.put(id, b);
    } catch (RuntimeException ignored) {
      // A referenced asset may have been removed since the preset was saved.
    }
    return b;
  }

  Typeface face(Layer l) {
    int weight = Math.max(1, Math.min(l.weight, 1000));
    File file = "import".equals(l.font) ? privateFile(l.fontFile) : null;
    String id = l.font + ":" + weight + ":" + l.italic + ":" + (file == null ? "" : key(file));
    Typeface face = fonts.get(id);
    if (face != null) return face;
    try {
      String family = "sans-serif";
      if ("thin".equals(l.font)) {
        family = "sans-serif-thin";
        weight = Math.min(weight, 300);
      }
      if ("black".equals(l.font)) {
        family = "sans-serif-black";
        weight = Math.max(weight, 800);
      }
      if ("mono".equals(l.font)) family = "monospace";
      if ("serif".equals(l.font)) family = "serif";
      if ("condensed".equals(l.font)) family = "sans-serif-condensed";
      if ("round".equals(l.font)) {
        face = Typeface.createFromAsset(context.getAssets(), "mist_clock.ttf");
      } else if (file != null) {
        face = new Typeface.Builder(file).setFallback("sans-serif").build();
      }
      if (face == null) face = Typeface.create(family, Typeface.NORMAL);
      face = Typeface.create(face, weight, l.italic);
    } catch (RuntimeException ignored) {
      face = Typeface.create(Typeface.DEFAULT, weight, l.italic);
    }
    fonts.put(id, face);
    return face;
  }

  static Bitmap image(
      Context c, Design d, Data data, boolean bright, int w, int h, boolean wallpaper) {
    Bitmap bmp = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
    Canvas out = new Canvas(bmp);
    out.scale(w / Math.max(1f, d.width), h / Math.max(1f, d.height));
    new Art(c, d, data, bright).paint(out, wallpaper);
    return bmp;
  }

  void background(Canvas canvas) {
    if (photo == null) return;
    int save = canvas.save();
    canvas.clipRect(0, 0, d.width, d.height);
    canvas.drawBitmap(photo, null, paper, new Paint(FLAGS));
    canvas.restoreToCount(save);
  }

  void paint(Canvas canvas, boolean wallpaper) {
    int save = canvas.save();
    canvas.clipRect(0, 0, d.width, d.height);
    if (wallpaper) background(canvas);
    for (Layer l : d.layers) layer(canvas, l);
    canvas.restoreToCount(save);
  }

  private final class Run {
    final Paint paint = new Paint(FLAGS);
    final String[] lines;
    final String mark;
    final DigitFace digits;
    final DigitLayout layout;
    float markWidth, textOffset;
    final boolean shown;
    final float step;
    float w, h, oy, fit, cx, cy;
    Shader photoTexture;

    Run(Layer l) {
      String text = data.text(l);
      shown = !TextUtils.isEmpty(text) && data.visible(l);
      // A field with no live data can still be selected on the canvas.
      if (TextUtils.isEmpty(text)) text = "00°";
      mark = ("weather".equals(l.type) || "icon".equals(l.type)) ? WeatherMark.prefix(text) : "";
      if (!mark.isEmpty()) {
        text = text.substring(mark.length()).trim();
        markWidth = l.size * .98f;
        textOffset = text.isEmpty() ? 0 : (markWidth + l.size * .20f) / 2;
      }
      lines = text.split("\n", -1);
      paint.setTypeface(face(l));
      paint.setTextSize(l.size);
      paint.setTextSkewX(l.skew);
      paint.setTextAlign(Paint.Align.CENTER);
      String pattern=ThemeWriter.digits(l);
      if(pattern!=null && (pattern.length()!=text.length() || !TallDigits.supports(text))) pattern=null;
      paint.setLetterSpacing(pattern==null ? l.spacing / Math.max(1f, l.size) : 0);
      paint.setFontFeatureSettings("tnum");
      paint.setHinting(Paint.HINTING_OFF);
      step = l.size * l.lineSpacing;
      digits=Design.clock(l.type) && TallDigits.supports(text)
          ? "matrix".equals(l.font) ? new MatrixDigits(l)
          : "tall".equals(l.font) ? new TallDigits(l) : null : null;
      layout=pattern==null ? null : new DigitLayout(l,pattern,paint,digits);
      Rect ink = new Rect();
      int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
      w = 1;
      for (int i = 0; i < lines.length; i++) {
        String s = lines[i];
        paint.getTextBounds(s, 0, s.length(), ink);
        float advance = paint.measureText(s);
        w = Math.max(w, Math.max(advance, ink.width()));
        minY = Math.min(minY, Math.round(i * step) + ink.top);
        maxY = Math.max(maxY, Math.round(i * step) + ink.bottom);
      }
      if (!mark.isEmpty()) w = lines[0].isEmpty() ? markWidth : w + textOffset * 2;
      h = Math.max(markWidth, Math.max(1, maxY - minY));
      oy = -(maxY + minY) / 2f;
      if(ThemeText.calendar(l)) {
        w=13*l.size;
        h=6*step+l.size;
        paint.getTextBounds("28",0,2,ink);
        oy=-(ink.top+ink.bottom)/2f-3*step;
      } else if (layout!=null) {
        w=layout.width;
        h=layout.height;
        oy=layout.baseline-(lines.length-1)*step/2;
      } else if(digits!=null){
        w=1;
        for(String line:lines)w=Math.max(w,digits.width(line));
        h=digits.height()+(lines.length-1)*step;
        oy=-(lines.length-1)*step/2;
      }
      float measure=ThemeText.fittingWidth(l,paint,w);
      fit = l.maxWidth > 0 ? Math.min(1, l.maxWidth / Math.max(1, measure * l.wide)) : 1;
      cx = l.x;
      cy = l.y;
    }
  }

  private Run run(Layer l) {
    Run r = runs.get(l);
    if (r == null) {
      r = new Run(l);
      runs.put(l, r);
    }
    return r;
  }

  boolean visible(Layer l) {
    return run(l).shown;
  }

  float scale(Layer l) {
    return run(l).fit;
  }

  float advance(Layer l, String digit) {
    Run r=run(l);
    if (r.digits!=null) return r.digits.width(digit);
    return r.paint.measureText(digit)+(r.layout!=null ? Math.max(0,digit.length()-1)*l.spacing : 0);
  }

  DigitLayout digitLayout(Layer l) { return run(l).layout; }

  // Draw a single clock cell with the editor's own shader, font and baseline.
  Bitmap cell(Layer l, String digit, float width, float height, int pixels, int rows) {
    return cell(l,digit,width,height,pixels,rows,false);
  }

  Bitmap cell(Layer l,String digit,float width,float height,int pixels,int rows,boolean secondary) {
    return cell(l,digit,width,height,pixels,rows,secondary,0,0);
  }

  Bitmap cell(Layer l,String digit,float width,float height,int pixels,int rows,boolean secondary,
              float x,float y) {
    Run r = run(l);
    Bitmap result = Bitmap.createBitmap(pixels, rows, Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(result);
    canvas.translate(pixels / 2f, rows / 2f);
    canvas.scale(pixels / width, rows / height);
    canvas.translate(-x,-y);
    Rect bounds = new Rect();
    r.paint.getTextBounds("08", 0, 2, bounds);
    glyph(canvas, r, l, digit, x, y+(r.digits==null?-(bounds.top+bounds.bottom)/2f:0),
        secondary?parse(l.color2,ink(l)):ink(l));
    return result;
  }

  RectF bounds(Layer l) {
    Run r = run(l);
    float border = l.stroke * .5f + 1;
    float dx = (r.w * .5f + border) * l.wide * r.fit, dy = (r.h * .5f + border) * l.stretch * r.fit;
    return new RectF(r.cx - dx, r.cy - dy, r.cx + dx, r.cy + dy);
  }

  private static int parse(String hex, int fallback) {
    try {
      return Color.parseColor(hex) | 0xff000000;
    } catch (RuntimeException ignored) {
      return fallback;
    }
  }

  private static float clamp(float value, float min, float max) {
    return Math.max(min, Math.min(value, max));
  }

  private static int opacity(int argb, float alpha) {
    return (argb & 0xffffff) | (Math.round(255 * clamp(alpha, 0, 1)) << 24);
  }

  private static int mix(int a, int b, float t) {
    float t1 = 1 - t;
    return Color.rgb(
        Math.round(Color.red(a) * t1 + Color.red(b) * t),
        Math.round(Color.green(a) * t1 + Color.green(b) * t),
        Math.round(Color.blue(a) * t1 + Color.blue(b) * t));
  }

  private boolean darkInk(float x, float y, float width, float height) {
    if ("dark".equals(d.ink)) return true;
    if ("light".equals(d.ink)) return false;
    if (photo == null || !("photo".equals(d.ink) || "perchar".equals(d.ink))) return bright;
    // Several points reduce sensitivity to a bright line or small highlight.
    double total = 0;
    for (int i = -2; i <= 2; i++)
      for (int j = -1; j <= 1; j++) {
        int a = (int) ((x + width * i / 5 - paper.left) * photo.getWidth() / paper.width());
        int b = (int) ((y + height * j / 3 - paper.top) * photo.getHeight() / paper.height());
        int color =
            photo.getPixel(
                Math.max(0, Math.min(photo.getWidth() - 1, a)),
                Math.max(0, Math.min(photo.getHeight() - 1, b)));
        total += Color.luminance(color);
      }
    return total / 15 > .225;
  }

  int ink(Layer l) {
    if (!"auto".equals(l.color)) return opacity(parse(l.color, Color.BLACK), l.alpha);
    // Keep automatic glass luminous on light wallpapers. Captions still use normal contrast.
    if ("auto".equals(d.ink) && "tall".equals(l.font) && Finish.GLASS.selected(l))
      return opacity(bright ? 0xffb0c4dc : 0xfff6faff, l.alpha);
    RectF box = bounds(l);
    return select(l, box.centerX(), box.centerY(), box.width(), box.height());
  }

  private int select(Layer l, float x, float y, float w, float h) {
    return opacity(
        darkInk(x, y, w, h) ? parse(d.dark, 0xff2d2438) : parse(d.light, 0xfffffbff), l.alpha);
  }

  void layer(Canvas canvas, Layer l) {
    layer(canvas,l,null);
  }

  void layer(Canvas canvas, Layer l, ThemeWriter.Frame frame) {
    Run r = run(l);
    if (!r.shown || l.alpha <= 0) return;
    int save = canvas.save();
    if(frame==null) canvas.translate(r.cx, r.cy);
    else canvas.translate(frame.x+frame.sx*r.cx,frame.y+frame.sy*r.cy);
    canvas.rotate(l.angle);
    if(frame!=null) canvas.scale(frame.textX(l),frame.textY(l));
    canvas.scale(r.fit * l.wide, r.fit * l.stretch);
    if (l.alpha < .999f) {
      // Group the rim, glyph, wallpaper sample and shadow before changing
      // opacity. Otherwise overlapping passes become opaque again.
      float pad = Math.max(l.shadow * 3, Math.max(l.size * .5f, l.blur * 3)) + l.stroke + 3;
      float hw = r.w * .5f + pad, hh = r.h * .5f + pad;
      canvas.saveLayerAlpha(-hw, -hh, hw, hh, Math.round(l.alpha * 255));
    }
    boolean split = photo != null && "perchar".equals(d.ink) && "auto".equals(l.color);
    int color = ink(l);
    if(ThemeText.calendar(l)) {
      for(int row=0;row<r.lines.length;row++) {
        String[] days=r.lines[row].split(" ",-1);
        for(int column=0;column<days.length;column++) {
          String label=days[column].replace("\u2007","");
          if(!label.isEmpty())
            glyph(canvas,r,l,label,(column-3)*1.9f*l.size,r.oy+r.step*row,color);
        }
      }
      canvas.restoreToCount(save);
      return;
    }
    if (r.layout!=null) {
      for(DigitLayout.Slot slot:r.layout.slots) {
        String ch=r.lines[slot.row].substring(slot.column,slot.column+1);
        int tint=color;
        if(slot.secondary(l)) tint=parse(l.color2,color);
        else if(split) {
          double a=Math.toRadians(l.angle);
          float dx=slot.x*r.fit*l.wide, dy=slot.y*r.fit*l.stretch;
          tint=select(l,r.cx+(float)(dx*Math.cos(a)-dy*Math.sin(a)),
              r.cy+(float)(dx*Math.sin(a)+dy*Math.cos(a)),
              advance(l,ch)*r.fit*l.wide,l.size*r.fit*l.stretch*.75f);
        }
        glyph(canvas,r,l,ch,slot.x,slot.y+r.layout.baseline,tint);
      }
      canvas.restoreToCount(save);
      return;
    }
    if (!r.mark.isEmpty()) {
      float x = (r.markWidth - r.w) / 2;
      int shade =
          split
              ? select(
                  l,
                  r.cx + x * r.fit * l.wide,
                  r.cy,
                  r.markWidth * r.fit * l.wide,
                  r.markWidth * r.fit * l.stretch)
              : color;
      glyph(canvas, r, l, r.mark, x, 0, shade);
    }
    for (int i = 0; i < r.lines.length; i++) {
      String line = r.lines[i];
      if (line.isEmpty()) continue;
      float y = r.oy + i * r.step;
      if ("duo".equals(l.material) && Design.clock(l.type)) {
        int pivot=line.indexOf(':');
        if(pivot<0) pivot=line.length()>=4?1:line.length()-1;
        if(l.type.equals("minute")||l.type.equals("m1")||l.type.equals("m2")||
            l.type.equals("second")||i>0)pivot=-1;
        float cursor=-r.paint.measureText(line)/2;
        for(int j=0;j<line.length();j++){
          String ch=line.substring(j,j+1);
          float advance=r.paint.measureText(ch);
          glyph(canvas,r,l,ch,cursor+advance/2,y,
              j>pivot&&!ch.equals(":")?parse(l.color2,color):color);
          cursor+=advance+l.spacing;
        }
      } else if (!split || line.length() > 96 || r.digits!=null) {
        glyph(canvas, r, l, line, r.textOffset, y, color);
      } else {
        // Grapheme boundaries keep emoji, marks and surrogate pairs intact.
        BreakIterator bi = BreakIterator.getCharacterInstance(Locale.ROOT);
        bi.setText(line);
        float cursor = r.textOffset - r.paint.measureText(line) * .5f;
        double a = Math.toRadians(l.angle);
        for (int prev = bi.first(), next = bi.next();
            next != BreakIterator.DONE;
            prev = next, next = bi.next()) {
          String s = line.substring(prev, next);
          float advance =
              r.paint.getRunAdvance(line, 0, line.length(), 0, line.length(), false, next)
                  - r.paint.getRunAdvance(line, 0, line.length(), 0, line.length(), false, prev);
          float x = cursor + advance * .5f;
          float px = x * r.fit * l.wide,
              py = (i - (r.lines.length - 1) * .5f) * r.step * r.fit * l.stretch;
          float sampleX = r.cx + (float) (px * Math.cos(a) - py * Math.sin(a));
          float sampleY = r.cy + (float) (px * Math.sin(a) + py * Math.cos(a));
          glyph(
              canvas,
              r,
              l,
              s,
              x,
              y,
              select(
                  l,
                  sampleX,
                  sampleY,
                  advance * r.fit * l.wide,
                  l.size * r.fit * l.stretch * .75f));
          cursor += advance;
        }
      }
    }
    canvas.restoreToCount(save);
  }

  // A small, filtered copy provides blur on software and hardware canvases.
  // Cache independent of the minute, font and screen position.
  private Shader texture(Layer l, Run r) {
    if (photo == null) return null;
    if (r.photoTexture != null) return r.photoTexture;
    Bitmap tile = photo;
    if (l.blur > 0.2f && paper.width() / l.blur < photo.getWidth()) {
      float ratio = Math.min(1f, paper.width() / (photo.getWidth() * l.blur));
      int tw = Math.max(1, Math.round(photo.getWidth() * ratio));
      int th = Math.max(1, Math.round(photo.getHeight() * ratio));
      String id = photoId + ":blur:" + tw + ":" + th;
      tile = images.get(id);
      if (tile == null) {
        Bitmap a = photo;
        int w = a.getWidth(), h = a.getHeight();
        while (w > tw * 2 || h > th * 2) {
          w = Math.max(tw, w / 2);
          h = Math.max(th, h / 2);
          a = Bitmap.createScaledBitmap(a, w, h, true);
        }
        tile = Bitmap.createScaledBitmap(a, tw, th, true);
        images.put(id, tile);
      }
    }
    BitmapShader shader = new BitmapShader(tile, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    Matrix map = new Matrix();
    map.setRectToRect(
        new RectF(0, 0, tile.getWidth(), tile.getHeight()), paper, Matrix.ScaleToFit.FILL);
    map.postTranslate(-r.cx, -r.cy);
    map.postRotate(-l.angle);
    float zoom = "glass".equals(l.material) ? 1.15f : 1f;
    map.postScale(
        zoom / Math.max(.001f, r.fit * l.wide), zoom / Math.max(.001f, r.fit * l.stretch));
    shader.setLocalMatrix(map);
    r.photoTexture = shader;
    return shader;
  }

  private static LinearGradient shade(Run r, Layer l, int[] colors, float[] offsets) {
    double theta = Math.toRadians(l.gradient);
    float x = (float) Math.cos(theta), y = (float) Math.sin(theta);
    float span = Math.max(1, (Math.abs(x) * r.w + Math.abs(y) * r.h) * .5f);
    return new LinearGradient(
        -span * x, -span * y, span * x, span * y, colors, offsets, Shader.TileMode.CLAMP);
  }

  private void drawInk(Canvas c, Run r, String s, float x, float y, Paint brush) {
    if(r.digits!=null)r.digits.draw(c,s,x,y,brush);
    else if (!r.mark.isEmpty() && r.mark.equals(s))
      WeatherMark.draw(c, s.charAt(0), x, y, r.markWidth, brush);
    else c.drawText(s, x, y, brush);
  }

  private void glyph(Canvas c, Run r, Layer l, String s, float x, float y, int argb) {
    Paint p = new Paint(r.paint);
    p.setStrokeJoin(Paint.Join.ROUND);
    p.setStrokeCap(Paint.Cap.ROUND);
    float a = 1f;
    int ink = argb | 0xff000000, second = parse(l.color2, 0xff7695dc);
    boolean light = Color.luminance(ink) > .46f;
    int edge = light ? 0xff15152a : 0xfffffdff;
    float gleam = clamp(l.shine, 0, 1);
    float line = clamp(l.size * .012f, .45f, 2);
    String material = l.material;
    boolean frost = "frost".equals(material);
    boolean outline = "outline".equals(material), neon = "neon".equals(material);
    boolean safeguard = d.contrast && l.size * r.fit < 26;
    p.setColor(ink);
    if (Finish.GLASS.selected(l)) {
      if(r.digits instanceof TallDigits && !"crystal".equals(l.material)){
        ((TallDigits)r.digits).draw(c,s,x,y,p,ink);
        return;
      }
      crystal(c,r,l,s,x,y,ink,gleam);
      return;
    } else if ("flow".equals(material)) {
      p.setShader(shade(r,l,light
          ?new int[]{0xffffefd6,0xffffbcd5,0xffd4c9ff,second}
          :new int[]{ink,0xff7955ae,0xffbc4772,mix(second,ink,.48f)},null));
    } else if ("relief".equals(material)) {
      Paint relief=new Paint(r.paint);
      relief.setColor(0x40304766);
      float depth=l.size*(.018f+.027f*gleam);
      for(int i=6;i>0;i--)drawInk(c,r,s,x+depth*i/10,y+depth*i/6,relief);
      p.setShader(shade(r,l,new int[]{mix(ink,Color.WHITE,.35f),ink,
          mix(ink,0xff223c63,.31f),mix(ink,Color.WHITE,.23f)},null));
    } else if (outline) {
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(l.stroke > 0 ? l.stroke : line * 1.6f);
    } else if (frost || "photo".equals(material)) {
      Shader ref = texture(l, r);
      if (ref != null) {
        p.setShader(ref);
        p.setAlpha(Math.round(a * 255));
        drawInk(c, r, s, x, y, p);
        p.setShader(null);
      }
      if (frost || ref == null) {
        int hi = mix(ink, Color.WHITE, gleam * (light ? .72f : .28f));
        int low = mix(ink, light ? 0xff9bafcd : 0xff171526, gleam * .73f);
        int[] frostRamp = {hi, ink, low, ink, hi};
        p.setShader(shade(r,l,frostRamp,new float[]{0,.24f,.5f,.82f,1}));
        a *= safeguard ? .96f : .91f;
      } else {
        p.setColor(ink);
        a *= safeguard ? .60f : .10f;
      }
    } else if ("gradient".equals(material)) {
      p.setShader(shade(r, l, new int[] {ink, second}, null));
    } else if ("metal".equals(material)) {
      p.setShader(
          shade(
              r,
              l,
              new int[] {
                mix(ink, Color.WHITE, .65f),
                ink,
                mix(ink, Color.BLACK, .3f),
                mix(ink, Color.WHITE, .7f),
                ink,
                mix(ink, Color.WHITE, .5f)
              },
              new float[] {0, .24f, .47f, .49f, .83f, 1}));
    } else if (neon) {
      p.setColor(mix(ink, Color.WHITE, .36f));
    }
    if (!outline && (l.stroke > 0 || safeguard)) {
      Paint rim = new Paint(r.paint);
      rim.setStyle(Paint.Style.STROKE);
      rim.setStrokeJoin(Paint.Join.ROUND);
      rim.setStrokeWidth(Math.max(l.stroke, .9f));
      rim.setColor(opacity(l.stroke > 0 ? second : edge, l.stroke > 0 ? .92f : .43f));
      drawInk(c, r, s, x, y, rim);
    }
    p.setAlpha(Math.round(a * 255));
    if (neon) p.setShadowLayer(Math.max(2, l.blur), 0, 0, opacity(ink, .98f));
    else if (l.shadow > 0)
      p.setShadowLayer(
          l.shadow, 0, Math.min(2, l.shadow * .64f), opacity(0xff201832, light ? .39f : .25f));
    drawInk(c, r, s, x, y, p);
    if (frost && gleam > 0) {
      Paint rim = new Paint(r.paint);
      rim.setStyle(Paint.Style.STROKE);
      rim.setStrokeJoin(Paint.Join.ROUND);
      rim.setStrokeWidth(line);
      int glint = 0xffffffff, muted = light ? 0xff8c9eb7 : 0xff26283b;
      rim.setShader(
          shade(
              r,
              l,
              new int[] {glint, muted, glint, muted, glint},
              new float[] {0, .38f, .49f, .76f, 1}));
      rim.setAlpha(Math.round(255 * gleam * .54f));
      drawInk(c, r, s, x, y, rim);
    }
  }

  // Translucent colour, a soft lower edge and a narrow specular rim. No wallpaper pixels
  // are needed: the desktop behind each glyph supplies its colour through the alpha channel.
  private void crystal(Canvas c,Run r,Layer l,String s,float x,float y,int ink,float shine){
    boolean light=Color.luminance(ink)>.46f;
    int reflection=light?0xfffbffff:0xffddeaff;
    int tint=mix(ink,light?0xffcde6ff:0xff6478a1,.35f);
    int middle=mix(ink,light?0xffe0edff:0xff8793ab,.24f);
    Paint body=new Paint(r.paint);
    body.setShader(shade(r,l,new int[]{
        opacity(tint,.56f),opacity(middle,.30f),opacity(tint,.38f),
        opacity(middle,.26f),opacity(tint,.5f)},new float[]{0,.28f,.50f,.74f,1}));
    if(l.shadow>0)body.setShadowLayer(l.shadow*1.6f,0,l.shadow*.65f,0x71233454);
    drawInk(c,r,s,x,y,body);
    Paint edge=new Paint(r.paint);
    edge.setStyle(Paint.Style.STROKE);
    edge.setStrokeJoin(Paint.Join.ROUND);
    float line=Math.max(.42f,l.size*.011f);
    edge.setStrokeWidth(line*2.4f+l.stroke);
    edge.setColor(opacity(light?0xff7590b4:tint,.24f*shine));
    drawInk(c,r,s,x,y,edge);
    edge.setShader(shade(r,l,new int[]{
        reflection,opacity(reflection,.55f),opacity(tint,.32f),
        opacity(reflection,.65f),reflection},new float[]{0,.22f,.55f,.87f,1}));
    edge.setAlpha(Math.round(235*shine));
    edge.setStrokeWidth(line+l.stroke);
    drawInk(c,r,s,x,y,edge);
    edge.setShader(null);
    edge.setColor(opacity(reflection,.36f*shine));
    edge.setStrokeWidth(line*.6f);
    drawInk(c,r,s,x-line*.3f,y-line*.48f,edge);
  }
}
