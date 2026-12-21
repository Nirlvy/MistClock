package com.nirlvy.mistclock;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="zh-rCN-w400dp-h860dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EditorRegressionTest {
  private ActivityController<PreviewActivity> controller;
  private PreviewActivity a;

  @Before public void start() {
    controller = Robolectric.buildActivity(PreviewActivity.class).setup();
    a = controller.get();
  }

  @After public void stop() {
    if (!a.isDestroyed()) controller.pause().stop().destroy();
  }

  private void flush() throws Exception {
    PreviewActivity.IO.submit(() -> {}).get(15, TimeUnit.SECONDS);
    shadowOf(Looper.getMainLooper()).idle();
  }

  private View find(View node, String label) {
    if (label.contentEquals(String.valueOf(node.getContentDescription())) ||
        node instanceof TextView && label.contentEquals(((TextView) node).getText())) return node;
    if (node instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) node;
      for (int i=0; i<group.getChildCount(); i++) {
        View hit = find(group.getChildAt(i), label);
        if (hit != null) return hit;
      }
    }
    return null;
  }

  private void press(View parent, String name) {
    View node = find(parent, name);
    assertNotNull(name, node);
    while (!node.isClickable() && node.getParent() instanceof View) node = (View) node.getParent();
    assertTrue(name, node.performClick());
  }

  private void menu(String item) {
    press(ShadowDialog.getLatestDialog().getWindow().getDecorView(), item);
  }

  @Test public void shareUsesSelectedSnapshotAfterRecreation() throws Exception {
    Design selected = Styles.all().get(1);
    selected.desktopZoom = 117;
    Store.save(a, selected);
    a.filter = "我的";
    a.go(0);
    assertTrue(find(a.content, "模板 " + selected.family + " " + selected.name).performLongClick());
    menu("导出分享文件");
    flush();
    assertEquals(Intent.ACTION_CREATE_DOCUMENT, shadowOf(a).getNextStartedActivityForResult().intent.getAction());
    controller.recreate();
    a = controller.get();
    assertNotNull(a.pendingZip);
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    Uri uri = Uri.parse("content://local.test/share.zip");
    shadowOf(a.getContentResolver()).registerOutputStream(uri, bytes);
    a.onActivityResult(a.ZIP, Activity.RESULT_OK, new Intent().setData(uri));
    flush();
    assertNull(a.pendingZip);
    Design result = Archive.read(a,new ByteArrayInputStream(bytes.toByteArray()),true).get(0);
    assertEquals(117,result.desktopZoom);
    assertEquals(4,result.layers.size());
    assertEquals("thin",result.layers.get(0).font);
    assertEquals("clock",result.layers.get(0).action);
    assertEquals("calendar",result.layers.get(1).action);
    assertNotEquals(selected.name,result.name);
  }

  @Test public void cancelledOrLostSelectionNeverFallsBackToCanvas() throws Exception {
    a.exportZip(Collections.singletonList(a.d),false);
    flush();
    PendingZip cached = a.pendingZip;
    assertNotNull(cached);
    a.onActivityResult(a.ZIP, Activity.RESULT_CANCELED, null);
    assertNull(a.pendingZip);
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    Uri uri = Uri.parse("content://local.test/discarded.zip");
    shadowOf(a.getContentResolver()).registerOutputStream(uri, bytes);
    assertThrows(IOException.class, () -> cached.write(a, uri));
    a.onActivityResult(a.ZIP, Activity.RESULT_OK, new Intent().setData(uri));
    flush();
    assertEquals(0,bytes.size());
  }

  @Test public void largeBackupAndPrivateShareKeepLimitsAndLinks() throws Exception {
    List<Design> source = new ArrayList<>();
    Design base=Styles.all().get(0);
    for(int i=0;i<129;i++) {
      Design d=base.copy();d.id="style-"+i;d.name="test-"+i;
      source.add(d);
    }
    source.get(0).alt=source.get(128).id;
    source.get(0).rule="dry";
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    Archive.write(a,out,source,true);
    List<Design> read=Archive.read(a,new ByteArrayInputStream(out.toByteArray()),true);
    assertEquals(129,read.size());
    assertEquals(read.get(128).id,read.get(0).alt);
    assertEquals("dry",read.get(0).rule);
    Store.importStyles(a,read);
    List<Design> saved=Store.all(a);
    assertEquals(129,saved.size());
    assertEquals("test-0",saved.get(0).name);
    assertEquals(saved.get(128).id,saved.get(0).alt);
    assertThrows(IOException.class,()->Store.importStyles(a,read));
    assertEquals(129,Store.all(a).size());
    assertThrows(IOException.class,()->Archive.write(a,new ByteArrayOutputStream(),source,false));
    a.exportZip(Collections.nCopies(Archive.MAX_BACKUP_STYLES+1,base),true);
    flush();
    assertNull(a.pendingZip);
    assertNull(shadowOf(a).getNextStartedActivityForResult());
  }

  @Test public void publicShareKeepsPresetAlignmentButDropsPrivateLabels() throws Exception {
    Design base=Styles.all().get(0);
    base.name="私人名";
    base.layers.get(4).hidden=true;
    Design custom=base.copy();
    custom.family="私人分类";
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    Archive.write(a,out,Arrays.asList(base,custom),false);
    List<Design> styles=Archive.read(a,new ByteArrayInputStream(out.toByteArray()),false);
    assertEquals(base.family,styles.get(0).family);
    assertNotEquals(base.name,styles.get(0).name);
    assertEquals("分享",styles.get(1).family);
    assertEquals(124,ThemeWriter.portable(a,styles.get(0),true).layers.get(1).x,0);
  }

  @Test public void recreationKeepsPreviewAndUndoRedo() {
    a.go(2);
    a.inspector=3;
    a.mock=1797859327000L;
    a.sample="小雨 10°";
    a.change(()->a.selected().x=112);
    a.change(()->a.selected().x=130);
    a.restore(a.past,a.future);
    controller.recreate();
    a=controller.get();
    assertEquals(112,a.selected().x,0);
    assertEquals(3,a.inspector);
    assertEquals(1797859327000L,a.mock);
    assertEquals("小雨 10°",a.sample);
    a.restore(a.future,a.past);
    assertEquals(130,a.selected().x,0);
    a.restore(a.past,a.future);
    a.restore(a.past,a.future);
    assertEquals(200,a.selected().x,0);
  }

  @Test public void lockedCalendarAndRepeatedFinishAreNonDestructive() {
    for (Design template : a.templates) {
      a.load(template);
      a.go(2);
      for (Design.Layer layer : a.d.layers) if (Design.clock(layer.type)) {
        a.select(layer,false);
        a.rebuild(false);
        String before=a.d.json();
        int undo=a.past.size();
        for (Finish finish : Finish.values()) if(finish.selected(layer))
          press(a.content,"外观 "+finish.label);
        assertEquals(template.name,before,a.d.json());
        assertEquals(undo,a.past.size());
      }
    }
    a.load(a.templates.get(0));
    Design.Layer date=a.d.layers.get(1);
    date.locked=true;
    a.select(date,false);
    a.go(2);
    press(a.content,"内容与点击");
    String before=a.d.json();
    press(a.content,"显示格式");menu("月历（周一开始）");
    assertEquals(88,date.x,0);assertEquals(26,date.y,0);
    assertEquals("month",date.format);
    press(a.content,"显示格式");menu("月日");
    assertEquals(before,a.d.json());
  }

  @Test public void glassUsesAvailableRoomWithoutClippingTheStack() {
    for(Design template:a.templates) {
      a.load(template);
      a.first();
      for(Design.Layer item:a.d.layers) if(Design.clock(item.type)) a.multi.add(item.uid);
      a.chooseFinish(Finish.PLAIN);
      a.chooseFinish(Finish.GLASS);
      Art draw=a.art(a.d);
      ThemeWriter.Frame frame=new ThemeWriter.Frame(a.d);
      List<android.graphics.RectF> clocks=new ArrayList<>();
      for(Design.Layer l:a.d.layers) if(Design.clock(l.type)) {
        android.graphics.RectF b=draw.bounds(l);
        assertTrue(template.name,frame.y+frame.sy*b.top>=0);
        assertTrue(template.name,frame.y+frame.sy*b.bottom<=ThemeWriter.H);
        for(android.graphics.RectF q:clocks) assertFalse(template.name,android.graphics.RectF.intersects(b,q));
        clocks.add(b);
        if(template==a.templates.get(0)) assertEquals(1.16f,l.stretch,.001f);
      }
    }
  }

  @Test public void resizeIsReversibleAndRespectsAllAnchors() {
    String[] anchors={"left","right","top","bottom","center"};
    for(int i=0;i<anchors.length;i++)a.d.layers.get(i).anchor=anchors[i];
    Design before=a.d.copy();
    a.resizeTo(500,202);
    assertEquals(200,a.selected().x,.001f);
    assertEquals(188,a.d.layers.get(1).x,.001f);
    assertEquals(26,a.d.layers.get(2).y,.001f);
    assertEquals(16,a.d.layers.get(3).y,.001f);
    assertEquals(415,a.d.layers.get(4).x,.001f);
    a.resizeTo(400,212);
    a.d=Styles.all().get(0);
    for(int i=0;i<4;i++) {a.resizeTo(400,100);a.resizeTo(400,212);}
    for(int i=0;i<a.d.layers.size();i++) {
      Design.Layer now=a.d.layers.get(i), prior=before.layers.get(i);
      assertEquals(prior.x,now.x,.002f);
      assertEquals(prior.y,now.y,.002f);
      assertEquals(prior.size,now.size,.002f);
    }
  }

  @Test public void splitKeepsBuiltInTimePatterns() {
    a.mock=java.time.LocalDateTime.of(2026,12,21,21,22,7)
        .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    for(String pattern:a.formats("time")[0].split("\\|",-1)) {
      a.load(a.templates.get(0));
      a.selected().format=pattern;
      Data values=a.data(a.d);
      String original=values.text(a.selected());
      a.splitTime(a.selected());
      StringBuilder result=new StringBuilder();
      float y=a.selected().y;
      for(Design.Layer part:a.d.layers) if(Design.clock(part.type)) {
        if(part.y>y) result.append("\n");
        result.append(values.text(part));
      }
      assertEquals(pattern,original,result.toString());
    }
    a.load(a.templates.get(0));a.selected().format="HH:mm 'custom'";
    String before=a.d.json();
    a.splitTime(a.selected());
    assertEquals(before,a.d.json());
  }
}
