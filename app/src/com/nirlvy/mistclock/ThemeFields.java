package com.nirlvy.mistclock;

import com.nirlvy.mistclock.Design.Layer;
import java.util.*;

/** Literal MAML expressions only. Contents of an imported layout never become expressions. */
final class ThemeFields {
  private final LinkedHashMap<String,String> fields = new LinkedHashMap<>();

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

  String visible(Design d, String rule) {
    switch (rule) {
      case "day": case "night":
        String night = "(#hour24}=" + d.nightStart + (d.nightStart > d.nightEnd ? "||" : "**")
            + "#hour24{" + d.nightEnd + ")";
        return "night".equals(rule) ? night : "!" + night;
      case "weekday": return "(#day_of_week}1**#day_of_week{7)";
      case "weekend": return "(#day_of_week==1||#day_of_week==7)";
      case "rain": case "dry":
        String desc = field("description");
        String wet = "(strContains(" + desc + ",'雨')||strContains(" + desc + ",'雪'))";
        return "(len(" + desc + ")**" + ("dry".equals(rule) ? "!" : "") + wet + ")";
      default: return "1";
    }
  }

  private static String guarded(String column, String exp) {
    return "ifelse(len(" + column + ")," + exp + ",'')";
  }

  private String forecast(int i) {
    String t = field("temperature_range",i);
    return guarded(t, field("description",i) + "+' '+" + t);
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
      case "forecast":
        return "three".equals(l.format) ? forecast(1)+"+'  '+"+forecast(2)+"+'  '+"+forecast(3)
            : guarded(field("temperature_range",1),"'明天 '+"+forecast(1));
      default: throw new IllegalArgumentException("无法导出该天气字段");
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
        if (f.equals("weekNo")) return "第w周";
        if (f.equals("dayNo")) return "第D天";
        if (Arrays.asList("month","sunday","holiday").contains(f)) return "M月d日";
        return f.isEmpty() ? "M月d日" : f;
      case "week": return f.isEmpty() || f.equals("upper") ? "EEE" : f;
      case "zone": return "offset".equals(f) ? "'UTC'XXX" : "z";
      case "lunar": return f.equals("day") ? "e" : f.equals("year") ? "YY年N月e" : "N月e";
      case "term": return "t";
      case "festival": return "NNNN";
      case "year": return "YY年";
      default: throw new IllegalArgumentException("请先替换不兼容的图层 " + Design.title(l.type));
    }
  }
}
