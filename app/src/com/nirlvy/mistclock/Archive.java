package com.nirlvy.mistclock;

import android.content.Context;
import android.graphics.BitmapFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * ZIP with a small, versioned manifest first. Never use an archive path as a destination. Only the
 * app's files directory contains the restored resources. Caller owns both streams. Run off the UI
 * thread, including preview reads.
 */
final class Archive {
  private Archive() {}

  private static final int MIB = 1024 * 1024, MANIFEST_LIMIT = 2 * MIB, TOTAL_LIMIT = 64 * MIB;
  private static final int ZIP_LIMIT = TOTAL_LIMIT + MIB;
  private static final int MAX_STYLES = 128, MAX_ASSETS = 128;
  // Private libraries may contain more designs. Keep the same byte and media budgets.
  static final int MAX_BACKUP_STYLES = 512;
  private static final String INDEX = "wushi.json", FOLDER = "assets/";
  private static final Set<String> BUILT_IN_FAMILIES = new HashSet<>();
  static {
    for (Design template : Styles.all()) BUILT_IN_FAMILIES.add(template.family);
  }

  static void write(Context c, OutputStream out, List<Design> styles, boolean privateBackup)
      throws IOException {
    checkCount(styles.size(), privateBackup);
    List<Design> copies = new ArrayList<>();
    Map<String, File> assets = new LinkedHashMap<>();
    byte[] index;
    try {
      for (Design original : styles) {
        Design d = Design.parse(original.json());
        if (!privateBackup) d = share(d, copies.size() + 1);
        else {
          d.wallpaper = source(c, assets, d.wallpaper, true);
          for (Design.Layer l : d.layers) l.fontFile = source(c, assets, l.fontFile, false);
          fallback(d);
        }
        copies.add(d);
      }
      rekey(copies);
      JSONArray designs = new JSONArray();
      for (Design d : copies) designs.put(new JSONObject(d.json()));
      JSONObject root =
          new JSONObject()
              .put("format", "wushi")
              .put("version", 1)
              .put("backup", privateBackup)
              .put("designs", designs);
      index = root.toString().getBytes(StandardCharsets.UTF_8);
    } catch (JSONException | RuntimeException ex) {
      throw new IOException("样式内容无效，请先检查设置", ex);
    }
    if (index.length > MANIFEST_LIMIT || assets.size() > MAX_ASSETS)
      throw new IOException("样式或素材过多，请分批导出");
    int left = TOTAL_LIMIT - index.length;
    // Finish the zip and release the deflater, but leave the document open.
    try (ZipOutputStream zip =
        new ZipOutputStream(
            new BufferedOutputStream(out) {
              @Override
              public void close() throws IOException {
                flush();
              }
            })) {
      zip.putNextEntry(new ZipEntry(INDEX));
      zip.write(index);
      zip.closeEntry();
      for (Map.Entry<String, File> entry : assets.entrySet()) {
        String key = entry.getKey();
        zip.putNextEntry(new ZipEntry(FOLDER + key));
        try (InputStream in = new FileInputStream(entry.getValue())) {
          left -= pump(in, zip, Math.min(left, limit(key)));
        }
        zip.closeEntry();
      }
    }
  }

  private static String source(Context c, Map<String, File> assets, String name, boolean photo)
      throws IOException {
    if (!Design.exists(c, name) || image(name) != photo) return "";
    File file = new File(c.getFilesDir(), name);
    if (!file.getCanonicalFile().getParentFile().equals(c.getFilesDir().getCanonicalFile()))
      throw new IOException("素材位置无效");
    if (file.length() < 1 || file.length() > limit(name)) throw new IOException("素材文件为空或过大");
    if (!assets.containsKey(name)) validateFile(file, photo);
    assets.put(name, file);
    return name;
  }

  // Start from a blank document, so new private fields are never copied by default.
  private static Design share(Design src, int number) {
    Design d = new Design();
    d.id = src.id;
    d.name = "分享样式 " + number;
    // Built-in family names drive the collapse rules. Never export a user-supplied family.
    d.family = BUILT_IN_FAMILIES.contains(src.family) ? src.family : "分享";
    d.width = src.width;
    d.height = src.height;
    d.desktopZoom = src.desktopZoom;
    d.contrast = src.contrast;
    d.dark = src.dark;
    d.light = src.light;
    d.ink = choice(src.ink, "auto", "light", "dark");
    d.fit = choice(src.fit, "contain", "stretch", "width");
    d.empty = choice(src.empty, "collapse", "reserve");
    d.rule = choice(src.rule, "none", "day", "night", "weekday", "weekend", "rain", "dry", "always");
    d.alt = src.alt;
    d.narrow = src.narrow;
    d.nightStart = src.nightStart;
    d.nightEnd = src.nightEnd;
    d.fahrenheit = src.fahrenheit;
    Map<String, String> groups = new HashMap<>();
    for (Design.Layer s : src.layers) {
      Design.Layer l = d.add(s.type, s.x, s.y, s.size);
      if (!s.group.isEmpty()) {
        if (!groups.containsKey(s.group)) groups.put(s.group, "group" + groups.size());
        l.group = groups.get(s.group);
      }
      l.spacing = s.spacing;
      l.stretch = s.stretch;
      l.wide = s.wide;
      l.angle = s.angle;
      l.alpha = s.alpha;
      l.stroke = s.stroke;
      l.shadow = s.shadow;
      l.shine = s.shine;
      l.blur = s.blur;
      l.gradient = s.gradient;
      l.maxWidth = s.maxWidth;
      l.lineSpacing = s.lineSpacing;
      l.skew = s.skew;
      l.weight = s.weight;
      l.locked = s.locked;
      l.hidden = s.hidden;
      l.italic = s.italic;
      l.color = s.color;
      l.color2 = s.color2;
      l.font = choice(s.font, "system", "round", "thin", "black", "mono", "serif", "condensed",
          "tall","matrix");
      l.material =
          choice(
              s.material,
              "solid",
              "glass",
              "liquid",
              "crystal",
              "duo",
              "flow",
              "relief",
              "elegant",
              "dots",
              "frost",
              "gradient",
              "outline",
              "neon",
              "metal",
              "photo");
      l.action = choice(s.action, "edit", "none", "clock", "calendar", "weather");
      l.when = choice(s.when, "always", "day", "night", "weekday", "weekend", "rain", "dry");
      l.anchor = choice(s.anchor, "center", "left", "right", "top", "bottom");
      l.locale =
          choice(s.locale, "", "en", "en-US", "en-GB", "zh", "zh-CN", "zh-TW", "ja-JP", "ko-KR",
              "de-DE", "fr-FR");
      // Date patterns may contain arbitrary literal text. Only retain built-in tokens.
      if (s.format.matches("[yYuMdDEeHhkmKsaL:/ ,.年月日时分秒\\n·丨周星期-]{0,64}")) l.format = s.format;
      else
        l.format =
            choice(
                s.format,
                "",
                "upper",
                "month",
                "sunday",
                "weekNo",
                "dayNo",
                "holiday",
                "day",
                "year",
                "festival",
                "auto",
                "today",
                "ganzhi",
                "zodiac",
                "offset",
                "diff",
                "cross",
                "text",
                "full",
                "hour",
                "three",
                "week",
                "rise",
                "set",
                "unit",
                "number",
                "next",
                "first",
                "left",
                "pm");
    }
    fallback(d);
    return d;
  }

  private static void fallback(Design d) {
    if (d.wallpaper.isEmpty() && ("photo".equals(d.ink) || "perchar".equals(d.ink))) d.ink = "auto";
    for (Design.Layer l : d.layers) {
      if (l.fontFile.isEmpty() && "import".equals(l.font)) l.font = "system";
      if (d.wallpaper.isEmpty() && "photo".equals(l.material)) l.material = "glass";
    }
  }

  private static String choice(String value, String def, String... allowed) {
    for (String option : allowed) if (option.equals(value)) return value;
    return def;
  }

  private static void checkCount(int count, boolean backup) throws IOException {
    int max = backup ? MAX_BACKUP_STYLES : MAX_STYLES;
    if (count < 1 || count > max) throw new IOException("一个文件可包含 1 至 " + max + " 个样式，请分批处理");
  }

  // Keep references only when both ends of a link were in this export.
  private static void rekey(List<Design> designs) throws IOException {
    Map<String, String> ids = new HashMap<>();
    for (Design d : designs) {
      String old = d.id;
      d.id = Design.uuid();
      if (!old.isEmpty() && ids.put(old, d.id) != null) throw new IOException("样式编号重复");
    }
    for (Design d : designs) {
      d.alt = ids.getOrDefault(d.alt, "");
      d.narrow = ids.getOrDefault(d.narrow, "");
      if (d.alt.isEmpty()) d.rule = "none";
    }
  }

  private static List<Design> parse(byte[] bytes) throws IOException, JSONException {
    JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
    if (!"wushi".equals(root.optString("format"))) throw new IOException("请选择雾时导出的 ZIP 文件");
    if (root.optInt("version") != 1) throw new IOException("不支持此备份版本，请更新应用");
    JSONArray designs = root.getJSONArray("designs");
    checkCount(designs.length(), root.optBoolean("backup", false));
    List<Design> out = new ArrayList<>();
    for (int i = 0; i < designs.length(); i++) {
      Design d = Design.parse(designs.getJSONObject(i).toString());
      if (d.name.trim().isEmpty()) d.name = "导入样式 " + (i + 1);
      for (Design.Layer l : d.layers) {
        // App packages and links need explicit selection on the destination device.
        l.target = "";
        l.action =
            choice(
                l.action, "edit", "clock", "calendar", "weather", "none");
      }
      out.add(d);
    }
    rekey(out);
    return out;
  }

  static void snapshot(InputStream in, File file) throws IOException {
    try (OutputStream out = new FileOutputStream(file)) {
      pump(in, out, ZIP_LIMIT);
    }
  }

  static List<Design> read(Context c, InputStream in, boolean includeAssets) throws IOException {
    return read(c, in, includeAssets, false);
  }

  static List<Design> importStyles(Context c, File snapshot) throws IOException {
    if (!snapshot.isFile()) throw new IOException("导入缓存已失效，请重新选择文件");
    try (InputStream in = new FileInputStream(snapshot)) {
      return read(c, in, true, true);
    }
  }

  private static List<Design> read(Context c, InputStream in, boolean includeAssets, boolean save)
      throws IOException {
    List<File> created = new ArrayList<>();
    boolean success = false;
    try {
      List<Design> styles;
      Map<String, String> assets = new HashMap<>();
      BudgetInput bounded = new BudgetInput(in);
      try (ZipInputStream zip = new ZipInputStream(bounded)) {
        ZipEntry first = zip.getNextEntry();
        if (first == null || !INDEX.equals(first.getName()))
          throw new IOException("请选择雾时导出的 ZIP 文件");
        ByteArrayOutputStream index = new ByteArrayOutputStream();
        int left = TOTAL_LIMIT - pump(zip, index, MANIFEST_LIMIT);
        styles = parse(index.toByteArray());
        for (Design d : styles) {
          d.wallpaper = destination(d.wallpaper, true, assets, includeAssets);
          for (Design.Layer l : d.layers)
            l.fontFile = destination(l.fontFile, false, assets, includeAssets);
          fallback(d);
        }
        if (assets.size() > MAX_ASSETS) throw new IOException("素材数量上限为 128");
        int files = 1 + assets.size();
        for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
          String entry = e.getName();
          if (!entry.startsWith(FOLDER)) throw new IOException("文件包含未知内容");
          String key = entry.substring(FOLDER.length());
          String target = assets.remove(key);
          if (target == null) throw new IOException("素材不在清单内或出现重复");
          int max = Math.min(left, limit(key));
          if (e.getSize() > max) throw new IOException("文件过大，请分批导入");
          if (includeAssets) {
            File f = new File(c.getFilesDir(), target);
            if (!f.createNewFile()) throw new IOException("无法创建素材文件");
            created.add(f);
            try (OutputStream dst = new FileOutputStream(f)) {
              left -= pump(zip, dst, max);
            }
            validateFile(f, image(key));
          } else {
            // Preview checks the package and CRC without creating any files.
            left -= pump(zip, null, max);
          }
        }
        if (!assets.isEmpty()) throw new IOException("部分素材缺失，请重新导出");
        bounded.finish(files);
      }
      // Only keep newly extracted files once the entire batch has been saved.
      if (save) Store.importStyles(c, styles);
      success = true;
      return styles;
    } catch (JSONException | RuntimeException | StackOverflowError ex) {
      throw new IOException("样式文件内容无效，请重新导出", ex);
    } catch (ZipException | EOFException ex) {
      throw new IOException("压缩包已损坏，请重新导出", ex);
    } finally {
      if (!success) for (File f : created) f.delete();
    }
  }

  private static String destination(
      String name, boolean photo, Map<String, String> files, boolean restore) throws IOException {
    if (name.isEmpty()) return "";
    if (!Design.asset(name) || image(name) != photo) throw new IOException("素材类型不符");
    if (!files.containsKey(name))
      files.put(name, restore ? Design.uuid() + name.substring(name.lastIndexOf('.')) : "");
    return files.get(name);
  }

  private static boolean image(String name) {
    return name.endsWith(".jpg") || name.endsWith(".png");
  }

  private static int limit(String key) {
    return image(key) ? 16 * MIB : 24 * MIB;
  }

  private static int pump(InputStream in, OutputStream out, int budget) throws IOException {
    byte[] buf = new byte[16384];
    int count = 0;
    for (int n; (n = in.read(buf)) != -1; ) {
      count += n;
      if (count > budget) throw new IOException("文件过大，请分批处理");
      if (out != null) out.write(buf, 0, n);
    }
    if (count == 0) throw new IOException("文件内容为空");
    return count;
  }

  private static void validateFile(File f, boolean photo) throws IOException {
    if (photo) {
      BitmapFactory.Options options = new BitmapFactory.Options();
      options.inJustDecodeBounds = true;
      try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
        BitmapFactory.decodeStream(in, null, options);
      }
      if (options.outWidth < 1
          || options.outHeight < 1
          || Math.max(options.outWidth, options.outHeight) > 16384
          || (long) options.outWidth * options.outHeight > 64_000_000
          || !("image/jpeg".equals(options.outMimeType) || "image/png".equals(options.outMimeType)))
        throw new IOException("壁纸无效或尺寸过大");
    } else {
      try (RandomAccessFile file = new RandomAccessFile(f, "r")) {
        int signature = file.readInt();
        int n = file.readUnsignedShort();
        if ((signature != 0x00010000 && signature != 0x4f54544f && signature != 0x74727565)
            || n < 1
            || n > 256) throw new IOException("需要有效的 TTF 或 OTF 字体");
        file.seek(12);
        boolean cmap = false, head = false;
        for (int i = 0; i < n; i++) {
          int tag = file.readInt();
          file.readInt();
          long start = Integer.toUnsignedLong(file.readInt()),
              size = Integer.toUnsignedLong(file.readInt());
          if (start + size > file.length()) throw new IOException("字体文件已损坏");
          if (tag == 0x636d6170) cmap = true;
          if (tag == 0x68656164) head = true;
        }
        if (!cmap || !head) throw new IOException("字体缺少必要的字形信息");
      }
    }
  }

  // ZipInputStream verifies each entry's CRC, but also accepts a stream cut
  // short before its central directory. Our format writes no ZIP comment.
  private static final class BudgetInput extends FilterInputStream {
    final byte[] tail = new byte[22];
    int size;

    BudgetInput(InputStream in) {
      super(in);
    }

    @Override
    public void close() {}

    @Override
    public int read() throws IOException {
      byte[] b = new byte[1];
      return read(b, 0, 1) == -1 ? -1 : b[0] & 255;
    }

    @Override
    public int read(byte[] b) throws IOException {
      return read(b, 0, b.length);
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
      int n = in.read(b, off, len);
      if (n > 0) {
        size += n;
        if (size > ZIP_LIMIT) throw new IOException("压缩包过大");
        int keep = Math.min(n, tail.length);
        System.arraycopy(tail, keep, tail, 0, tail.length - keep);
        System.arraycopy(b, off + n - keep, tail, tail.length - keep, keep);
      }
      return n;
    }

    void finish(int entries) throws IOException {
      byte[] buf = new byte[8192];
      while (read(buf, 0, buf.length) != -1) {
        /* consume central directory */
      }
      java.nio.ByteBuffer footer =
          java.nio.ByteBuffer.wrap(tail).order(java.nio.ByteOrder.LITTLE_ENDIAN);
      if (size < 22
          || footer.getInt(0) != 0x06054b50
          || footer.getShort(10) != entries
          || footer.getShort(20) != 0
          || footer.getInt(12) + (long) footer.getInt(16) != size - 22)
        throw new IOException("压缩包不完整，请重新导出");
    }
  }
}
