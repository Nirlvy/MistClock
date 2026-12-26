package com.nirlvy.mistclock;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.RectF;
import com.nirlvy.mistclock.Design.Layer;
import java.io.*;
import java.time.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.w3c.dom.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="zh-rCN")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ThemeRegressionTest {
  private final Context c=RuntimeEnvironment.getApplication();

  private Map<String,byte[]> unpack(byte[] data) throws Exception {
    Map<String,byte[]> files=new LinkedHashMap<>();
    try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(data))) {
      for(ZipEntry e;(e=z.getNextEntry())!=null;)
        assertNull(files.put(e.getName(),z.readAllBytes()));
    }
    return files;
  }

  private Map<String,byte[]> clock(Design d) throws Exception {
    return unpack(unpack(new ThemeWriter(c,true).build("test",d,null)).get("clock_2x4"));
  }

  private Document xml(Design d) throws Exception {
    return DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(new ByteArrayInputStream(clock(d).get("manifest.xml")));
  }

  private Element first(Document doc,String name) {
    return (Element)doc.getElementsByTagName(name).item(0);
  }

  private Data frame(Design d,int month,int day,int hour) {
    Data data=new Data(c,d,LocalDateTime.of(2026,month,day,hour,22,7)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
    data.sampleWeather=SampleWeather.DEFAULT;
    return data;
  }

  @Test public void calendarFieldsStayDistinctAndDynamic() throws Exception {
    Design d=new Design();
    Layer l=d.add("date",200,106,17);
    for(String f:new String[]{"month","sunday"}) {
      l.format=f;
      Document doc=xml(d);
      assertEquals("49",first(doc,"Array").getAttribute("count"));
      String value=first(doc,"Text").getAttribute("textExp");
      assertTrue(value.contains(f.equals("month")?"一二三四五六日":"日一二三四五六"));
      assertTrue(value.contains("#date"));
      assertTrue(first(doc,"Var").getAttribute("expression").contains("#day_of_week"));
    }
    l.format="holiday";
    assertTrue(first(xml(d),"Text").getAttribute("textExp").contains("@ws_shifts"));
    l.format="weekNo";
    assertTrue(first(xml(d),"Text").getAttribute("textExp").contains("formatDate('D'"));
    l.type="year";
    for(String[] pair:new String[][]{{"","YYA年"},{"ganzhi","YY年"},{"zodiac","A年"},{"day","ee日"}}) {
      l.format=pair[0];
      assertEquals(pair[1],first(xml(d),"DateTime").getAttribute("format"));
    }
    l.type="week";l.format="upper";
    assertTrue(first(xml(d),"Text").getAttribute("textExp").contains("SUNMON"));
    l.locale="en-US";l.format="EEEE";
    assertTrue(first(xml(d),"Text").getAttribute("textExp").contains("Wednesday"));
    l.type="term";l.format="";
    assertTrue(first(xml(d),"Text").getAttribute("textExp").contains("还有"));
    l.format="today";
    assertEquals("t",first(xml(d),"DateTime").getAttribute("format"));
    l.type="lunar";l.format="auto";
    String exp=first(xml(d),"Text").getAttribute("textExp");
    assertTrue(exp.contains("除夕") && exp.contains("中秋节") && exp.contains("formatDate('t'"));
  }

  @Test public void zoneConditionsUseThatLayersCivilDayAndTime() throws Exception {
    Design d=new Design();
    Layer clock=d.add("time",200,90,50);
    clock.zone="Pacific/Kiritimati";clock.when="night";
    Layer caption=d.add("zone",200,35,18);
    caption.zone=clock.zone;caption.when="weekend";caption.format="diff";
    Document manifest=xml(d);
    Element datetime=first(manifest,"DateTime");
    assertEquals("'Pacific/Kiritimati'",datetime.getAttribute("timeZoneId"));
    assertTrue(((Element)datetime.getParentNode()).getAttribute("visibility").contains("#ws_z0_hour"));
    Element label=first(manifest,"Text");
    assertTrue(label.getAttribute("textExp").contains("#ws_z0_diff"));
    assertTrue(((Element)label.getParentNode()).getAttribute("visibility").contains("#ws_z0_weekday"));
    caption.format="cross";
    assertTrue(first(xml(d),"Text").getAttribute("textExp").contains("#ws_z0_shift"));
    caption.type="m1";
    assertEquals("int(#ws_z0_minute/10)",first(xml(d),"Text").getAttribute("textExp"));
    d.zone="UTC";
    d.add("colon",180,100,32);
    assertTrue(clock(d).containsKey("ws3_p58.png"));
    assertEquals("345",ThemeTime.offsetExpression(ZoneOffset.ofHoursMinutes(5,45).getRules()));
    String transitions=ThemeTime.offsetExpression(ZoneId.of("America/New_York").getRules());
    assertTrue(transitions.contains("lt(#time_sys,"+Instant.parse("2026-03-08T07:00:00Z").toEpochMilli()+"),-300,"));
    assertTrue(transitions.contains("lt(#time_sys,"+Instant.parse("2026-11-01T06:00:00Z").toEpochMilli()+"),-240,"));
    clock.zone="UTC' + 'bad";
    assertThrows(IOException.class,()->xml(d));
  }

  @Test public void quotedSecondsAndInvisibleFieldsDoNotWakeTheClock() throws Exception {
    Design d=new Design();
    Layer l=d.add("date",120,45,16);
    for(String pattern:new String[]{"HH:mm:ss","ss 's'","HH:mm.SSS","HH:mm ''ss"}) {
      l.format=pattern;
      assertTrue(ThemeFields.needsSeconds(l));
      assertEquals("1000",xml(d).getDocumentElement().getAttribute("update_interval"));
    }
    l.format="HH:mm 'seconds'";
    assertFalse(ThemeFields.needsSeconds(l));
    Layer second=d.add("second",200,100,46);
    second.alpha=0;
    assertFalse(ThemeFields.needsSeconds(second));
    assertEquals("60000",xml(d).getDocumentElement().getAttribute("update_interval"));
    second.alpha=1;second.format="mm";
    assertFalse(ThemeFields.needsSeconds(second));
  }

  @Test public void completeSamplesDriveRainRulesAndThreeDayForecast() {
    Design d=Styles.all().get(0), other=Styles.all().get(1);
    Store.save(c,other);
    d.alt=other.id;
    Data sample=frame(d,1,1,4);
    for(String weather:SampleWeather.EXAMPLES) {
      sample.sampleWeather=weather;
      for(String rule:new String[]{"rain","dry"}) {
        d.rule=rule;
        boolean wet=weather.contains("雨");
        boolean expected=!weather.isEmpty() && ("rain".equals(rule)==wet);
        assertEquals(weather+rule,expected,Store.effective(c,d,400,sample)!=d);
      }
      if(weather.isEmpty())continue;
      assertFalse(SampleWeather.text(weather,"wind","",false).isEmpty());
      assertEquals(3,SampleWeather.text(weather,"forecast","three",false).split("  ").length);
      assertTrue(SampleWeather.text(weather,"forecast","",false).startsWith("明天 "));
    }
    Layer f=d.add("forecast",200,150,17);
    f.format="three";
    String expression=new ThemeFields().weather(f);
    for(int i=1;i<=3;i++)assertTrue(expression.contains("temperature_range_"+i));
  }

  @Test public void onlyExplicitlyRemovedWeatherMovesTheCaptionRow() {
    Design d=Styles.all().get(0);
    Layer weather=d.layers.get(4);
    assertEquals(88,ThemeWriter.portable(c,d,true).layers.get(1).x,0);
    for(boolean hidden:new boolean[]{true,false}) {
      weather.hidden=hidden;
      weather.alpha=hidden?1:0;
      Art editor=new Art(c,d,frame(d,1,1,2),true);
      float x=editor.bounds(d.layers.get(1)).centerX();
      assertEquals(124,x,0);
      assertEquals(x,ThemeWriter.portable(c,d,true).layers.get(1).x,0);
      assertEquals(88,d.layers.get(1).x,0);
    }
    d.layers.get(1).locked=true;
    assertEquals(88,ThemeWriter.portable(c,d,true).layers.get(1).x,0);
  }

  @Test public void desktopTextHasStableSizeAndLeavesSourceTypographyAlone() {
    Design original=Styles.all().get(0);
    Layer date=original.layers.get(1);
    date.format="yyyy年M月d日";date.font="import";date.fontFile="a.ttf";
    date.skew=-.3f;date.italic=true;date.spacing=4;date.stroke=2;
    String before=original.json();
    Design d=ThemeWriter.portable(c,original,true);
    Layer exported=d.layers.get(1);
    assertEquals(before,original.json());
    assertEquals("system",exported.font);
    assertFalse(exported.italic);
    assertEquals(0,exported.skew,0);
    assertEquals(0,exported.spacing,0);
    float fit=new Art(c,d,frame(d,1,1,2),true).scale(exported);
    assertTrue(fit<1);
    assertEquals(fit,new Art(c,d,frame(d,12,28,2),true).scale(exported),0);
  }

  @Test public void rowPositionsAreIndependentOfClockValueAndTransparentPadding() throws Exception {
    Design d=Styles.all().get(0);
    Layer l=d.layers.get(0);
    Finish.DUO.apply(l);
    l.spacing=12;
    DigitLayout row=new Art(c,d,frame(d,1,1,0),true).digitLayout(l);
    float before=row.slots.get(0).x;
    assertEquals(-before,row.slots.get(4).x,.001f);
    assertTrue(row.slots.get(3).secondary(l));
    assertFalse(row.slots.get(2).secondary(l));
    l.skew=-.6f;
    DigitLayout tilted=new Art(c,d,frame(d,1,1,11),true).digitLayout(l);
    assertTrue(tilted.cellWidth>row.cellWidth);
    assertEquals(row.width,tilted.width,.001f);
    for(Finish finish:new Finish[]{Finish.FLOW,Finish.RELIEF}) {
      finish.apply(l);l.gradient=0;
      Map<String,byte[]> images=clock(d);
      assertNotNull(images.get("ws1_8.png"));
      assertNotNull(images.get("ws1_at4_8.png"));
      assertFalse(Arrays.equals(images.get("ws1_8.png"),images.get("ws1_at4_8.png")));
    }
  }

  @Test public void frameCheckIncludesExportZoomRotationAndFit() {
    Design d=Styles.all().get(0);
    Layer l=d.layers.get(0);
    Finish.GLASS.apply(l);
    Art art=new Art(c,d,frame(d,1,1,2),true);
    assertTrue(new ThemeWriter.Frame(d).clipped(d,art).isEmpty());
    d.desktopZoom=106;
    assertTrue(new ThemeWriter.Frame(d).clipped(d,art).contains(l.description()));
    d.desktopZoom=100;d.fit="width";
    assertTrue(new ThemeWriter.Frame(d).clipped(d,art).contains(l.description()));
    d.fit="stretch";l.angle=90;
    assertTrue(new ThemeWriter.Frame(d).clipped(d,art).contains(l.description()));
  }

  @Test public void differentAppsDoNotCompeteForOneTap() throws Exception {
    for(Design d:Styles.all()) {
      Document manifest=xml(d);
      NodeList list=manifest.getElementsByTagName("Button");
      assertEquals(d.layers.size(),list.getLength());
      for(int i=0;i<list.getLength();i++) {
        Element a=(Element)list.item(i);
        RectF area=area(a);
        assertTrue(area.width()>0 && area.height()>0);
        area.inset(.01f,.01f);
        for(int j=0;j<i;j++) {
          Element b=(Element)list.item(j);
          if(!target(a).equals(target(b)))assertFalse(d.name,RectF.intersects(area,area(b)));
        }
      }
    }
  }

  @Test public void exclusiveShortcutsUseTheWholeLayerInEachState() throws Exception {
    for (String[] rules : new String[][] {{"day","night"}, {"weekday","weekend"}, {"rain","dry"}}) {
      Design d = new Design();
      Layer first = d.add("date", 200, 80, 20);
      first.maxWidth = 160;
      first.action = "clock";
      first.when = rules[0];
      RectF alone = area(first(xml(d), "Button"));
      Layer second = first.copy();
      second.uid = Design.uuid();
      second.action = "calendar";
      second.when = rules[1];
      d.layers.add(second);
      NodeList buttons = xml(d).getElementsByTagName("Button");
      assertEquals(2, buttons.getLength());
      for (int i = 0; i < 2; i++)
        assertEquals(rules[i], alone, area((Element) buttons.item(i)));
      if (!"rain".equals(rules[0])) {
        second.zone = "Pacific/Kiritimati";
        buttons = xml(d).getElementsByTagName("Button");
        assertFalse(RectF.intersects(area((Element) buttons.item(0)), area((Element) buttons.item(1))));
      }
    }
  }

  @Test public void weatherRulesAndForecastRespectAvailableRows() throws Exception {
    Design d = new Design();
    d.add("date", 200, 45, 18).when = "rain";
    d.add("date", 200, 45, 18).when = "dry";
    Layer forecast = d.add("forecast", 200, 110, 16);
    forecast.format = "three";
    Document manifest = xml(d);
    assertEquals("weatherRows", first(manifest, "ContentProviderBinder").getAttribute("countName"));
    NodeList dates = manifest.getElementsByTagName("DateTime");
    assertEquals(2, dates.getLength());
    for (int i = 0; i < 2; i++) {
      String visible = ((Element) dates.item(i).getParentNode()).getAttribute("visibility");
      assertTrue(visible, visible.contains("#weatherRows") && visible.contains("len(@ws_description_0)"));
    }
    String exp = first(manifest, "Text").getAttribute("textExp");
    for (int i = 1; i <= 3; i++) assertTrue(exp, exp.contains("gt(#weatherRows," + i + ")"));
    forecast.format = "";
    exp = first(xml(d), "Text").getAttribute("textExp");
    assertTrue(exp, exp.contains("gt(#weatherRows,1)"));
    assertFalse(exp.contains("temperature_range_2"));
  }

  private static String target(Element e) {
    return ((Element)e.getElementsByTagName("IntentCommand").item(0)).getAttribute("package");
  }

  private static RectF area(Element e) {
    float x=Float.parseFloat(e.getAttribute("x")),y=Float.parseFloat(e.getAttribute("y"));
    return new RectF(x,y,x+Float.parseFloat(e.getAttribute("w")),y+Float.parseFloat(e.getAttribute("h")));
  }
}
