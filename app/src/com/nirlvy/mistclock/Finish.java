package com.nirlvy.mistclock;

import android.content.Context;
import android.graphics.*;
import com.nirlvy.mistclock.Design.Layer;
import java.time.LocalDate;
import java.time.ZoneId;

/** Eight selectable clock appearances. Saved designs retain their individual layer settings. */
enum Finish {
  PLAIN("solid","纯色","system",510),
  GLASS("glass","玻璃","tall",505),
  DUO("duo","双色","black",880),
  FLOW("flow","流彩","system",790),
  OUTLINE("outline","镂空","black",880),
  RELIEF("relief","浮雕","system",730),
  SERIF("elegant","雅致","serif",420),
  DOTS("dots","点阵","matrix",530);

  final String key,label,font;
  final int weight;

  Finish(String key,String label,String font,int weight){
    this.key=key;
    this.label=label;
    this.font=font;
    this.weight=weight;
  }

  boolean selected(Layer l){
    return key.equals(l.material) || this==GLASS &&
        ("crystal".equals(l.material) || "liquid".equals(l.material));
  }

  static void glassVariant(Layer l,boolean ios){
    if(!Design.clock(l.type))return;
    l.material=ios?"liquid":"glass";
    l.font="tall";
    l.fontFile="";
  }

  void apply(Layer l){
    l.material=key;
    l.font=font;
    l.fontFile="";
    l.italic=this==SERIF;
    l.weight=weight;
    l.stroke=this==OUTLINE ? Math.max(1,l.size*.018f) : 0;
    l.shadow=this==GLASS ? 2.5f : this==RELIEF ? 2 : .55f;
    l.shine=this==GLASS ? 1 : .75f;
    l.gradient=this==FLOW ? 78 : 97;
    l.skew=0;
    l.spacing=0;
    if(this==DUO || this==DOTS)l.color2="#B4F1E2";
    if(this==FLOW)l.color2="#84F4FF";
    if(!Design.clock(l.type))return;
    if(this==GLASS) {
      l.wide=1.26f;
      l.stretch=1.08f;
    }else{
      l.wide=l.stretch=1;
    }
  }

  // Render with the same paths and shaders as the exported digit cells.
  Bitmap swatch(Context context) {
    Design d=new Design();
    d.width=240;d.height=160;
    d.ink="light";
    Layer l=d.add("minute",120,80,140);
    apply(l);
    l.maxWidth=204;
    if(this==GLASS)l.stretch=.88f;
    if(this==DUO)l.type="time";
    Data data=new Data(context,d,LocalDate.of(2026,10,26).atTime(2,8)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
    Bitmap image=Bitmap.createBitmap(240,160,Bitmap.Config.ARGB_8888);
    Canvas c=new Canvas(image);
    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setShader(new LinearGradient(54,0,179,160,new int[]{0xff819fbe,0xffac9dba,0xff467bb3},
        null,Shader.TileMode.CLAMP));
    c.drawRoundRect(0,0,240,160,34,34,p);
    new Art(context,d,data,false).paint(c,false);
    return image;
  }
}
