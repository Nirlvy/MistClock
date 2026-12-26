package com.nirlvy.mistclock;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import java.io.*;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "zh-rCN-w392dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ArchiveTest {
  private Context c;
  private Design main, night;
  private File wallpaper, font;

  @Before
  public void prepare() throws Exception {
    c = RuntimeEnvironment.getApplication();
    wallpaper = new File(c.getFilesDir(), "original.jpg");
    font = new File(c.getFilesDir(), "user.ttf");
    Bitmap img = Bitmap.createBitmap(20, 25, Bitmap.Config.ARGB_8888);
    img.eraseColor(Color.CYAN);
    try (FileOutputStream stream = new FileOutputStream(wallpaper)) {
      assertTrue(img.compress(Bitmap.CompressFormat.JPEG, 95, stream));
    }
    try (InputStream in = c.getAssets().open("mist_clock.ttf")) {
      Files.write(font.toPath(), in.readAllBytes());
    }
    main = new Design();
    main.name = "我的上海";
    main.family = "上海";
    main.id = "main";
    main.city = "上海";
    main.zone = "Asia/Shanghai";
    main.wallpaper = wallpaper.getName();
    main.ink = "perchar";
    main.photoZoom = 1.4f;
    main.photoX = .3f;
    Design.Layer l = main.add("time", 191, 122, 76);
    l.color = "#FFDDEE";
    l.label = "上海";
    l.uid = "secret";
    l.zone = main.zone;
    l.font = "import";
    l.fontFile = font.getName();
    l.material = "photo";
    l.action = "url";
    l.target = "https://example.org/secret";
    l.group = "secretGroup";
    l.format = "HH:mm";
    l = main.add("date", 193, 58, 18);
    l.format = "M月d日";
    l.group = "secretGroup";
    l.action = "app";
    l.target = "com.secret.myapp";
    l = main.add("custom", 250, 90, 19);
    l.format = "'上海' HH:mm";
    l.city = "上海";
    night = main.copy();
    night.id = "small";
    night.name = "夜晚";
    night.layers.get(0).action = "clock";
    main.alt = "small";
    main.rule = "night";
    main.narrow = "small";
    night.narrow = "external";
  }

  private byte[] write(boolean backup, Design... designs) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    Archive.write(c, out, Arrays.asList(designs), backup);
    return out.toByteArray();
  }

  private List<Design> read(byte[] bytes, boolean confirmed) throws IOException {
    return Archive.read(c, new ByteArrayInputStream(bytes), confirmed);
  }

  private Set<String> files() {
    return new HashSet<>(Arrays.asList(c.getFilesDir().list()));
  }

  @Test public void failedLibraryCommitRollsBackBatchAndOnlyItsNewAssets() throws Exception {
    Design previous = Styles.all().get(0);
    Store.save(c, previous);
    SharedPreferences store = Store.lib(c);
    Map<String, ?> before = store.getAll();
    Set<String> originals = files();
    File snapshot = PendingZip.temporaryFile(c, "imports");
    Files.write(snapshot.toPath(), write(true, main, night));

    // A failed disk write can still leave the edited preferences visible in memory.
    ClassLoader loader = getClass().getClassLoader();
    Context unavailable = new ContextWrapper(c) {
      @Override public SharedPreferences getSharedPreferences(String name, int mode) {
        return (SharedPreferences) Proxy.newProxyInstance(loader, new Class[]{SharedPreferences.class},
            (proxy, method, args) -> {
              if (!"edit".equals(method.getName())) return method.invoke(store, args);
              SharedPreferences.Editor editor = store.edit();
              return Proxy.newProxyInstance(loader, new Class[]{SharedPreferences.Editor.class},
                  (p, m, a) -> {
                    if ("commit".equals(m.getName())) {
                      editor.apply();
                      return false;
                    }
                    Object value = m.invoke(editor, a);
                    return value == editor ? p : value;
                  });
            });
      }
    };
    IOException error = assertThrows(IOException.class, () -> Archive.importStyles(unavailable, snapshot));
    assertTrue(error.getMessage().contains("保存"));
    assertEquals(originals, files());
    assertEquals(before.keySet(), store.getAll().keySet());
    assertEquals(before, store.getAll());
    List<Design> imported = Archive.importStyles(c, snapshot);
    assertEquals(3, Store.all(c).size());
    assertEquals(imported.get(1).id, Store.get(c, imported.get(0).id).alt);
    assertTrue(Design.exists(c, imported.get(0).wallpaper));
    assertTrue(Design.exists(c, imported.get(0).layers.get(0).fontFile));
  }

  private static List<String> entries(byte[] bytes) throws IOException {
    List<String> result = new ArrayList<>();
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      for (ZipEntry e; (e = zip.getNextEntry()) != null; ) result.add(e.getName());
    }
    return result;
  }

  @Test
  public void publicStylesKeepBothGlassVariantsAndAllClockFinishes() throws Exception {
    for(Finish finish:Finish.values()){
      Design d=Styles.all().get(0);
      Design.Layer l=d.layers.get(0);
      finish.apply(l);
      for(int i=0;i<(finish==Finish.GLASS?2:1);i++){
        if(i==1)Finish.glassVariant(l,true);
        Design.Layer copy=read(write(false,d),false).get(0).layers.get(0);
        assertEquals(l.material,copy.material);
        assertEquals(l.font,copy.font);
        assertEquals(l.wide,copy.wide,.0001f);
      }
    }
  }

  @Test
  public void shareIsPrivateAndKeepsGeometry() throws Exception {
    String before = main.json();
    byte[] bytes = write(false, main);
    assertEquals(Collections.singletonList("wushi.json"), entries(bytes));
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      zip.getNextEntry();
      String contents = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
      for (String denied :
          new String[] {
            "上海", "Shanghai", "secret", "example.org", "original.jpg", "user.ttf", "small"
          }) assertFalse(denied, contents.contains(denied));
    }
    Set<String> files = files();
    Design restored = read(bytes, true).get(0);
    assertEquals(files, files());
    assertEquals(before, main.json());
    assertNotEquals(main.id, restored.id);
    assertEquals("", restored.wallpaper);
    assertEquals("auto", restored.ink);
    assertEquals("", restored.alt);
    assertEquals("none", restored.rule);
    assertEquals("", restored.narrow);
    Design.Layer t = restored.layers.get(0);
    assertEquals(191, t.x, 0);
    assertEquals(76, t.size, 0);
    assertEquals("#FFDDEE", t.color);
    assertEquals("HH:mm", t.format);
    assertEquals("system", t.font);
    assertEquals("glass", t.material);
    assertEquals("edit", t.action);
    assertEquals("", t.target);
    assertEquals(t.group, restored.layers.get(1).group);
    assertEquals("M月d日", restored.layers.get(1).format);
    assertEquals("", restored.layers.get(2).format);
  }

  @Test
  public void multiStyleRoundTripPreviewAndAssetDeduplication() throws Exception {
    byte[] bytes = write(true, main, night);
    assertEquals(3, entries(bytes).size());
    Set<String> before = files();
    List<Design> preview = read(bytes, false);
    assertEquals(2, preview.size());
    assertEquals(before, files());
    assertEquals("", preview.get(0).wallpaper);
    assertEquals("system", preview.get(0).layers.get(0).font);
    List<Design> restored = read(bytes, true);
    Design d = restored.get(0), second = restored.get(1);
    assertEquals(before.size() + 2, files().size());
    assertEquals(main.city, d.city);
    assertEquals(main.zone, d.zone);
    assertEquals(main.name, d.name);
    assertEquals(main.ink, d.ink);
    assertEquals(main.photoZoom, d.photoZoom, 0);
    assertNotEquals(main.id, d.id);
    assertNotEquals(night.id, second.id);
    assertEquals(second.id, d.alt);
    assertEquals(second.id, d.narrow);
    assertEquals("night", d.rule);
    assertEquals("", second.narrow);
    assertEquals("edit", d.layers.get(0).action);
    assertEquals("", d.layers.get(0).target);
    assertEquals("edit", d.layers.get(1).action);
    assertEquals("", d.layers.get(1).target);
    assertEquals("clock", second.layers.get(0).action);
    assertEquals(main.layers.get(2).format, d.layers.get(2).format);
    assertNotEquals("original.jpg", d.wallpaper);
    assertEquals(d.wallpaper, second.wallpaper);
    assertTrue(Design.exists(c, d.wallpaper));
    byte[] pixels = Files.readAllBytes(new File(c.getFilesDir(), d.wallpaper).toPath());
    assertEquals(25, BitmapFactory.decodeByteArray(pixels, 0, pixels.length).getHeight());
    String fontName = d.layers.get(0).fontFile;
    assertTrue(Design.exists(c, fontName));
    assertEquals(fontName, second.layers.get(0).fontFile);
    File restoredFont = new File(c.getFilesDir(), fontName);
    assertArrayEquals(Files.readAllBytes(font.toPath()), Files.readAllBytes(restoredFont.toPath()));
    assertNotNull(new Typeface.Builder(restoredFont).build());
    Design again = read(bytes, true).get(0);
    assertNotEquals(d.id, again.id);
    assertNotEquals(d.wallpaper, again.wallpaper);
  }

  @Test
  public void missingOriginalAssetsRecoverAsPortableTemplate() throws Exception {
    assertTrue(font.delete());
    assertTrue(wallpaper.delete());
    Design d = read(write(true, main), true).get(0);
    assertEquals("auto", d.ink);
    assertEquals("system", d.layers.get(0).font);
    assertEquals("", d.wallpaper);
    assertEquals("glass", d.layers.get(0).material);
  }

  @Test
  public void sharedStylesSupportNonSeekableStorageAndBuiltInFormats() throws Exception {
    Design style = new Design();
    style.add("date", 50, 42, 12).format = "MMMM d, yyyy";
    style.add("date", 160, 90, 19).format = "sunday";
    style.add("lunar", 290, 30, 22).format = "first";
    style.add("alarm", 230, 134, 18).format = "left";
    style.add("aqi", 110, 170, 23).format = "pm";
    style.add("custom", 330, 180, 22).format = "HH\nmm";
    byte[] bytes = write(false, style);
    try (InputStream stream =
        new FilterInputStream(new ByteArrayInputStream(bytes)) {
          @Override
          public int available() {
            return 0;
          }

          @Override
          public boolean markSupported() {
            return false;
          }

          @Override
          public int read(byte[] b, int off, int len) throws IOException {
            return super.read(b, off, Math.min(13, len));
          }
        }) {
      Design after = Archive.read(c, stream, true).get(0);
      for (int i = 0; i < style.layers.size(); i++)
        assertEquals(style.layers.get(i).format, after.layers.get(i).format);
    }
  }

  private byte[] pack(Design d, String... extras) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream z = new ZipOutputStream(bytes)) {
      JSONObject root =
          new JSONObject()
              .put("version", 1)
              .put("format", "wushi")
              .put("designs", new JSONArray().put(new JSONObject(d.json())));
      z.putNextEntry(new ZipEntry("wushi.json"));
      z.write(root.toString().getBytes(StandardCharsets.UTF_8));
      z.closeEntry();
      for (String file : extras) {
        z.putNextEntry(new ZipEntry(file));
        if (file.equals("assets/original.jpg")) z.write(Files.readAllBytes(wallpaper.toPath()));
        else z.write(new byte[100]);
        z.closeEntry();
      }
    }
    return bytes.toByteArray();
  }

  private void reject(byte[] bytes) throws Exception {
    Set<String> before = files();
    byte[] original = Files.readAllBytes(wallpaper.toPath());
    try {
      read(bytes, true);
      fail("Damaged archive accepted");
    } catch (IOException expected) {
      assertNotNull(expected.getMessage());
    }
    assertEquals(before, files());
    assertArrayEquals(original, Files.readAllBytes(wallpaper.toPath()));
  }

  @Test
  public void corruptedOrUnexpectedResourcesRollback() throws Exception {
    byte[] archive = write(true, main, night);
    reject(new byte[] {1, 2, 3});
    reject(Arrays.copyOf(archive, archive.length - 5));
    reject(Arrays.copyOf(archive, archive.length / 2));
    reject(pack(main));
    reject(pack(main, "assets/original.jpg"));
    reject(pack(main, "assets/original.jpg", "assets/user.ttf"));
    reject(pack(main, "assets/original.jpg", "assets/not_declared.png"));
    reject(pack(main, "assets/original.jpg", "assets/sub/subfile.jpg"));
    Design fake = main.copy();
    fake.wallpaper = "user.ttf";
    reject(pack(fake, "assets/user.ttf"));
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream z = new ZipOutputStream(bytes)) {
      z.putNextEntry(new ZipEntry("wushi.json"));
      z.write(new byte[2 * 1024 * 1024 + 1]);
      z.closeEntry();
    }
    reject(bytes.toByteArray());
  }

  @Test
  public void rejectRepeatedIdsAndEmptyBackup() throws Exception {
    try {
      write(true, main, main);
      fail("ambiguous ids");
    } catch (IOException expected) {
    }
    try {
      write(false);
      fail("empty");
    } catch (IOException expected) {
    }
    main.id = "";
    night.id = "";
    List<Design> restored = read(write(false, main, night), true);
    assertNotEquals(restored.get(0).id, restored.get(1).id);
  }

  @Test
  public void backupCityStaysPrivateAcrossShareAndPersistsInBackup() throws Exception {
    main.city = "";
    main.backupCity = "巢湖 · 安徽 · 中国";
    assertEquals("", read(write(false, main), true).get(0).backupCity);
    assertEquals(main.backupCity, read(write(true, main), true).get(0).backupCity);
    assertEquals(main.backupCity, Design.parse(main.json()).backupCity);
  }
}
