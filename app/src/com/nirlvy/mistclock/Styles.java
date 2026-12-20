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

  private Layer display(String type,int x,int y,int size,int width,Finish finish) {
    Layer l=clock(type,x,y,size,width,finish.font,finish.weight,finish.key);
    finish.apply(l);
    return l;
  }

  private void compose() {
    Layer a;
    preset("小米 HyperOS", "晨光", "253348", "F8FCFF");
    d.fit="stretch";
    a=display("time",200,125,140,368,Finish.PLAIN);
    a.stretch=1.15f;
    date(88,26,19,92,"M月d日");
    caption("week",166,26,19,44,"EEE");
    caption("lunar",243,26,19,90,"");
    caption("weather",332,26,19,72,"");

    preset("华为 HarmonyOS", "墨迹", "232F49", "FAFBFF");
    a=display("time",134,104,105,232,Finish.PLAIN);
    a.font="thin";
    a.weight=265;
    a.stretch=1.37f;
    date(329,66,21,104,"M月d日");
    caption("week",329,103,17,98,"EEEE");
    caption("lunar",329,138,17,96,"");

    preset("荣耀 MagicOS", "折影", "193457", "F4F6FF");
    for(int i=0;i<2;i++){
      a=display(i==0?"hour":"minute",106+188*i,89,139,157,Finish.OUTLINE);
      a.stretch=1.19f;
    }
    date(158,181,18,100,"MM / dd");
    eng("week",257,181,17,92,"EEEE");

    preset("vivo OriginOS", "叠映", "372859", "FFF1FC");
    display("hour",106,65,120,150,Finish.FLOW);
    display("minute",294,147,120,150,Finish.FLOW);
    date(294,37,23,136,"M月d日");
    caption("week",294,74,17,121,"EEEE");
    caption("weather",106,157,24,118,"");

    preset("OPPO ColorOS", "拂晓", "123635", "F6FFFE");
    a=display("time",200,87,146,352,Finish.PLAIN);
    a.weight=740;
    a.stretch=1.18f;
    date(158,176,18,110,"M 月 d 日");
    caption("week",265,176,18,87,"EEEE");

    preset("一加 OxygenOS", "绯刻", "24232A", "FFFCF7");
    a=display("time",200,86,140,346,Finish.DUO);
    a.color="#FF4862";
    a.color2="#F5F8FF";
    a.stretch=1.15f;
    date(83,174,19,102,"M月d日");
    caption("week",172,174,19,54,"EEE");
    caption("weather",304,174,20,106,"");

    preset("苹果 iOS", "水晶", "233B64", "F5FBFF");
    d.fit="stretch";
    d.ink="light";
    a=display("time",200,123,158,380,Finish.GLASS);
    Finish.glassVariant(a,true);
    a.wide=1.08f;
    a.stretch=1;
    date(154,22,18,112,"MM/dd EEE ·");
    caption("lunar",252,22,18,78,"");

    preset("三星 One UI", "蓝调", "293F62", "EEF4FF");
    a=display("time",176,87,130,310,Finish.RELIEF);
    a.stretch=1.19f;
    date(84,176,18,104,"M月d日");
    caption("week",188,176,18,85,"EEEE");
    caption("weather",287,176,19,94,"");

    preset("谷歌 Pixel", "双色", "30223E", "FEF9FC");
    display("hour",116,56,110,145,Finish.DUO);
    a=display("minute",116,155,110,145,Finish.DUO);
    a.color2="#65427E";
    eng("week",287,64,27,123,"EEE");
    eng("date",287,105,20,128,"MMM d");
    caption("weather",287,149,20,120,"");
  }
}
