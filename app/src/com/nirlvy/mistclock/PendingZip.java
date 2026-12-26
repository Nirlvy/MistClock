package com.nirlvy.mistclock;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import java.io.*;
import java.util.List;

/** Private snapshots keep picker results and confirmations tied to the selected archive. */
final class PendingZip {
  private final File file;
  final int count;
  private final long length;

  private PendingZip(File file, int count, long length) {
    this.file = file;
    this.count = count;
    this.length = length;
  }

  static File temporaryFile(Context context, String directory) throws IOException {
    File dir = new File(context.getCacheDir(), directory);
    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("无法准备临时文件");
    File[] files = dir.listFiles();
    long old = System.currentTimeMillis() - 86400000L;
    if (files != null)
      for (File f : files)
        if (f.getName().endsWith(".zip") && f.lastModified() < old) f.delete();
    File f = new File(dir, Design.uuid() + ".zip");
    if (!f.createNewFile()) throw new IOException("无法创建临时文件");
    return f;
  }

  static PendingZip prepare(Context context, List<Design> designs, boolean backup) throws IOException {
    File f = temporaryFile(context, "exports");
    boolean ready = false;
    try {
      try (OutputStream out = new FileOutputStream(f)) {
        Archive.write(context, out, designs, backup);
      }
      ready = true;
      return new PendingZip(f, designs.size(), f.length());
    } finally {
      if (!ready) f.delete();
    }
  }

  void save(Bundle state) {
    state.putString("zipFile", file.getName());
    state.putInt("zipCount", count);
    state.putLong("zipLength", length);
  }

  static PendingZip restore(Context context, Bundle state) {
    String name = state.getString("zipFile", "");
    if (!name.matches("[0-9a-f-]{36}\\.zip")) return null;
    return new PendingZip(new File(new File(context.getCacheDir(), "exports"), name),
        state.getInt("zipCount"), state.getLong("zipLength"));
  }

  void discard() {
    file.delete();
  }

  void write(Context context, Uri uri) throws IOException {
    // Open the source before opening the destination in truncating mode.
    try {
      if (length <= 0 || file.length() != length)
        throw new IOException("导出缓存已失效，请重新选择作品");
      try (InputStream in = new FileInputStream(file);
          OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
        if (out == null) throw new IOException("无法打开目标文件");
        byte[] buffer = new byte[32768];
        long written = 0;
        for (int n; (n = in.read(buffer)) != -1; ) {
          out.write(buffer, 0, n);
          written += n;
        }
        if (written != length) throw new IOException("文件未写完，请重新导出");
      }
    } finally {
      discard();
    }
  }
}
