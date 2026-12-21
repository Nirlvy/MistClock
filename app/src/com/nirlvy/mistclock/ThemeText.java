package com.nirlvy.mistclock;

import android.graphics.Paint;
import com.nirlvy.mistclock.Design.Layer;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Text that is drawn by the desktop instead of being exported as digit images. */
final class ThemeText {
  private ThemeText() {}

  static boolean system(Design d, Layer l) {
    return ThemeWriter.digits(l)==null || (!"colon".equals(l.type) && (!l.zone.isEmpty() || !d.zone.isEmpty()));
  }

  static void useSystemStyle(Layer l) {
    if (!Arrays.asList("thin","black","mono","serif","condensed").contains(l.font))
      l.font="system";
    if (l.font.equals("system")) {
      if (l.weight<=300) l.font="thin";
      else if (l.weight>=800) l.font="black";
    }
    l.weight=l.font.equals("thin") ? 200 : l.font.equals("black") ? 900 : l.weight>=550 ? 700 : 400;
    l.italic=false;
    l.skew=l.spacing=l.stroke=0;
    l.material="solid";
    l.fontFile="";
  }

  static String family(Layer l) {
    switch(l.font) {
      case "thin": return "sans-serif-thin";
      case "serif": return "serif";
      case "mono": return "monospace";
      case "condensed": return "sans-serif-condensed";
      case "black": return "sans-serif-black";
      default: return "sans-serif";
    }
  }

  static final String LIMITS="系统文字保留字号、颜色、拉伸和阴影，字重按系统字体分档。导入字体、斜体、倾斜、字间距、描边和材质只在画布预览。";

  static boolean calendar(Layer l) {
    return l.type.equals("date") && (l.format.equals("month") || l.format.equals("sunday"));
  }

  // DateTime has one size for its lifetime. Measure long dates even on 1 January.
  // The actual content and hit box continue to follow the live date.
  static float fittingWidth(Layer l, Paint paint, float current) {
    if (l.maxWidth<=0) return current;
    switch(l.type) {
      case "date":
        if(calendar(l)) return 13*l.size;
        if(l.format.equals("holiday")) return paint.measureText("补班");
        if(l.format.equals("dayNo")) return paint.measureText("第366天");
        if(l.format.equals("weekNo")) return paint.measureText("第53周");
        break;
      case "week":
        if(l.format.equals("upper")) return paint.measureText("WED");
        break;
      case "year": return paint.measureText(l.format.isEmpty() ? "甲辰龙年" : l.format.equals("zodiac") ? "龙年" : "甲辰年");
      case "term": return paint.measureText(l.format.equals("today") ? "立春" : "立春还有16天");
      case "festival": return paint.measureText("元宵节");
      case "lunar":
        return paint.measureText(l.format.equals("year") ? "甲辰年 闰冬月初八"
            : l.format.equals("day") ? "初八" : l.format.equals("first") ? "闰冬月" : "冬月初八");
      default: return current;
    }
    String pattern=ThemeFields.dateFormat(l);
    if (pattern.equals("M月d日")) return paint.measureText("12月28日");
    if (pattern.equals("yyyy年M月d日")) return paint.measureText("2028年12月28日");
    Locale locale=l.locale.isEmpty() ? Locale.getDefault() : Locale.forLanguageTag(l.locale);
    try {
      DateTimeFormatter fmt=DateTimeFormatter.ofPattern(pattern,locale);
      float widest=1;
      int months=pattern.contains("MMM") ? 12 : 1;
      int days=pattern.contains("E") ? 7 : 1;
      for(int m=0;m<months;m++) for(int i=0;i<days;i++) {
        String label=LocalDateTime.of(2028,12-m,28-i,23,58,58).format(fmt);
        widest=Math.max(widest,paint.measureText(label));
      }
      return widest;
    } catch(DateTimeException | IllegalArgumentException badPattern) {
      return current;
    }
  }
}
