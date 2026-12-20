package com.nirlvy.mistclock;

import android.content.Context;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import org.json.*;

/**
 * Persisted scene in density independent canvas units. Serialized names are part of the file
 * format.
 */
final class Design {
  static final int LIMIT = 32;
  static final String[] TYPES = {
    "time",
    "hour",
    "minute",
    "second",
    "colon",
    "h1",
    "h2",
    "m1",
    "m2",
    "ampm",
    "date",
    "week",
    "lunar",
    "festival",
    "term",
    "year",
    "zone",
    "alarm",
    "weather",
    "temp",
    "condition",
    "icon",
    "city",
    "range",
    "feel",
    "humidity",
    "wind",
    "forecast",
    "sun",
    "rain",
    "aqi",
    "uv",
    "updated",
    "custom"
  };
  static final String[] NAMES = {
    "时间", "小时", "分钟", "秒钟", "分隔符", "小时十位", "小时个位", "分钟十位", "分钟个位", "上下午", "日期", "星期", "农历", "节日",
    "节气", "干支生肖", "时区", "下次闹钟", "天气", "气温", "天气描述", "天气图标", "城市", "高低温", "体感温度", "湿度", "风力", "天气预报",
    "日出日落", "降雨", "空气质量", "紫外线", "更新时间", "时间格式"
  };
  String name = "自定",
      family = "自由",
      ink = "auto",
      dark = "#2D2438",
      light = "#FFFBFF",
      wallpaper = "",
      city = "",
      backupCity = "",
      zone = "",
      rule = "none",
      alt = "",
      id = "",
      narrow = "",
      fit = "contain",
      empty = "collapse";
  int nightStart = 20, nightEnd = 7, desktopZoom = 100;
  float width = 400, height = 212, photoX = .5f, photoY = .5f, photoZoom = 1;
  boolean contrast = true, fahrenheit = false;
  ArrayList<Layer> layers = new ArrayList<>();

  static String uuid() {
    return UUID.randomUUID().toString();
  }

  static String title(String type) {
    int i = Arrays.asList(TYPES).indexOf(type);
    return i < 0 ? "未知" : NAMES[i];
  }

  static boolean weather(String t) {
    int i = Arrays.asList(TYPES).indexOf(t);
    return i >= 18 && i <= 32;
  }

  static boolean clock(String t) {
    int i = Arrays.asList(TYPES).indexOf(t);
    return i >= 0 && i < 10 || "custom".equals(t);
  }

  static boolean asset(String s) {
    return s != null && s.matches("[a-zA-Z0-9_-]{1,80}\\.(jpg|png|ttf|otf)");
  }

  static boolean exists(Context c, String s) {
    return asset(s) && new File(c.getFilesDir(), s).isFile();
  }

  static float clamp(float v, float a, float b) {
    return Math.max(a, Math.min(b, v));
  }

  static String color(String s, String def) {
    return s != null && s.matches("#[0-9a-fA-F]{6}") ? s : def;
  }

  static class Layer {
    String uid = uuid(),
        type = "time",
        format = "",
        font = "system",
        fontFile = "",
        color = "auto",
        color2 = "#7695DC",
        material = "solid",
        action = "edit",
        target = "",
        group = "",
        label = "",
        zone = "",
        city = "",
        locale = "",
        when = "always",
        anchor = "center";
    float x = 200,
        y = 106,
        size = 16,
        spacing = 0,
        stretch = 1,
        wide = 1,
        angle = 0,
        alpha = 1,
        stroke = 0,
        shadow = 1,
        shine = .65f,
        blur = 5,
        gradient = 120,
        maxWidth = 0,
        lineSpacing = 1.1f,
        skew = 0;
    int weight = 500;
    boolean locked = false, hidden = false, italic = false;

    Layer copy() {
      Layer n = new Layer();
      readFields(n, fields(this));
      return n;
    }

    String description() {
      return label.isEmpty() ? title(type) : label;
    }

    void validate(Design d) {
      if (!Arrays.asList(TYPES).contains(type)) throw new IllegalArgumentException("未知元素 " + type);
      if (!asset(fontFile)) fontFile = "";
      color = Design.color(color, "auto");
      color2 = Design.color(color2, "#7695DC");
      size = clamp(size, 5, 300);
      x = clamp(x, 0, d.width);
      y = clamp(y, 0, d.height);
      spacing = clamp(spacing, -20, 80);
      weight = Math.max(1, Math.min(1000, weight));
      angle = clamp(angle, -360, 360);
      stretch = clamp(stretch, .2f, 4);
      wide = clamp(wide, .2f, 4);
      alpha = clamp(alpha, 0, 1);
      stroke = clamp(stroke, 0, 16);
      shadow = clamp(shadow, 0, 30);
      shine = clamp(shine, 0, 1);
      blur = clamp(blur, 0, 32);
      gradient = clamp(gradient, -360, 360);
      maxWidth = clamp(maxWidth, 0, d.width);
      lineSpacing = clamp(lineSpacing, .3f, 3);
      skew = clamp(skew, -1, 1);
      if (format.length() > 90 || label.length() > 64 || zone.length() > 96)
        throw new IllegalArgumentException("字段过长");
    }
  }

  Layer add(String type, float x, float y, float size) {
    Layer l = new Layer();
    l.type = type;
    l.x = x;
    l.y = y;
    l.size = size;
    layers.add(l);
    return l;
  }

  Layer find(String uid) {
    for (Layer l : layers) if (l.uid.equals(uid)) return l;
    return null;
  }

  private static JSONObject fields(Object src) {
    JSONObject out = new JSONObject();
    try {
      for (Field f : src.getClass().getDeclaredFields()) {
        if (Modifier.isStatic(f.getModifiers())
            || f.isSynthetic()
            || f.getType() == ArrayList.class) continue;
        out.put(f.getName(), f.get(src));
      }
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
    return out;
  }

  private static void readFields(Object dest, JSONObject in) {
    try {
      for (Field f : dest.getClass().getDeclaredFields()) {
        String key = f.getName();
        if (Modifier.isStatic(f.getModifiers())
            || f.isSynthetic()
            || !in.has(key)
            || in.isNull(key)) continue;
        if (f.getType() == float.class) {
          float n = (float) in.getDouble(key);
          if (!Float.isFinite(n)) throw new IllegalArgumentException();
          f.setFloat(dest, n);
        } else if (f.getType() == int.class) f.setInt(dest, in.getInt(key));
        else if (f.getType() == boolean.class) f.setBoolean(dest, in.getBoolean(key));
        else if (f.getType() == String.class) {
          String s = in.getString(key);
          if (s.length() > 1024) throw new IllegalArgumentException();
          f.set(dest, s);
        }
      }
    } catch (Exception e) {
      throw new IllegalArgumentException("样式字段无效", e);
    }
  }

  String json() {
    JSONObject j = fields(this);
    JSONArray a = new JSONArray();
    for (Layer l : layers) a.put(fields(l));
    try {
      j.put("version", 1);
      j.put("layers", a);
    } catch (JSONException e) {
      throw new IllegalStateException(e);
    }
    return j.toString();
  }

  Design copy() {
    Design d = new Design();
    readFields(d, fields(this));
    for (Layer l : layers) d.layers.add(l.copy());
    return d;
  }

  static Design parse(String str) {
    if (str == null || str.length() > 180000) throw new IllegalArgumentException("样式无效或过大");
    try {
      JSONObject j = new JSONObject(str);
      if (j.optInt("version", 1) > 1) throw new IllegalArgumentException("需要升级应用");
      Design d = new Design();
      readFields(d, j);
      if (!d.city.isEmpty() || d.backupCity.length() > 170) d.backupCity = "";
      if (!asset(d.wallpaper)) d.wallpaper = "";
      if (!d.id.matches("[a-zA-Z0-9_-]{0,80}")) d.id = "";
      d.dark = color(d.dark, "#2D2438");
      d.light = color(d.light, "#FFFBFF");
      d.width = clamp(d.width, 100, 800);
      d.height = clamp(d.height, 60, 800);
      d.desktopZoom = Math.max(70, Math.min(150,d.desktopZoom));
      d.photoZoom = clamp(d.photoZoom, 1, 10);
      d.photoX = clamp(d.photoX, 0, 1);
      d.photoY = clamp(d.photoY, 0, 1);
      d.nightStart = Math.floorMod(d.nightStart, 24);
      d.nightEnd = Math.floorMod(d.nightEnd, 24);
      JSONArray a = j.getJSONArray("layers");
      if (a.length() > LIMIT) throw new IllegalArgumentException("元素过多");
      for (int i = 0; i < a.length(); i++) {
        Layer l = new Layer();
        readFields(l, a.getJSONObject(i));
        l.validate(d);
        if (l.uid.isEmpty() || d.find(l.uid) != null) l.uid = uuid();
        d.layers.add(l);
      }
      return d;
    } catch (JSONException ex) {
      throw new IllegalArgumentException("样式格式有误", ex);
    }
  }
}
