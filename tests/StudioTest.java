package com.nirlvy.mistclock;

import static org.junit.Assert.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.ArrayList;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "zh-rCN-w392dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class StudioTest {
  PreviewActivity a;
  ActivityController<PreviewActivity> controller;
  int width = 392, height = 820;

  @Before
  public void init() {
    controller = Robolectric.buildActivity(PreviewActivity.class).setup();
    a = controller.get();
    assertNotNull(a.canvas);
    a.mock =
        java.time.LocalDateTime.of(2026, 12, 20, 2, 11)
            .atZone(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli();
  }

  @After
  public void dispose() {
    if (!a.isDestroyed()) controller.pause().stop().destroy();
  }

  void render(String file) throws Exception {
    render(a.main, file);
  }

  void render(View v, String file) throws Exception {
    int x = a.px(width), y = a.px(height);
    for (int i = 0; i < 2; i++) {
      v.measure(
          View.MeasureSpec.makeMeasureSpec(x, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(y, View.MeasureSpec.EXACTLY));
      v.layout(0, 0, x, y);
    }
    Bitmap b = Bitmap.createBitmap(x, y, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.drawColor(Ui.BASE);
    v.draw(c);
    if (file != null)
      try (FileOutputStream stream = new FileOutputStream(file + ".png")) {
        b.compress(Bitmap.CompressFormat.PNG, 100, stream);
      }
    b.recycle();
  }

  void sheet(String file) throws Exception {
    Dialog dlg = ShadowDialog.getLatestDialog();
    assertTrue(dlg.isShowing());
    render(dlg.getWindow().getDecorView(), file);
    dlg.dismiss();
  }

  @Test
  public void open() throws Exception {
    a.sample = "晴 23°";
    a.rebuild(false);
    render("main");
    assertTrue(a.canvas.getHeight() > a.px(170));
    a.go(1);
    render("layers");
    a.go(2);
    render("type");
    a.go(3);
    render("settings");
    a.go(0);
    a.gridMenu();
    sheet("grid");
    a.addMenu();
    sheet("add");
    a.install();
    sheet("install");
    a.help();
    sheet("help");
    a.designMenu();
    sheet("library");
    a.paper();
    sheet("wall");
    a.samples();
    sheet("samples");
    a.licenses();
    sheet("licenses");
    a.preview();
    render("preview");
  }

  @Test
  public void reusableAndContrast() throws Exception {
    a.sample = "晴 23°";
    a.rebuild(false);
    int original = a.d.layers.size();
    Design clip = a.templates.get(1);
    int n = clip.layers.size();
    a.insertGroup(clip);
    assertEquals(original + n, a.d.layers.size());
    assertEquals(n, a.marked().size());
    assertFalse(a.selected().group.isEmpty());
    assertNotEquals(clip.layers.get(0).uid, a.selected().uid);
    a.preview();
    a.comparePapers();
    sheet("papers");
    a.compareEdit();
    sheet("comparison");
    a.restore(a.past, a.future);
    assertEquals(original, a.d.layers.size());
    Design dest = clip.copy();
    String family = dest.family;
    float x = dest.layers.get(0).x;
    a.borrowInto(dest, a.d, false);
    assertEquals(family, dest.family);
    assertEquals(x, dest.layers.get(0).x, .01f);
    assertEquals(a.d.dark, dest.dark);
    assertEquals(a.d.light, dest.light);
  }

  @Test public void selectGlassOnXiaomiKeepsCalendarAndWeather() throws Exception {
    a.load(a.templates.get(0));
    a.go(2);
    render("finishes");
    String before=a.d.json();
    ArrayList<View> tiles=new ArrayList<>();
    a.content.findViewsWithText(tiles,"外观 玻璃",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
    assertEquals(1,tiles.size());
    tiles.get(0).performClick();
    render("xiaomi-glass");
    assertEquals("glass",a.selected().material);
    assertEquals("auto",a.selected().color);
    assertEquals("tall",a.selected().font);
    Design original=Design.parse(before);
    assertEquals(5,a.d.layers.size());
    for(int i=1;i<5;i++){
      Design.Layer layer=a.d.layers.get(i);
      assertEquals(original.layers.get(i).uid,layer.uid);
      assertEquals(original.layers.get(i).y,layer.y,0);
      assertFalse(RectF.intersects(a.canvas.art.bounds(layer),a.canvas.art.bounds(a.selected())));
    }
    a.undo.performClick();
    assertEquals(before,a.d.json());
  }

  @Test public void glassVariantPreservesEditsAndCanBeUndone() throws Exception {
    a.load(a.templates.get(0));
    Finish.GLASS.apply(a.selected());
    a.selected().wide=1.14f;
    a.selected().stretch=.96f;
    a.selected().color="#B3DAFF";
    a.go(2);
    render(null);
    String before=a.d.json();
    a.scroll.scrollTo(0,125);
    int y=a.scroll.getScrollY();
    assertTrue(y>0);
    for(String variant:new String[]{"iOS · 液态","HyperOS · 柔光"}){
      ArrayList<View> toggles=new ArrayList<>();
      a.content.findViewsWithText(toggles,variant,View.FIND_VIEWS_WITH_TEXT);
      assertEquals(1,toggles.size());
      toggles.get(0).performClick();
      assertTrue(toggles.get(0).isSelected());
      assertEquals(y,a.scroll.getScrollY());
      int edits=a.past.size();
      toggles.get(0).performClick();
      assertEquals(edits,a.past.size());
      render(null);
      ArrayList<View> after=new ArrayList<>();
      a.content.findViewsWithText(after,variant,View.FIND_VIEWS_WITH_TEXT);
      assertSame(toggles.get(0),after.get(0));
      assertEquals(y,a.scroll.getScrollY());
      assertEquals(variant.startsWith("iOS")?"liquid":"glass",a.selected().material);
      assertEquals(1.14f,a.selected().wide,.0001f);
      assertEquals(.96f,a.selected().stretch,.0001f);
      assertEquals("#B3DAFF",a.selected().color);
    }
    assertEquals(before,a.d.json());
    a.undo.performClick();
    assertEquals("liquid",a.selected().material);
  }

  @Test public void glassWidthSliderKeepsHeightAtTheWidthLimit() {
    a.load(a.templates.get(0));
    Design.Layer l=a.selected();
    Finish.GLASS.apply(l);
    for(int cap:new int[]{368,245}){
      l.maxWidth=cap;
      l.wide=1.26f;
      RectF initial=a.art(a.d).bounds(l);
      a.resizeWidth(l,1.36f);
      RectF wider=a.art(a.d).bounds(l);
      assertTrue(wider.width()>initial.width()+12);
      assertEquals(initial.height(),wider.height(),.5f);
      a.resizeWidth(l,.8f);
      assertEquals(initial.height(),a.art(a.d).bounds(l).height(),.5f);
    }
  }

  @Test
  public void dragTimeHandlesIndependentlyAndUndo() throws Exception {
    a.go(0);
    render(null);
    SceneView canvas=a.canvas;
    Design.Layer l=a.selected();
    l.maxWidth=241;
    render(null);
    canvas.art=a.art(a.d);
    RectF initial=canvas.art.bounds(l);
    RectF box=canvas.box(l);
    drag(box.right,box.centerY(),24,0);
    render(null);
    RectF wider=canvas.art.bounds(l);
    assertTrue(initial+" → "+wider+" scale="+canvas.scale+" width="+l.wide+" x="+l.x,wider.width()>initial.width()+30);
    assertEquals(initial.height(),wider.height(),.5f);
    box=canvas.box(l);
    drag(box.centerX(),box.bottom,0,11);
    render(null);
    RectF taller=canvas.art.bounds(l);
    assertEquals(wider.width(),taller.width(),.5f);
    assertTrue(taller.height()>wider.height()+8);
    a.undo.performClick();
    render(null);
    assertEquals(wider,canvas.art.bounds(a.selected()));
    a.undo.performClick();
    assertEquals(241,a.selected().maxWidth,.01f);
    assertEquals(1,a.selected().wide,.01f);
  }

  private void drag(float x,float y,float dx,float dy){
    SceneView canvas=a.canvas;
    float scale=canvas.scale;
    long t=android.os.SystemClock.elapsedRealtime();
    for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP}){
      boolean down=action==MotionEvent.ACTION_DOWN;
      MotionEvent e=MotionEvent.obtain(t,t+(down?0:100),action,canvas.x0+(x+(down?0:dx))*scale,
          canvas.y0+(y+(down?0:dy))*scale,0);
      canvas.onTouchEvent(e);
      e.recycle();
    }
  }

  @Test
  public void edit() throws Exception {
    a.go(0);
    render(null);
    float z = a.canvas.scale;
    float x = a.canvas.x0 + 200 * z, y = a.canvas.y0 + 130 * z;
    long t = android.os.SystemClock.elapsedRealtime();
    a.canvas.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0));
    a.canvas.onTouchEvent(
        MotionEvent.obtain(t, t + 100, MotionEvent.ACTION_MOVE, x + z * 37, y + z * 19, 0));
    a.canvas.onTouchEvent(
        MotionEvent.obtain(t, t + 200, MotionEvent.ACTION_UP, x + z * 37, y + z * 19, 0));
    assertEquals(240f, a.selected().x, .1f);
    a.undo.performClick();
    assertEquals(200f, a.selected().x, .1f);
    a.redo.performClick();
    assertEquals(240f, a.selected().x, .1f);
    a.splitTime(a.selected());
    assertEquals("hour", a.selected().type);
    a.splitTime(a.selected());
    assertEquals("h1", a.selected().type);
    a.load(a.templates.get(2));
    a.addLayer("time");
    a.d.name = "Test-A";
    Store.save(a, a.d);
    String id = a.d.id;
    a.d.name = "Test-B";
    Store.save(a, a.d);
    assertEquals("Test-B", Store.get(a, id).name);
    assertEquals("Test-A", Store.history(a, id).get(0).name);
    for (String f : PreviewActivity.FILTERS) {
      a.filter = f;
      a.go(0);
      render(null);
    }
    for (String type : Design.TYPES) {
      Design d = new Design();
      d.add(type, 200, 106, 40);
      a.d = d;
      a.first();
      for (int i = 0; i <= 3; i++) {
        a.inspector = i;
        a.go(2);
      }
    }
    for (Design d : a.templates) {
      assertEquals(d.json(), Design.parse(d.json()).json());
    }
  }

  @Test
  @Config(qualifiers = "zh-rCN-w320dp-h620dp-xhdpi")
  public void small() throws Exception {
    width = 320;
    height = 590;
    render("small");
    a.go(2);
    render("smallprops");
    assertTrue(a.bottom.getBottom() <= a.px(height));
    a.settings();
    a.sizeMenu();
    sheet("smallmenu");
  }

  @Test
  @Config(qualifiers = "zh-rCN-w820dp-h390dp-land-xhdpi")
  public void rotate() throws Exception {
    width = 650;
    height = 335;
    render("wide");
    assertTrue(a.top.isShown());
    assertTrue(a.scroll.getHeight() >= a.px(145));
    assertTrue(a.bottom.getBottom() <= a.px(height));
  }
}
