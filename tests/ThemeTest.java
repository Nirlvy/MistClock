package com.nirlvy.mistclock;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.w3c.dom.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="zh-rCN")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ThemeTest {
  Context c=RuntimeEnvironment.getApplication();

  Map<String,byte[]> unpack(byte[] bytes) throws Exception {
    Map<String,byte[]> result=new HashMap<>();
    try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(bytes))) {
      for(ZipEntry e;(e=zip.getNextEntry())!=null;) {
        assertFalse(e.getName().contains(".."));
        assertNull(result.put(e.getName(),zip.readAllBytes()));
      }
    }
    return result;
  }

  Document xml(byte[] bytes) throws Exception {
    return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
  }

  @Test public void allTemplatesAreSelfContained() throws Exception {
    assertEquals(24,Styles.all().size());
    for(Design d:Styles.all()) {
      String title="雾时 <&> "+d.name;
      String before=d.json();
      Map<String,byte[]> outer=unpack(new ThemeWriter(c,true).build(title,d,null));
      assertEquals(before,d.json());
      assertEquals(3,outer.size());
      assertEquals(title,xml(outer.get("description.xml")).getElementsByTagName("title").item(0).getTextContent());
      byte[] pic=outer.get("preview/preview_clock_2x4_0.png");
      assertEquals(948,BitmapFactory.decodeByteArray(pic,0,pic.length).getWidth());
      Map<String,byte[]> inner=unpack(outer.get("clock_2x4"));
      Document doc=xml(inner.get("manifest.xml"));
      assertEquals("clock",doc.getDocumentElement().getTagName());
      assertEquals("awesome",doc.getDocumentElement().getAttribute("type"));
      assertTrue(d.name,doc.getElementsByTagName("Image").getLength()>0);
      assertEquals(d.layers.stream().anyMatch(l->Design.weather(l.type))?1:0,
          doc.getElementsByTagName("ContentProviderBinder").getLength());
      assertEquals(d.name.equals("字节")?"1000":"60000",doc.getDocumentElement().getAttribute("update_interval"));
    }
  }

  @Test public void preservesLiveWeatherAndClockWithoutPrivateData() throws Exception {
    Design d=Styles.all().get(0);
    d.city="PrivateLocation";
    d.wallpaper="myprivate.jpg";
    d.layers.get(0).fontFile="private.ttf";
    d.layers.get(0).target="https://private.example";
    d.layers.get(1).hidden=true;
    Map<String,byte[]> entries=unpack(unpack(new ThemeWriter(c,true).build("A",d,null)).get("clock_2x4"));
    String xml=new String(entries.get("manifest.xml"),"UTF-8");
    assertFalse(xml.contains("M月d日"));
    for(String part:new String[]{"int(#minute%10)","int(#hour24%10)","int(#minute/10)","int(#hour24/10)"})
      assertTrue(xml.contains(part));
    assertTrue(xml.contains("content://weather/weatherData/4/"));
    assertTrue(xml.contains("com.miui.weather2.ActivityWeatherMain"));
    assertFalse(xml.contains("23°"));
    assertFalse(xml.contains("PrivateLocation"));
    assertFalse(xml.contains("private"));
    for(int i=0;i<10;i++)assertTrue(entries.containsKey("ws1_"+i+".png"));
    assertEquals(12,entries.size());
  }

  @Test public void conditionalLayoutAndEscaping() throws Exception {
    Design d=new Design();
    d.add("custom",200,100,44).format="HH:mm\"/><Injected a=\"";
    Design alt=Styles.all().get(0);
    d.rule="night";
    d.add("hour",100,50,39).when="rain";
    for(String t:Design.TYPES) if(Design.weather(t))d.add(t,22,40,15);
    Map<String,byte[]> inner=unpack(unpack(new ThemeWriter(c,false).build("B",d,alt)).get("clock_2x4"));
    Document doc=xml(inner.get("manifest.xml"));
    assertEquals(0,doc.getElementsByTagName("Injected").getLength());
    assertEquals(1,doc.getElementsByTagName("ContentProviderBinder").getLength());
    assertTrue(doc.getElementsByTagName("Variable").getLength()>=14);
    assertTrue(new String(inner.get("manifest.xml"),"UTF-8").contains("#hour24"));
  }

  @Test public void refusesEmptyOrUnsupportedExport() {
    Design d=new Design();
    assertThrows(IOException.class,()->new ThemeWriter(c,true).build("empty",d,null));
    d.add("time",100,50,70).hidden=true;
    assertThrows(IOException.class,()->new ThemeWriter(c,true).build("hidden",d,null));
    assertThrows(IOException.class,()->new ThemeWriter(c,true).build("",Styles.all().get(0),null));
  }

  @Test public void debugIsOptInAndClearsImmediately() {
    try(org.robolectric.android.controller.ActivityController<PreviewActivity> life=
        Robolectric.buildActivity(PreviewActivity.class).setup()){
      ThemePanel panel=new ThemePanel(life.get());
      panel.event("ignored");
      assertEquals("",panel.report());
      assertFalse(Store.prefs(c).contains("themeEvents"));
      panel.setDebug(true);
      panel.event("recorded");
      assertTrue(new ThemePanel(life.get()).report().contains("recorded"));
      panel.setDebug(false);
      panel.event("late");
      assertEquals("",panel.report());
      assertFalse(Store.prefs(c).contains("themeEvents"));
    }
  }

  @Test public void noAppWidgetOrService() throws Exception {
    PackageInfo info=c.getPackageManager().getPackageInfo(c.getPackageName(),
        PackageManager.GET_RECEIVERS|PackageManager.GET_SERVICES|PackageManager.GET_PERMISSIONS);
    assertEquals("com.nirlvy.mistclock",info.packageName);
    assertTrue(info.services==null||info.services.length==0);
    assertTrue(info.receivers==null||info.receivers.length==0);
    assertTrue(info.requestedPermissions==null||info.requestedPermissions.length==0);
  }
}
