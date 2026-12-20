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

    preset("realme UI", "锋线", "33302B", "FFF2D7");
    a = clock("time", 222, 118, 117, 320, "black", 880, "solid");
    a.skew = -.12f;
    a.spacing = -3;
    eng("week", 171, 44, 20, 80, "EEE").spacing = 3;
    date(296, 44, 20, 149, "dd / MM / yyyy").font = "mono";

    preset("魅族 Flyme", "留白", "293B4B", "F5FFFF");
    a = clock("time", 200, 91, 100, 316, "thin", 210, "solid");
    a.spacing = 4;
    date(200, 165, 17, 280, "M月d日   EEEE").spacing = 2.7f;

    preset("努比亚 MyOS", "星轨", "363555", "F6EAFF");
    clock("hour", 94, 104, 112, 134, "round", 550, "metal");
    date(200, 87, 18, 58, "MM.dd");
    eng("week", 200, 121, 19, 58, "EEE");
    clock("minute", 306, 104, 112, 134, "round", 550, "metal");

    preset("锤子 Smartisan", "活字", "432D24", "FFF2E2");
    eng("week", 200, 40, 23, 260, "EEEE").font = "serif";
    a = clock("time", 200, 108, 107, 320, "serif", 660, "solid");
    a.spacing = -1;
    eng("date", 200, 180, 17, 300, "MMMM d, yyyy").spacing = 1.3f;

    preset("红魔 REDMAGIC", "脉冲", "401F4C", "FFD8F5");
    a = clock("time", 177, 111, 101, 293, "mono", 820, "neon");
    a.spacing = -5;
    a.skew = -.12f;
    a.blur = 8;
    date(352, 86, 25, 54, "MM").font = "mono";
    date(352, 129, 25, 54, "dd").font = "mono";

    preset("红米 HyperOS", "光栅", "212B38", "ECF5FF");
    String[] digits = {"h1", "h2", "m1", "m2"};
    for (int i = 0; i < digits.length; i++) {
      a =
          clock(
              digits[i],
              new int[] {75, 148, 250, 323}[i],
              90,
              119,
              70,
              "condensed",
              780,
              i < 2 ? "solid" : "frost");
      a.stretch = 1.2f;
    }
    clock("colon", 199, 85, 82, 23, "system", 620, "solid");
    date(200, 176, 18, 320, "yyyy.MM.dd   EEE").spacing = 2.6f;

    preset("中兴 MyOS", "行间", "29324D", "F5EDFF");
    date(83, 71, 39, 119, "MM.dd").font = "condensed";
    caption("week", 83, 122, 21, 120, "EEEE");
    caption("weather", 83, 165, 18, 120, "");
    a = clock("time", 268, 105, 95, 220, "condensed", 510, "solid");
    a.stretch = 1.42f;

    preset("联想 ZUI", "字节", "1F3944", "E5FCFF");
    a = clock("time", 200, 82, 98, 352, "mono", 500, "solid");
    a.format = "HH:mm:ss";
    a.spacing = -2;
    date(200, 157, 19, 319, "yyyy / MM / dd   EEE").spacing = 1;

    preset("iQOO OriginOS", "极点", "19304B", "D2FAFF");
    a = clock("hour", 99, 83, 115, 147, "black", 840, "metal");
    b = clock("minute", 301, 129, 115, 147, "black", 840, "solid");
    a.skew = b.skew = -.1f;
    date(301, 46, 21, 127, "MM / dd").spacing = 2.5f;
    eng("week", 99, 166, 20, 140, "EEEE");

    preset("黑鲨 JOYUI", "微电", "184539", "E4FFF3");
    a = clock("time", 195, 112, 119, 355, "condensed", 750, "gradient");
    a.spacing = 3;
    a.color2 = "#18B489";
    a.gradient = 15;
    eng("date", 193, 33, 16, 311, "EEE   /   MMM dd").spacing = 4;

    preset("酷派 CoolOS", "素笺", "34445F", "FBFAF6");
    clock("time", 192, 107, 105, 271, "serif", 420, "solid");
    date(192, 38, 18, 257, "yyyy年 M月 d日").spacing = 1;
    caption("lunar", 192, 176, 18, 239, "").spacing = 3;

    preset("华硕 ROG UI", "切角", "251D3A", "FFF0F0");
    a = clock("hour", 120, 87, 115, 148, "mono", 800, "outline");
    b = clock("minute", 278, 87, 115, 148, "mono", 800, "solid");
    a.skew = b.skew = -.22f;
    a.stroke = 3.4f;
    b.color = "#EC4462";
    date(188, 169, 18, 280, "yyyy / MM / dd").spacing = 4;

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

    preset("场景 阅读", "半页", "443835", "FFF7E4");
    clock("time", 200, 87, 87, 288, "serif", 350, "solid").italic = true;
    caption("lunar", 200, 159, 19, 330, "year").spacing = 2;

    preset("场景 通勤", "晴雨", "20334C", "F8FDFF");
    clock("time", 144, 79, 97, 243, "system", 700, "solid");
    date(144, 155, 19, 220, "M月d日 EEEE");
    caption("temp", 327, 67, 40, 100, "");
    caption("condition", 327, 115, 19, 102, "");
    caption("range", 327, 151, 17, 102, "");

    preset("场景 夜读", "月白", "342F4D", "F4EFD6");
    clock("time", 200, 103, 125, 348, "thin", 280, "solid").alpha = .88f;
  }
}
