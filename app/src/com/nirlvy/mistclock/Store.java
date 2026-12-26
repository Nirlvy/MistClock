package com.nirlvy.mistclock;

import android.content.*;
import java.util.*;
import org.json.*;

final class Store {
  private Store() {}

  static SharedPreferences lib(Context c) {
    return c.getSharedPreferences("styles", 0);
  }

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("editor", 0);
  }

  static Design parse(String s) {
    try {
      return s == null ? null : Design.parse(s);
    } catch (Exception ex) {
      return null;
    }
  }

  static Design get(Context c, String id) {
    return id.isEmpty() ? null : parse(lib(c).getString("style/" + id, null));
  }

  static List<Design> all(Context c) {
    return list(c, "style/");
  }

  static List<Design> list(Context c, String prefix) {
    Map<String, ?> entries = lib(c).getAll();
    List<String> ids = new ArrayList<>();
    for (String k : entries.keySet())
      if (k.startsWith(prefix)) ids.add(k.substring(prefix.length()));
    Collections.sort(
        ids, (a, b) -> Long.compare(lib(c).getLong("at/" + b, 0), lib(c).getLong("at/" + a, 0)));
    List<Design> out = new ArrayList<>();
    for (String id : ids) {
      Design d = parse((String) entries.get(prefix + id));
      if (d != null) out.add(d);
    }
    return out;
  }

  static List<Design> history(Context c, String id) {
    List<Design> versions = new ArrayList<>();
    try {
      JSONArray a = new JSONArray(lib(c).getString("history/" + id, "[]"));
      for (int i = 0; i < a.length(); i++) {
        Design d = parse(a.optString(i));
        if (d != null) versions.add(d);
      }
    } catch (Exception ignored) {
    }
    return versions;
  }

  static synchronized void save(Context c, Design d) {
    if (d.id.isEmpty()) d.id = Design.uuid();
    SharedPreferences.Editor e = lib(c).edit();
    String old = lib(c).getString("style/" + d.id, null), json = d.json();
    if (old != null && !json.equals(old)) {
      JSONArray a = new JSONArray();
      a.put(old);
      for (Design v : history(c, d.id)) if (a.length() < 10) a.put(v.json());
      e.putString("history/" + d.id, a.toString());
    }
    e.putString("style/" + d.id, json)
        .remove("trash/" + d.id)
        .putLong("at/" + d.id, System.currentTimeMillis())
        .apply();
  }

  // Archive.read assigns fresh IDs and rewrites references. Keep the file order and
  // publish the whole set in one preferences edit, even for large private backups.
  static synchronized void importStyles(Context c,List<Design> designs) throws java.io.IOException {
    SharedPreferences store=lib(c);
    SharedPreferences.Editor edit=store.edit();
    long position=System.currentTimeMillis();
    for(Design d:designs) {
      if(d.id.isEmpty() || store.contains("style/"+d.id) || store.contains("trash/"+d.id))
        throw new java.io.IOException("样式编号重复，请重新导入");
      edit.putString("style/"+d.id,d.json()).putLong("at/"+d.id,position--);
    }
    // SharedPreferences publishes to memory before its disk write finishes. These IDs are
    // new, so remove only this batch if the write fails, leaving unrelated changes intact.
    boolean saved = false;
    try {
      saved = edit.commit();
      if (!saved) throw new java.io.IOException("未能保存作品，请检查可用空间");
    } finally {
      if (!saved) {
        SharedPreferences.Editor rollback = store.edit();
        for (Design d : designs) rollback.remove("style/" + d.id).remove("at/" + d.id);
        rollback.apply();
      }
    }
  }

  static void trash(Context c, Design d) {
    lib(c)
        .edit()
        .remove("style/" + d.id)
        .putString("trash/" + d.id, d.json())
        .putLong("at/" + d.id, System.currentTimeMillis())
        .apply();
  }

  // Keep removed, otherwise unsaved home-screen arrangements recoverable.
  static void clearTrash(Context c) {
    SharedPreferences.Editor e = lib(c).edit();
    for (Design d : list(c, "trash/"))
      e.remove("trash/" + d.id).remove("at/" + d.id).remove("history/" + d.id);
    e.apply();
  }

  static void draft(Context c, int w, Design d) {
    prefs(c).edit().putString("draft/" + w, d.json()).apply();
  }

  static Design draft(Context c, int w) {
    return parse(prefs(c).getString("draft/" + w, null));
  }

  static Design effective(Context c, Design d, float widthDp, Data frame) {
    Design next = null;
    if (widthDp > 0 && widthDp < 220 && !d.narrow.isEmpty()) next = get(c, d.narrow);
    if (next == null
        && !d.rule.equals("none")
        && !d.alt.isEmpty()
        && frame.matches(d.rule)) next = get(c, d.alt);
    return next == null ? d : next;
  }
}
