package com.nirlvy.mistclock;

import com.nirlvy.mistclock.Design.Layer;
import java.util.ArrayList;
import java.util.List;

/**
 * Editable compositions. All numerals, effects and positioning are local designs. The family
 * identifies the source of typographic inspiration, never a vendor asset.
 */
final class Styles {
  private final List<Design> list = new ArrayList<>();
  private Design d;

  static List<Design> all() {
    Styles styles = new Styles();
    styles.compose();
    return styles.list;
  }

  private void preset(String family, String name, String dark, String light) {
    d = new Design();
    d.family = family;
    d.name = name;
    d.dark = "#" + dark;
    d.light = "#" + light;
    list.add(d);
  }

  private Layer clock(
      String type, int x, int y, int px, int width, String font, int weight, String effect) {
    Layer t = d.add(type, x, y, px);
    t.font = font;
    t.weight = weight;
    t.material = effect;
    t.maxWidth = width;
    t.action = "colon".equals(type) ? "edit" : "clock";
    t.shadow = "solid".equals(effect) ? 1.15f : 2.1f;
    return t;
  }

  private Layer caption(String type, int x, int y, int px, int width, String pattern) {
    Layer t = d.add(type, x, y, px);
    t.weight = 560;
    t.format = pattern;
    t.maxWidth = width;
    t.action = Design.weather(type) ? "weather" : "calendar";
    t.shadow = .65f;
    return t;
  }

  private Layer date(int x, int y, int size, int width, String pattern) {
    return caption("date", x, y, size, width, pattern);
  }

  private Layer eng(String type, int x, int y, int size, int width, String pattern) {
    Layer t = caption(type, x, y, size, width, pattern);
    t.locale = "en-US";
    return t;
  }

  private void compose() {
    Layer a, b;
    preset("小米 HyperOS", "晨光", "30283D", "FFF9F0");
    a = clock("time", 200, 130, 107, 332, "round", 550, "glass");
    a.gradient = 104;
    a.shine = .87f;
    date(88, 45, 19, 92, "M月d日");
    caption("week", 166, 45, 19, 44, "EEE");
    caption("lunar", 243, 45, 19, 90, "");
    caption("weather", 332, 45, 19, 72, "");

    preset("雾时 · 澄光玻璃", "澄光", "233B64", "F5FBFF");
    d.fit="stretch";
    d.ink="light";
    a=clock("time",200,123,158,380,"tall",505,"crystal");
    a.wide=1.08f;
    a.gradient=97;
    a.shine=1;
    a.shadow=2.5f;
    date(154,22,18,112,"MM/dd EEE ·");
    caption("lunar",252,22,18,78,"");

    preset("华为 HarmonyOS", "墨迹", "232930", "FAFBFF");
    clock("time", 143, 93, 99, 253, "thin", 270, "solid");
    date(329, 66, 22, 98, "M月d日");
    caption("week", 329, 100, 18, 98, "EEEE");
    caption("lunar", 329, 132, 17, 96, "");

    preset("荣耀 MagicOS", "折影", "193457", "E2F7FF");
    a = clock("hour", 125, 98, 124, 156, "black", 810, "frost");
    b = clock("minute", 281, 98, 124, 156, "black", 810, "outline");
    a.spacing = b.spacing = -4;
    b.stroke = 3.7f;
    date(165, 173, 20, 122, "yyyy.MM.dd");
    eng("week", 268, 173, 20, 54, "EEE").spacing = 1.5f;

    preset("vivo OriginOS", "叠映", "392C62", "FEF1FF");
    a = clock("hour", 122, 58, 113, 153, "system", 800, "frost");
    b = clock("minute", 122, 151, 113, 153, "system", 800, "glass");
    a.spacing = b.spacing = -3;
    eng("week", 276, 58, 29, 135, "EEEE").font = "serif";
    date(276, 103, 25, 132, "MM / dd");
    caption("weather", 276, 150, 23, 130, "text");

    preset("OPPO ColorOS", "拂晓", "123635", "E1FFF4");
    a = clock("time", 200, 82, 119, 331, "system", 650, "glass");
    a.spacing = -4;
    a.gradient = 88;
    date(158, 165, 21, 108, "M月d日");
    caption("week", 265, 165, 21, 80, "EEEE");

    preset("一加 OxygenOS", "绯刻", "24232A", "FFFCF7");
    a = clock("hour", 93, 91, 107, 130, "condensed", 660, "solid");
    a.color = "#DF3540";
    clock("colon", 176, 87, 94, 28, "system", 500, "solid");
    clock("minute", 254, 91, 107, 118, "condensed", 660, "solid");
    date(83, 165, 20, 102, "M月d日");
    caption("week", 172, 165, 20, 54, "EEE");
    caption("weather", 262, 165, 20, 107, "text");

    preset("苹果 iOS", "水晶", "37233F", "FFF9FF");
    date(200, 32, 19, 273, "M月d日 EEEE");
    a = clock("time", 200, 121, 134, 358, "black", 870, "glass");
    a.stretch = 1.19f;
    a.spacing = -6;
    a.gradient = 70;
    a.shine = .96f;

    preset("三星 One UI", "蓝调", "1F2E49", "E3F2FF");
    a = clock("time", 154, 85, 101, 271, "system", 390, "solid");
    date(85, 157, 18, 117, "M月d日");
    caption("week", 198, 157, 18, 89, "EEEE");
    caption("weather", 310, 157, 18, 102, "");

    preset("谷歌 Pixel", "双色", "243952", "E4F0FF");
    a = clock("hour", 127, 56, 110, 154, "black", 850, "solid");
    b = clock("minute", 127, 152, 110, 154, "black", 850, "solid");
    a.spacing = b.spacing = -5;
    b.color = "#9672D0";
    eng("week", 287, 70, 24, 143, "EEEE");
    eng("date", 287, 108, 22, 143, "MMM d");
    caption("weather", 287, 147, 21, 143, "");
  }
}
