package com.nirlvy.mistclock;

import com.nirlvy.mistclock.Design.Layer;
import java.util.*;

/** Literal MAML expressions only. Contents of an imported layout never become expressions. */
final class ThemeFields {
  private final LinkedHashMap<String,String> fields = new LinkedHashMap<>();
  final ThemeTime.Zones zones=new ThemeTime.Zones();

  private String field(String column) { return field(column, 0); }

  private String field(String column, int index) {
    String key = "ws_" + column + "_" + index;
    fields.put(key, column);
    return "@" + key;
  }

  String bindings() {
    if (fields.isEmpty()) return "";
    StringBuilder b = new StringBuilder("<VariableBinders><ContentProviderBinder name=\"conditions\" uri=\"content://weather/weatherData/4/\" countName=\"weatherRows\" columns=\"");
    b.append(String.join(",",new LinkedHashSet<>(fields.values()))).append("\">\n");
    for (Map.Entry<String,String> e : fields.entrySet()) {
      String key = e.getKey();
      b.append("<Variable name=\"").append(key).append("\" type=\"string\" column=\"")
          .append(e.getValue()).append("\" row=\"").append(key.charAt(key.length()-1)).append("\"/>\n");
    }
    return b.append("</ContentProviderBinder></VariableBinders>\n").toString();
  }

  String visible(Design d, String rule, String zone) {
    switch (rule) {
      case "day": case "night":
        String hour=zone.isEmpty() ? "#hour24" : zones.get(zone).hour;
        String night = "(" + hour + "}=" + d.nightStart + (d.nightStart > d.nightEnd ? "||" : "**")
            + hour + "{" + d.nightEnd + ")";
        return "night".equals(rule) ? night : "!" + night;
      case "weekday": case "weekend":
        String day=zone.isEmpty() ? "#day_of_week" : zones.get(zone).weekday;
        return rule.equals("weekday") ? "("+day+"}1**"+day+"{7)" : "("+day+"==1||"+day+"==7)";
      case "rain": case "dry":
        String desc = field("description");
        String wet = "(strContains(" + desc + ",'雨')||strContains(" + desc + ",'雪'))";
        return "(gt(#weatherRows,0)**len(" + desc + ")**" + ("dry".equals(rule) ? "!" : "") + wet + ")";
      default: return "1";
    }
  }

  private static String guarded(String column, String exp) {
    return "ifelse(len(" + column + ")," + exp + ",'')";
  }

  private String forecast(boolean three) {
    StringJoiner days = new StringJoiner("+"), available = new StringJoiner("||");
    for (int i = 1; i <= (three ? 3 : 1); i++) {
      String t = field("temperature_range", i), sky = field("description", i);
      String present = "(gt(#weatherRows," + i + ")**len(" + t + "))";
      String prefix = !three ? "'明天 '+" : i == 1 ? "" : "ifelse(" + available + ",'  ','')+";
      days.add("ifelse(" + present + "," + prefix + guarded(sky, sky + "+' '") + "+" + t + ",'')");
      available.add(present);
    }
    return days.toString();
  }

  private String icon() {
    String desc = field("description");
    return guarded(desc,"ifelse(strContains(" + desc + ",'雪'),'❄',strContains(" + desc +
        ",'雨'),'☂',strContains(" + desc + ",'晴'),'☀',strContains(" + desc + ",'雾'),'≋','☁')");
  }

  private String sun(String col) {
    String t = field(col);
    return guarded(t,"formatDate('HH:mm',#time_sys-#hour24*3600000-#minute*60000-#second*1000+int("+t+"))");
  }

  String weather(Layer l) {
    switch(l.type) {
      case "temp": case "weather":
        String t = field("temperature");
        if ("temp".equals(l.type)) {
          if ("unit".equals(l.format)) return t;
          String number="strReplaceAll(" + t + ",'[^0-9+.-]','')";
          return guarded(t,number+("number".equals(l.format) ? "" : "+'°'"));
        }
        String prefix = "full".equals(l.format) ? field("city_name") + "+' '+" : "";
        String label = l.format.isEmpty() ? icon() : field("description");
        return guarded(t, prefix + label + "+' '+" + t);
      case "icon": return icon();
      case "condition": return field("description");
      case "city": return field("city_name");
      case "feel": return field("feel_temperature");
      case "range": return field("temperature_range");
      case "humidity": case "rain":
        String r=field("rain".equals(l.type) ? "next_hour_rain_probability" : "humidity");
        return guarded(r,r+"+'%'");
      case "wind": return field("wind");
      case "aqi": return field("aqilevel");
      case "uv": return field("ultraviolet");
      case "updated":
        String u=field("publish_time");
        return guarded(u,"formatDate('HH:mm',int("+u+"))");
      case "sun":
        if (l.format.equals("rise")) return sun("sunrise");
        if (l.format.equals("set")) return sun("sunset");
        return sun("sunrise")+"+'  '+"+sun("sunset");
      case "forecast": return forecast("three".equals(l.format));
      default: throw new IllegalArgumentException("无法导出该天气字段");
    }
  }

  static boolean needsSeconds(Layer l) {
    if (l.hidden || l.alpha < .01f) return false;
    switch (l.type) {
      case "time": case "hour": case "minute": case "second": case "custom":
      case "ampm": case "date": case "week":
        String pattern = dateFormat(l);
        boolean quoted = false;
        for (int i = 0; i < pattern.length(); i++) {
          char c = pattern.charAt(i);
          if (c == '\'') quoted = !quoted;
          else if (!quoted && (c == 's' || c == 'S')) return true;
        }
        return false;
      default: return false;
    }
  }

  static String dateFormat(Layer l) {
    String f=l.format;
    switch (l.type) {
      case "time": case "custom": return f.isEmpty() ? "HH:mm" : f;
      case "hour": return f.isEmpty() ? "HH" : f;
      case "minute": return f.isEmpty() ? "mm" : f;
      case "second": return f.isEmpty() ? "ss" : f;
      case "ampm": return f.isEmpty() ? "a" : f;
      case "date":
        if (f.equals("weekNo")) return "";
        if (f.equals("dayNo")) return "第D天";
        if (Arrays.asList("month","sunday","holiday").contains(f)) return "";
        return f.isEmpty() ? "M月d日" : f;
      case "week": return f.isEmpty() ? "EEE" : f.equals("upper") ? "" : f;
      case "zone": return "zzzz";
      case "lunar": return f.equals("day") ? "e" : f.equals("year") ? "YY年 N月e" : "N月e";
      case "term": return "t";
      case "festival": return "";
      case "year":
        if(f.equals("zodiac"))return "A年";
        if(f.equals("ganzhi"))return "YY年";
        if(f.equals("day"))return "ee日";
        return "YYA年";
      default: throw new IllegalArgumentException("请先替换不兼容的图层 " + Design.title(l.type));
    }
  }
}
