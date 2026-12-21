package com.nirlvy.mistclock;

import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicBoolean;

/** One explicit user action creates one new public download. No background component. */
final class ThemePanel {
  static final int LOG=707;
  private static final String DEBUG="themeDebug", EVENTS="themeEvents";
  private static final String LAST_FILE="lastThemeFile", LAST_TITLE="lastThemeTitle";
  private static final AtomicBoolean busy=new AtomicBoolean();
  private final PreviewActivity ui;
  private final SharedPreferences prefs;

  ThemePanel(PreviewActivity ui) {
    this.ui=ui;
    prefs=ui.prefs();
  }

  void options() {
    Design d=ui.d.copy();
    Design alt="none".equals(d.rule)?null:Store.get(ui,d.alt);
    if(!"none".equals(d.rule)&&alt==null) {ui.toast("请先设置自动换版目标或关闭换版");return;}
    boolean light=ui.lightPaper();
    Ui.Sheet s=ui.new Sheet("导出小米主题");
    ImageView v=ui.add(s.body,new ImageView(ui),Ui.F,132);
    Design preview=ThemeWriter.portable(ui,d,light);
    Art art=ui.art(preview);
    TextView edge=ui.note(s.body,"");
    Runnable refresh=()->{
      v.setImageBitmap(ThemeWriter.thumbnail(preview,art,light,760));
      java.util.Set<String> clipped=new ThemeWriter.Frame(preview).clipped(preview,art);
      edge.setText(clipped.isEmpty() ? "当前预览在 4×2 桌面范围内。"
          : "可能超出桌面边缘 · "+String.join("、",clipped)+"。请缩小桌面大小或调整位置。");
      edge.setTextColor(clipped.isEmpty()?Ui.SUB:0xffA33916);
    };
    refresh.run();
    ui.slide(s.body,"桌面大小",d.desktopZoom,70,150,"%",value->{
      preview.desktopZoom=d.desktopZoom=ui.d.desktopZoom=value;
      v.removeCallbacks(refresh);
      v.postOnAnimation(refresh);
    },ui::before,ui::persist);
    ui.note(s.body,"预览跟随当前示例。桌面背景透明，时间和天气由系统更新。");
    EditText name=ui.block(s.body,new EditText(ui),6);
    name.setSingleLine();
    name.setContentDescription("主题名称");
    name.setTextSize(16);
    name.setTextColor(Ui.TEXT);
    name.setHint("主题名称");
    name.setText(("雾时 · "+d.name).trim());
    ui.note(s.body,"文件保存到 Download。打开导入页后，点「从 SD 卡导入」选择新文件，再到桌面添加时钟。");
    if(alt!=null) ui.note(s.body,"自动换版目标 · "+alt.name);
    for(Design active:new Design[]{d,alt}) {
      if(active==null)continue;
      boolean app=false, legacy=false, holiday=false, timezone=false;
      java.util.Set<String> labels=new java.util.LinkedHashSet<>();
      for(Design.Layer l:active.layers) {
        if(l.hidden||l.alpha<.01f)continue;
        app|="app".equals(l.action);
        legacy|="alarm".equals(l.type);
        holiday|="date".equals(l.type)&&"holiday".equals(l.format);
        timezone|=!l.zone.isEmpty()||!active.zone.isEmpty();
        if(ThemeText.system(active,l))labels.add(Design.title(l.type));
      }
      if(legacy) {ui.note(s.body,"请先移除旧版闹钟图层，小米主题不支持读取下次闹钟。");s.show();return;}
      if(app)ui.note(s.body,"指定应用的点击动作会将其包名写入主题，分享前请检查。");
      if(active==alt) {
        Design second=ThemeWriter.portable(ui,alt,light);
        java.util.Set<String> clipped=new ThemeWriter.Frame(second).clipped(second,ui.art(second));
        if(!clipped.isEmpty())ui.note(s.body,"备用作品可能超出桌面边缘 · "+String.join("、",clipped));
      }
      if(!labels.isEmpty())ui.note(s.body,(active==alt?"备用作品":"当前作品")+"使用系统文字 · "+String.join("、",labels));
      if(holiday)ui.note(s.body,"放假补班仅显示内置日历收录的日期，其他日期留空。");
      if(timezone)ui.note(s.body,"跨时区的显示条件和时差使用导出时的时区规则。规则变更后请重新导出。");
    }
    ui.note(s.body,ThemeText.LIMITS+"自定义格式和语言受桌面支持范围限制。字色按导出时确定，壁纸填字使用玻璃效果。");
    s.option("仅保存 MTZ","Download",()->export(name.getText().toString().trim(),d,alt,light,false));
    s.action("保存并打开导入页",()->export(name.getText().toString().trim(),d,alt,light,true));
    s.show();
  }

  private void export(String title,Design d,Design other,boolean light,boolean open) {
    if(!busy.compareAndSet(false,true)){ui.toast("正在生成主题");return;}
    ui.toast("正在生成主题…");
    Context app=ui.getApplicationContext();
    ui.task(()->{
      try {
        byte[] data=new ThemeWriter(app,light).build(title,d,other);
        String file=save(app,data);
        remember(file,title);
        event("导出成功  "+d.layers.size()+" 层  "+data.length+" 字节");
        return ()->afterSave(open);
      } catch(Exception ex) {
        event("导出失败  "+ex.getClass().getSimpleName());
        throw ex;
      } finally { busy.set(false); }
    });
  }

  static String save(Context c,byte[] bytes) throws IOException {
    ContentResolver resolver=c.getContentResolver();
    String name="Wushi-"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS",java.util.Locale.ROOT))+".mtz";
    ContentValues values=new ContentValues();
    values.put(MediaStore.Downloads.DISPLAY_NAME,name);
    values.put(MediaStore.Downloads.MIME_TYPE,"application/octet-stream");
    values.put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS);
    values.put(MediaStore.Downloads.IS_PENDING,1);
    Uri entry=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
    if(entry==null)throw new IOException("无法创建下载文件");
    try {
      try(OutputStream out=resolver.openOutputStream(entry,"w")){
        if(out==null)throw new IOException("无法写入下载目录");
        out.write(bytes);
      }
      try(android.database.Cursor row=resolver.query(entry,new String[]{MediaStore.Downloads.DISPLAY_NAME},null,null,null)){
        if(row!=null&&row.moveToFirst())name=row.getString(0);
      }
      if(!name.endsWith(".mtz"))throw new IOException("系统未保留 MTZ 扩展名");
      values.clear();
      values.put(MediaStore.Downloads.IS_PENDING,0);
      if(resolver.update(entry,values,null,null)!=1)throw new IOException("无法完成写入");
      return name;
    } catch(Exception e) {
      try {resolver.delete(entry,null,null);} catch(RuntimeException failed){e.addSuppressed(failed);}
      throw e;
    }
  }

  void remember(String file,String title) {
    prefs.edit().putString(LAST_FILE,file).putString(LAST_TITLE,title).apply();
  }

  void afterSave(boolean open) {
    if(!ui.started)return;
    guide();
    if(open)openLibrary();
  }

  void guide() {
    Ui.Sheet s=ui.new Sheet("添加到小米桌面");
    String file=prefs.getString(LAST_FILE,"");
    if(!file.isEmpty()){
      ui.cap(s.body,"最近导出");
      TextView last=ui.note(s.body,prefs.getString(LAST_TITLE,"")+"\nDownload/"+file);
      last.setTextColor(Ui.TEXT);
      last.setTextIsSelectable(true);
    }
    ui.cap(s.body,"1   导入时钟");
    ui.note(s.body,"点「从 SD 卡导入」，在 Download 里选择刚保存的 MTZ。若只打开了主题壁纸首页，先点「我的 → 主题」。导入后直接回桌面，无需应用整套主题。");
    ui.cap(s.body,"2   添加到桌面");
    ui.note(s.body,"留出 4×2 空位，长按桌面空白处 → 小部件 → 全部应用 → 滑到底部 → 安卓小部件。在「时钟」一行向左滑到底，点主题名称，再点「完成」。");
    ui.note(s.body,"如果「我的主题」里没有显示，仍可到桌面的时钟列表检查。");
    s.action("打开导入页",this::openLibrary);
    s.show();
  }

  void manageClocks() {
    if(!ThemeEntry.openClocks(ui))ui.toast("当前系统不支持直接打开桌面时钟列表");
  }

  private void openLibrary() {
    switch(ThemeEntry.open(ui)){
      case LIBRARY:
        event("已请求打开本地主题页");
        String file=prefs.getString(LAST_FILE,"");
        Toast.makeText(ui,"从 SD 卡导入 → Download"+(file.isEmpty()?"":"\n"+file),Toast.LENGTH_LONG).show();
        break;
      case STORE:
        event("已请求打开主题壁纸首页");
        ui.toast("请点「我的 → 主题 → 从 SD 卡导入」");
        break;
      case UNAVAILABLE:
        event("未找到可打开的主题入口");
        ui.toast("无法打开导入页，请手动进入小米主题壁纸");
        break;
    }
  }

  void debugControls(LinearLayout box) {
    boolean on=prefs.getBoolean(DEBUG,false);
    ui.toggle(box,"调试模式",on,v->{setDebug(v);ui.rebuild(true);});
    if(!on)return;
    ui.note(box,"只记录本机导出与跳转结果，关闭后清空。");
    ui.line(box,"监测与运行日志",busy.get()?"正在导出":"空闲",()->{
      Ui.Sheet s=ui.new Sheet("主题导出诊断");
      ui.note(s.body,report());
      s.action("导出诊断记录",()->ui.output(LOG,"text/plain","MistClock-diagnostics.txt"));
      s.show();
    });
  }

  void setDebug(boolean on) {
    synchronized(ThemePanel.class) {
      SharedPreferences.Editor e=prefs.edit().putBoolean(DEBUG,on);
      if(!on)e.remove(EVENTS);
      e.apply();
    }
  }

  void event(String msg) {
    synchronized(ThemePanel.class) {
      if(!prefs.getBoolean(DEBUG,false))return;
      String log=prefs.getString(EVENTS,"")+LocalDateTime.now().withNano(0)+"  "+msg+"\n";
      if(log.length()>4096)log=log.substring(log.indexOf('\n',log.length()-4096)+1);
      prefs.edit().putString(EVENTS,log).apply();
    }
  }

  String report() {
    if(!prefs.getBoolean(DEBUG,false))return "";
    return ui.versionLabel()+"  ·  Android API "+android.os.Build.VERSION.SDK_INT+
        "\nclock_2x4  ·  "+ui.d.layers.size()+" 层\n"+prefs.getString(EVENTS,"尚无导出记录");
  }

  void saveLog(Uri uri) {
    String log=report();
    if(log.isEmpty())return;
    ui.task(()->{
      if(!prefs.getBoolean(DEBUG,false))return ()->{};
      try(OutputStream out=ui.getContentResolver().openOutputStream(uri,"wt")){
        if(out==null)throw new IOException("无法写入记录");
        out.write(log.getBytes(StandardCharsets.UTF_8));
      }
      return ()->ui.toast("已导出诊断记录");
    });
  }
}
