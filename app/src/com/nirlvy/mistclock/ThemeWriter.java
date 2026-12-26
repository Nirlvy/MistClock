package com.nirlvy.mistclock;

import android.content.*;
import android.graphics.*;
import android.text.TextUtils;
import com.nirlvy.mistclock.Design.Layer;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.zip.*;

/** Writes a self-contained clock_2x4, with no dependency on an installed app for rendering. */
final class ThemeWriter {
  static final int W=948, H=440;
  private final Context context;
  private final ThemeFields fields = new ThemeFields();
  private final StringBuilder layout = new StringBuilder();
  private final Map<String,byte[]> resources = new LinkedHashMap<>();
  private boolean seconds, shifts;
  private int serial, total;
  private final boolean light;

  ThemeWriter(Context context, boolean light) {
    this.context=context;
    this.light=light;
  }

  static String escape(String s) {
    return TextUtils.htmlEncode(s).replace("\n","&#10;");
  }

  static String n(float value) {
    if (!Float.isFinite(value)) throw new IllegalArgumentException("无效的画布尺寸");
    return Float.toString(Math.round(value*100f)/100f);
  }

  static String attrs(Object... pairs) {
    StringBuilder b=new StringBuilder();
    for (int i=0; i<pairs.length; i+=2) {
      Object value=pairs[i+1];
      if(value==null) continue;
      String text=value instanceof Float ? n((Float)value) : String.valueOf(value);
      b.append(' ').append(pairs[i]).append("=\"").append(escape(text)).append('"');
    }
    return b.toString();
  }

  private static byte[] png(Bitmap b) throws IOException {
    try {
      ByteArrayOutputStream out=new ByteArrayOutputStream();
      if (!b.compress(Bitmap.CompressFormat.PNG,100,out)) throw new IOException("无法生成 PNG");
      return out.toByteArray();
    } finally { b.recycle(); }
  }

  private static void write(ZipOutputStream out, String path, byte[] data) throws IOException {
    out.putNextEntry(new ZipEntry(path));
    out.write(data);
    out.closeEntry();
  }

  static Design portable(Context c, Design src, boolean light) {
    Design d=src.copy();
    // The picture itself and even partial samples of its texture stay private.
    if (!d.wallpaper.isEmpty()) {
      Art sample=new Art(c,d,new Data(c,d,System.currentTimeMillis()),light);
      for(Layer l:d.layers) {
        if(l.color.equals("auto") && ("photo".equals(d.ink)||"perchar".equals(d.ink)))
          l.color=String.format(Locale.ROOT,"#%06X",sample.ink(l)&0xffffff);
        if(l.material.equals("photo")) l.material="glass";
      }
      d.wallpaper="";
    }
    d.city=d.backupCity="";
    d.fahrenheit=false;
    // Explicitly removed readings stay removed. A temporary gap in live weather must
    // not freeze a different layout into the theme at export time.
    if ("collapse".equals(d.empty) && d.layers.stream().anyMatch(l -> Design.weather(l.type))
        && d.layers.stream().noneMatch(l -> Design.weather(l.type) && !l.hidden && l.alpha >= .01f)) {
      Data sample = new Data(c,d,System.currentTimeMillis());
      sample.sampleWeather = SampleWeather.DEFAULT;
      new Art(c,d,sample,light).fixPositions();
    }
    d.empty="reserve";
    for(Layer l:d.layers) {
      l.city="";
      if(ThemeText.system(d,l)) ThemeText.useSystemStyle(l);
    }
    return d;
  }

  static final class Frame {
    final float sx,sy,x,y;
    Frame(Design d) {
      float zoom=d.desktopZoom/100f;
      float a=zoom*W/d.width,b=zoom*H/d.height;
      sx="contain".equals(d.fit) ? Math.min(a,b) : a;
      sy="stretch".equals(d.fit) ? b : sx;
      x=(W-d.width*sx)*.5f;
      y=(H-d.height*sy)*.5f;
    }

    // Stretch the layout and the time digits, but keep caption glyphs proportional.
    float textX(Layer l) { return Design.clock(l.type)?sx:Math.min(sx,sy); }
    float textY(Layer l) { return Design.clock(l.type)?sy:Math.min(sx,sy); }

    RectF bounds(Art art,Layer l) {
      RectF ink=art.bounds(l);
      float cx=x+ink.centerX()*sx, cy=y+ink.centerY()*sy;
      float width=ink.width()*textX(l), height=ink.height()*textY(l);
      double radians=Math.toRadians(l.angle);
      float cos=(float)Math.abs(Math.cos(radians)), sin=(float)Math.abs(Math.sin(radians));
      float dx=(width*cos+height*sin)/2,dy=(width*sin+height*cos)/2;
      return new RectF(cx-dx,cy-dy,cx+dx,cy+dy);
    }

    Set<String> clipped(Design d,Art art) {
      Set<String> names=new LinkedHashSet<>();
      for (Layer l:d.layers) {
        if (!art.visible(l) || l.alpha<.01f) continue;
        RectF b=bounds(art,l);
        if (b.left<0 || b.top<0 || b.right>W || b.bottom>H) names.add(l.description());
      }
      return names;
    }
  }

  static Bitmap thumbnail(Context c,Design d,boolean light,int width) {
    Data data=new Data(c,d,System.currentTimeMillis());
    data.sampleWeather=SampleWeather.DEFAULT;
    return thumbnail(d,new Art(c,d,data,light),light,width);
  }

  static Bitmap thumbnail(Design d,Art art,boolean light,int width) {
    Bitmap bmp=Bitmap.createBitmap(width,Math.round(width*H/(float)W),Bitmap.Config.ARGB_8888);
    Canvas canvas=new Canvas(bmp);
    canvas.scale(width/(float)W,width/(float)W);
    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean bright="dark".equals(d.ink)||(!"light".equals(d.ink)&&light);
    p.setShader(new LinearGradient(0,0,W,H,bright ? 0xfffff1e6 : 0xff192232,
        bright ? 0xffe2e7fc : 0xff403552,Shader.TileMode.CLAMP));
    canvas.drawRoundRect(0,0,W,H,65,65,p);
    Frame f=new Frame(d);
    for(Layer l:d.layers) if (l.alpha>=.01f) art.layer(canvas,l,f);
    return bmp;
  }

  byte[] build(String name,Design main,Design other) throws IOException {
    if(name.trim().isEmpty() || name.length()>48 || name.matches("(?s).*\\p{Cntrl}.*"))
      throw new IOException("请填写不超过 48 字的主题名称");
    if(serial!=0) throw new IllegalStateException("请重新创建导出任务");
    Design d=portable(context,main,light);
    String rule=other==null ? null : fields.visible(d,d.rule,checkedZone(d.zone));
    scene(d,rule==null ? "1" : "!("+rule+")");
    if(other!=null) scene(portable(context,other,light),rule);
    String manifest="<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<clock"+
        attrs("type","awesome","version",1,"screenWidth",1080,"frameRate",0,
          "scaleByDensity",false,"update_interval",seconds?1000:60000,
          "useVariableUpdater",seconds?"DateTime.Second":"DateTime.Minute")+">\n"+
        fields.bindings()+fields.zones.variables+
        (shifts ? "<Var"+attrs("name","ws_shifts","type","string","const",true,
            "expression","'"+CalendarFacts.SHIFTS+"'")+"/>\n" : "")+
        "<Group x=\"56\" y=\"0\" w=\"948\" h=\"440\" clip=\"true\">\n"+
        layout+"</Group>\n</clock>";
    String info="<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<MIUI-Theme><title>"+escape(name)+
        "</title><designer>雾时</designer><author>雾时</author><version>1.0</version>"+
        "<uiVersion>13</uiVersion><miuiAdapterVersion>2.0</miuiAdapterVersion>"+
        "<description>雾时桌面时钟 · 4×2</description></MIUI-Theme>";
    ByteArrayOutputStream clock=new ByteArrayOutputStream(), mtz=new ByteArrayOutputStream();
    try(ZipOutputStream zip=new ZipOutputStream(clock)) {
      write(zip,"manifest.xml",manifest.getBytes(StandardCharsets.UTF_8));
      for(Map.Entry<String,byte[]> entry:resources.entrySet()) write(zip,entry.getKey(),entry.getValue());
    }
    resources.clear();
    try(ZipOutputStream zip=new ZipOutputStream(mtz)) {
      write(zip,"description.xml",info.getBytes(StandardCharsets.UTF_8));
      write(zip,"clock_2x4",clock.toByteArray());
      write(zip,"preview/preview_clock_2x4_0.png",png(thumbnail(context,d,light,W)));
    }
    return mtz.toByteArray();
  }

  private String checkedZone(String zone) throws IOException {
    if(!zone.isEmpty()) {
      try {ZoneId.of(zone);} catch(DateTimeException e){throw new IOException("无效时区");}
      if(!zone.matches("[A-Za-z0-9_:+/.-]+")) throw new IOException("不支持的时区");
    }
    return zone;
  }

  private void scene(Design d,String visible) throws IOException {
    Frame f=new Frame(d);
    Data data=new Data(context,d,System.currentTimeMillis());
    data.sampleWeather=SampleWeather.DEFAULT;
    Art art=new Art(context,d,data,light);
    ThemeTargets buttons=new ThemeTargets();
    layout.append("<Group"+attrs("visibility",visible)+">\n");
    int start=serial;
    for(Layer l:d.layers) {
      if(l.hidden || l.alpha<.01f) continue;
      ++serial;
      String zone=checkedZone(l.zone.isEmpty()?d.zone:l.zone);
      String when=fields.visible(d,l.when,zone);
      float x=f.x+f.sx*l.x, y=f.y+f.sy*l.y;
      layout.append("<Group"+attrs("x",x,"y",y,"rotation",l.angle,"pivotX",0,"pivotY",0,
          "alpha",Math.round(255*l.alpha),"visibility",when)+">\n");
      if (ThemeFields.needsSeconds(l)) seconds=true;
      if (!ThemeText.system(d,l)) {
        glyphs(art,l,f);
      } else {
        text(art,l,f,zone);
      }
      layout.append("</Group>\n");
      String command=action(l);
      if(command!=null)buttons.add(f,art,l,d.desktopZoom/100f,command,when,zone);
    }
    if(serial==start) throw new IOException("请至少保留一个可见图层");
    buttons.appendTo(layout);
    layout.append("</Group>\n");
  }

  static String digits(Layer l) {
    switch(l.type) {
      case "h1":return "A";
      case "h2":return "B";
      case "m1":return "C";
      case "m2":return "D";
      case "colon":return l.format.isEmpty()?":":null;
      case "hour": case "minute": case "second": case "time": case "custom":
        String f=ThemeFields.dateFormat(l);
        if(!f.matches("(?:HH|mm|ss|[: .\\n]){1,8}") || f.split("\n",-1).length>2) return null;
        return f.replace("HH","AB").replace("mm","CD").replace("ss","EF");
      default:return null;
    }
  }

  private void store(String path,Bitmap bitmap) throws IOException {
    byte[] content=png(bitmap);
    total+=content.length;
    if(total>12*1024*1024) throw new IOException("主题过大，请减少高分辨率数字图层");
    resources.put(path,content);
  }

  private void glyphs(Art art,Layer l,Frame f) throws IOException {
    // HyperOS evaluates the operands of string concatenation in string mode.
    // A bare remainder in that position fails to resolve an image filename.
    String[] expressions={"int(#hour24/10)","int(#hour24%10)","int(#minute/10)","int(#minute%10)",
        "int(#second/10)","int(#second%10)"};
    DigitLayout digits=art.digitLayout(l);
    if (digits==null) throw new IOException("无法生成数字，请检查时间格式");
    float sx=f.sx*l.wide*art.scale(l), sy=f.sy*l.stretch*art.scale(l);
    float cell=digits.cellWidth, height=digits.cellHeight;
    int px=Math.max(16,Math.min(768,Math.round(cell*sx*1.2f)));
    int py=Math.max(16,Math.min(880,Math.round(height*sy*1.2f)));
    boolean gradient=Arrays.asList("flow","relief","gradient","metal","frost").contains(l.material);
    int position=0;
    for(DigitLayout.Slot slot:digits.slots) {
      int index=slot.key-'A';
      boolean secondary=slot.secondary(l);
      // Preserve a single gradient across the row, including the separator.
      String prefix="ws"+serial+"_"+(gradient && position!=0 ? "at"+position+"_" : "")
          +(secondary?"b":"");
      float u=gradient ? slot.x : 0, v=gradient ? slot.y : 0;
      String src=null,expr=null;
      if(index<0) {
        src=prefix+"p"+(int)slot.key+".png";
        if(!resources.containsKey(src)) store(src,art.cell(l,""+slot.key,cell,height,px,py,false,u,v));
      } else {
        if(!resources.containsKey(prefix+"0.png"))
          for(int k=0;k<=9;k++) store(prefix+k+".png",art.cell(l,""+k,cell,height,px,py,secondary,u,v));
        expr="'"+prefix+"'+("+expressions[index]+")+'.png'";
      }
      layout.append("<Image"+attrs("x",(slot.x-cell/2)*sx,"y",(slot.y-height/2)*sy,
          "w",cell*sx,"h",height*sy,"src",src,"srcExp",expr)+"/>\n");
      position++;
    }
  }

  private void text(Art art,Layer l,Frame f,String zone) {
    boolean weather=Design.weather(l.type);
    String family=ThemeText.family(l);
    boolean relative=!zone.isEmpty() && Arrays.asList("h1","h2","m1","m2","week","date","term","festival","lunar").contains(l.type);
    ThemeTime time=relative || ("zone".equals(l.type)&&!l.format.isEmpty())
        ? fields.zones.get(zone) : ThemeTime.LOCAL;
    if("date".equals(l.type)&&"holiday".equals(l.format))shifts=true;
    String exp=weather ? "ifelse(#weatherRows,"+fields.weather(l)+",'')" : ThemeCalendar.expression(l,time);
    boolean date=exp==null && !l.type.equals("colon");
    float fit=art.scale(l);
    float tx=f.textX(l),ty=f.textY(l);
    String color=String.format(Locale.ROOT,"#%06X",art.ink(l)&0xffffff);
    if(ThemeText.calendar(l)) {
      layout.append(ThemeCalendar.month(l,time,serial,l.size*ty*fit,tx/ty*l.wide,l.stretch,family,color,l.shadow*ty));
      return;
    }
    layout.append("<"+(date?"DateTime":"Text")+attrs("x",0,"y",0,"align","center","alignV","center",
        "size",l.size*ty*fit,"color",color,"fontFamily",family,"bold",l.weight>=550,
        "shadowRadius",Math.max(0,l.shadow*ty),"shadowDy",l.shadow*ty*.5f,
        "shadowColor",Color.luminance(art.ink(l))>.45f?"#99000000":"#99FFFFFF",
        "scaleX",tx/ty*l.wide,"scaleY",l.stretch,"pivotX",0,"pivotY",0,
        "w",l.maxWidth>0?Float.valueOf(l.maxWidth*f.sx*ty/(tx*l.wide)):null,"ellipsis",true,
        "textExp",exp,"text",l.type.equals("colon")?l.format:null,
        "format",date?ThemeFields.dateFormat(l):null,"timeZoneId",!date||zone.isEmpty()?null:"'"+zone+"'",
        "multiLine",l.format.contains("\n")?Boolean.TRUE:null,
        "spacingMult",l.format.contains("\n")?Float.valueOf(l.lineSpacing):null)+"/>\n");
  }

  private String action(Layer l) throws IOException {
    String pkg, cls;
    switch(l.action) {
      case "edit":pkg=context.getPackageName();cls=PreviewActivity.class.getName();break;
      case "clock":pkg="com.android.deskclock";cls=pkg+".DeskClockTabActivity";break;
      case "calendar":pkg="com.android.calendar";cls=pkg+".homepage.AllInOneActivity";break;
      case "weather":pkg="com.miui.weather2";cls=pkg+".ActivityWeatherMain";break;
      case "app":
        Intent intent=context.getPackageManager().getLaunchIntentForPackage(l.target);
        ComponentName target=intent==null?null:intent.getComponent();
        if(target==null || !target.getPackageName().equals(l.target)) throw new IOException("请重新选择点击要打开的应用");
        pkg=target.getPackageName();cls=target.getClassName();break;
      default:return null;
    }
    return "<IntentCommand"+attrs("action",Intent.ACTION_MAIN,"package",pkg,"class",cls)+"/>";
  }
}
