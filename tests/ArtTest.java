package com.nirlvy.mistclock;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.*;
import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "zh-rCN-w392dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ArtTest {
  private static final long NOW = instant(2026, 12, 20, 2, 11);

  private static long instant(int y, int mon, int day, int hour, int min) {
    return LocalDateTime.of(y, mon, day, hour, min)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli();
  }

  private static void png(Bitmap bmp, File f) throws Exception {
    try (FileOutputStream out = new FileOutputStream(f)) {
      assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, out));
    }
  }

  @Test
  public void templates() throws Exception {
    Context c = RuntimeEnvironment.getApplication();
    List<Design> designs = Styles.all();
    assertEquals(9,designs.size());
    HashSet<String> names = new HashSet<>();
    int cols = 4, rows = (designs.size() + cols - 1) / cols, w = 400, h = 212;
    Bitmap collage = Bitmap.createBitmap(cols * w, rows * h, Bitmap.Config.ARGB_8888);
    Canvas paper = new Canvas(collage);
    List<String> issues = new ArrayList<>();
    for (int variant = 0; variant < 3; variant++) {
      int id = 0;
      boolean bright = variant != 1;
      for (Design design : designs) {
        if (variant == 0) assertTrue(names.add(design.name));
        Design d = Design.parse(design.json());
        long now =
            variant == 0
                ? NOW
                : variant == 1 ? instant(2026, 10, 5, 23, 59) : instant(2027, 11, 25, 10, 8);
        Data values = new Data(c, d, now);
        values.sampleWeather = variant == 1 ? "" : "多云 -12°";
        Art art = new Art(c, d, values, bright);
        RectF sky = new RectF(0, 0, w, h);
        ArrayList<RectF> boxes = new ArrayList<>();
        for (Design.Layer layer : d.layers) {
          if (!art.visible(layer)) continue;
          RectF bounds = art.bounds(layer);
          if (!sky.contains(bounds)) issues.add(d.name + " overflow " + layer.type + " " + bounds);
          for (RectF prev : boxes)
            if (RectF.intersects(prev, bounds))
              issues.add(d.name + " clash " + layer.type + " " + prev + " vs " + bounds);
          boxes.add(bounds);
        }
        Bitmap bitmap = Art.image(c, d, values, bright, w, h, false);
        assertEquals(0, bitmap.getPixel(0, 0));
        assertEquals(0, bitmap.getPixel(w - 1, h - 1));
        assertFalse(boxes.isEmpty());
        int save = paper.save();
        paper.translate((id % cols) * w, (id / cols) * h);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(
            bright
                ? (id % 2 + id / cols % 2 == 1 ? 0xffe0e5f0 : 0xfff7e6e1)
                : (id % 2 + id / cols % 2 == 1 ? 0xff192533 : 0xff231d30));
        paper.drawRect(0, 0, w, h, p);
        paper.drawBitmap(bitmap, 0, 0, null);
        paper.restoreToCount(save);
        if (id == 0 && variant == 0)
          png(Art.image(c, d, values, bright, 1000, 530, false), new File("picker.png"));
        id++;
      }
      png(collage, new File("styles" + variant + ".png"));
    }
    System.out.println("Art: " + designs.size() + " templates x 3. Bounds conflicts: " + issues);
    assertTrue(issues.toString(), issues.isEmpty());
  }

  @Test
  public void tallClockHasTransparentCountersAndIndependentDigits() throws Exception {
    Context c=RuntimeEnvironment.getApplication();
    Design d=Styles.all().get(6);
    Design.Layer time=d.layers.get(0);
    assertEquals("tall",time.font);
    assertEquals("liquid",time.material);
    Data values=new Data(c,d,instant(2026,10,26,2,8));
    Art art=new Art(c,d,values,false);
    Bitmap sample=Bitmap.createBitmap(1000,530,Bitmap.Config.ARGB_8888);
    Canvas out=new Canvas(sample);
    out.scale(2.5f,2.5f);
    Paint sky=new Paint();
    sky.setShader(new LinearGradient(60,15,320,180,new int[]{0xff91a9bc,0xffb1a2bc,0xff628eba},
        null,Shader.TileMode.CLAMP));
    out.drawRect(0,0,400,212,sky);
    art.paint(out,false);
    png(sample,new File("crystal.png"));
    Bitmap digits=Bitmap.createBitmap(1200,300,Bitmap.Config.ARGB_8888);
    Canvas grid=new Canvas(digits);
    grid.drawColor(0xff5276a5);
    for(int i=0;i<10;i++){
      Bitmap b=art.cell(time,String.valueOf(i),114,218,180,300);
      assertEquals(0,b.getPixel(0,0));
      grid.drawBitmap(b,i*120-30,0,null);
      if(i==0){
        assertEquals(0,Color.alpha(b.getPixel(90,150)));
        int alpha=Color.alpha(b.getPixel(58,150));
        assertTrue("translucent stem "+alpha,alpha>30 && alpha<190);
      }
    }
    png(digits,new File("numbers.png"));
  }

  @Test
  public void referenceGlassHasClearCountersSoftStemsAndBrightRims() {
    Context c=RuntimeEnvironment.getApplication();
    Design d=Styles.all().get(0);
    Design.Layer time=d.layers.get(0);
    Finish.GLASS.apply(time);
    Data data=new Data(c,d,instant(2026,10,26,2,8));
    for(boolean liquid:new boolean[]{false,true}){
      Finish.glassVariant(time,liquid);
      for(boolean lightPaper:new boolean[]{false,true}){
        Art art=new Art(c,d,data,lightPaper);
        Bitmap zero=art.cell(time,"0",100,200,318,696);
        assertEquals(0,Color.alpha(zero.getPixel(159,348)));
        int start=-1,end=-1,maxAlpha=0;
        for(int x=0;x<159;x++){
          int alpha=Color.alpha(zero.getPixel(x,348));
          if(alpha>75){
            if(start<0)start=x;
            end=x;
            maxAlpha=Math.max(maxAlpha,alpha);
          }
        }
        assertTrue("narrow digit "+start+".."+end,start>45 && end-start>28);
        int center=zero.getPixel((start+end)/2,348);
        assertTrue("visible wallpaper "+Integer.toHexString(center),
            Color.alpha(center)>65 && Color.alpha(center)<190);
        assertTrue("lit rim "+maxAlpha,maxAlpha>Color.alpha(center)+32);
        assertTrue(Color.blue(center)>155);
        if(lightPaper)assertTrue("ice tint "+Integer.toHexString(center),Color.red(center)>=165);
      }
    }
    time.color="#672113";
    assertEquals(0xff672113,new Art(c,d,data,true).ink(time));
  }

  @Test
  public void liquidClockStemsStayUpright() {
    Context context=RuntimeEnvironment.getApplication();
    Design d=Styles.all().get(0);
    Design.Layer l=d.layers.get(0);
    Finish.GLASS.apply(l);
    Finish.glassVariant(l,true);
    Art art=new Art(context,d,new Data(context,d,instant(2026,10,26,4,8)),true);
    for(String value:new String[]{"0","8","7"}){
      Bitmap b=art.cell(l,value,100,200,318,696);
      int min=b.getWidth()*2,max=0;
      for(int row:new int[]{230,261,407,447,500,522}){
        if(value.equals("7")&&row<500)continue;
        int left=0,right=b.getWidth()-1;
        while(left<right&&Color.alpha(b.getPixel(left,row))<90)left++;
        while(right>left&&Color.alpha(b.getPixel(right,row))<90)right--;
        assertTrue(right>left);
        min=Math.min(min,left+right);
        max=Math.max(max,left+right);
      }
      assertTrue(value+" axis drift "+(max-min)*.5f,max-min<=2);
    }
  }

  @Test
  public void compactAndDrag() {
    Context c = RuntimeEnvironment.getApplication();
    Design d = Styles.all().get(0);
    Data values = new Data(c, d, NOW);
    values.sampleWeather = "";
    Art a = new Art(c, d, values, true);
    Design.Layer date = d.layers.get(1);
    RectF before = a.bounds(date);
    assertTrue(before.centerX() > date.x);
    assertTrue(a.fixPositions());
    assertEquals(before.centerX(), date.x, .01f);
    assertFalse(a.fixPositions());
    assertEquals(before, new Art(c, d, values, true).bounds(date));
    date.x += 8;
    assertEquals(before.centerX() + 8, new Art(c, d, values, true).bounds(date).centerX(), .01f);
  }

  @Test
  public void launcherIcon() {
    Context c = RuntimeEnvironment.getApplication();
    android.graphics.drawable.Drawable icon = c.getDrawable(R.drawable.ic_clock);
    assertTrue(icon instanceof android.graphics.drawable.AdaptiveIconDrawable);
    android.graphics.drawable.AdaptiveIconDrawable adaptive =
        (android.graphics.drawable.AdaptiveIconDrawable) icon;
    if (android.os.Build.VERSION.SDK_INT >= 33) assertNotNull(adaptive.getMonochrome());
    assertNotNull(adaptive.getForeground());
    assertNotNull(adaptive.getBackground());
    Bitmap b = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888);
    Canvas panel = new Canvas(b);
    icon.setBounds(0, 0, 144, 144);
    icon.draw(panel);
    assertTrue(Color.alpha(b.getPixel(72, 72)) > 230);
    assertTrue(Color.blue(b.getPixel(72, 72)) > 150);
  }

  @Test
  public void localInkAndMask() throws Exception {
    Context c = RuntimeEnvironment.getApplication();
    Bitmap split = Bitmap.createBitmap(800, 424, Bitmap.Config.ARGB_8888);
    Canvas page = new Canvas(split);
    page.drawColor(Color.WHITE);
    Paint p = new Paint();
    p.setColor(Color.BLACK);
    page.drawRect(400, 0, 800, 424, p);
    File f = new File(c.getFilesDir(), "art-test-reference.png");
    png(split, f);
    try {
      Design d = new Design();
      d.wallpaper = f.getName();
      d.ink = "photo";
      Design.Layer left = d.add("hour", 100, 106, 110), right = d.add("minute", 300, 106, 110);
      Data data = new Data(c, d, NOW);
      Art a = new Art(c, d, data, true);
      assertEquals(Color.parseColor(d.dark), a.ink(left));
      assertEquals(Color.parseColor(d.light), a.ink(right));
      d.layers.clear();
      Design.Layer full = d.add("time", 200, 106, 110);
      full.font = "round";
      full.weight = 680;
      d.ink = "perchar";
      for (String kind :
          new String[] {
            "solid", "glass", "frost", "gradient", "outline", "neon", "metal", "photo"
          }) {
        full.material = kind;
        Bitmap widget = Art.image(c, d, data, true, 800, 424, false);
        assertEquals(0, widget.getPixel(3, 3));
        assertEquals(0, widget.getPixel(404, 418));
        int opaque = 0;
        for (int x = 0; x < 800; x += 4)
          for (int y = 0; y < 424; y += 4) if (Color.alpha(widget.getPixel(x, y)) > 96) opaque++;
        assertTrue(kind, opaque > 150);
        if (kind.equals("glass"))
          png(Art.image(c, d, data, true, 800, 424, true), new File("split.png"));
      }
      full.alpha = .25f;
      Bitmap translucent = Art.image(c, d, data, true, 800, 424, false);
      for (int x = 0; x < 800; x += 10)
        for (int y = 0; y < 424; y += 10) assertTrue(Color.alpha(translucent.getPixel(x, y)) <= 65);
      full.hidden = true;
      Bitmap empty = Art.image(c, d, data, true, 800, 424, false);
      assertTrue(empty.sameAs(Bitmap.createBitmap(800, 424, Bitmap.Config.ARGB_8888)));
    } finally {
      f.delete();
    }
  }
}
