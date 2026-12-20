package com.nirlvy.mistclock;

import android.graphics.*;
import android.util.LruCache;
import com.nirlvy.mistclock.Design.Layer;

/** Light each curved rim from the glyph's own contour. Only RGBA digits leave the editor. */
final class GlassLens {
  private GlassLens() {}

  private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(10*1024){
    @Override protected int sizeOf(String key, Bitmap bitmap) {
      return 1+bitmap.getAllocationByteCount()/1024;
    }
  };

  static void draw(Canvas canvas,Path shape,char ch,Layer l,int ink){
    boolean liquid="liquid".equals(l.material);
    Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    RectF b=new RectF();
    shape.computeBounds(b,true);
    if(b.isEmpty())return;
    float rim=1+l.stroke*.5f;
    b.inset(-rim,-rim);
    // Work in the stretched coordinate system so a pulled side keeps a circular bevel.
    float scale=Math.min(3.5f,Math.min(520/(b.height()*l.stretch),360/(b.width()*l.wide)));
    int w=Math.max(5,(int)Math.ceil(b.width()*scale*l.wide)+4);
    int h=Math.max(5,(int)Math.ceil(b.height()*scale*l.stretch)+4);
    b.inset(-2/(scale*l.wide),-2/(scale*l.stretch));
    String key=ch+"/"+liquid+"/"+l.size+"/"+l.wide+"/"+l.stretch+"/"+l.weight+"/"+l.skew+
        "/"+l.italic+"/"+l.stroke+"/"+ink+"/"+l.gradient+"/"+l.shine;
    Bitmap image=CACHE.get(key);
    if(image==null){
      image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
      Canvas mask=new Canvas(image);
      Matrix map=new Matrix();
      map.setRectToRect(b,new RectF(0,0,w,h),Matrix.ScaleToFit.FILL);
      mask.concat(map);
      if(l.stroke>0){
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeWidth(l.stroke);
      }
      mask.drawPath(shape,paint);
      light(image,liquid,ink,l,scale);
      CACHE.put(key,image);
    }
    if(l.shadow>0){
      Paint shade=new Paint(Paint.ANTI_ALIAS_FLAG);
      shade.setColor(0x03263752);
      shade.setShadowLayer(l.shadow*1.65f,0,l.shadow*.65f,liquid?0x39223458:0x1a2a4162);
      canvas.drawPath(shape,shade);
    }
    paint.setStyle(Paint.Style.FILL);
    canvas.drawBitmap(image,null,b,paint);
  }

  // Two chamfer passes approximate the distance to the nearest outer or inner edge.
  private static float[] distances(int[] mask,int w,int h) {
    float[] d=new float[mask.length];
    for(int i=0;i<d.length;i++){
      int coverage=mask[i]>>>24;
      d[i]=coverage==255?1000f:coverage/255f;
    }
    for(int i=w+1;i<d.length-w-1;i++){
      if(d[i]<1)continue;
      d[i]=Math.min(1+Math.min(d[i-w],d[i-1]),1.4142f+Math.min(d[i-w-1],d[i-w+1]));
    }
    for(int i=d.length-w-2;i>=w+1;i--){
      if(d[i]<1)continue;
      d[i]=Math.min(d[i],Math.min(1+Math.min(d[i+w],d[i+1]),
          1.4142f+Math.min(d[i+w-1],d[i+w+1])));
    }
    return d;
  }

  private static float falloff(float value) {
    float v=Math.max(0,1-Math.abs(value));
    return v*v*(3-2*v);
  }

  private static int mix(int a,int b,float t){
    int q=(int)(Math.min(1,Math.max(0,t))*256),p=256-q;
    int rb=(((a&0xff00ff)*p+(b&0xff00ff)*q)>>>8)&0xff00ff;
    int g=(((a&0x00ff00)*p+(b&0x00ff00)*q)>>>8)&0x00ff00;
    return rb|g;
  }

  private static void light(Bitmap image,boolean liquid,int ink,Layer l,float scale){
    int w=image.getWidth(),h=image.getHeight();
    int[] rgba=new int[w*h];
    image.getPixels(rgba,0,w,0,0,w,h);
    float[] d=distances(rgba,w,h);
    boolean bright=Color.luminance(ink)>.46f;
    int base=mix(ink,bright?0xc4e4ff:0x6782a5,liquid?.18f:.24f);
    float shine=Math.min(1,Math.max(0,l.shine));
    double angle=Math.toRadians(l.gradient+28);
    float dx=(float)Math.cos(angle),dy=-(float)Math.sin(angle);
    float bevel=Math.max(2,scale*l.size*Math.min(l.wide,l.stretch)*(liquid?.039f:.023f));
    int k=Math.max(1,Math.min(4,(int)(bevel*.29f)));
    for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
      int i=y*w+x,coverage=rgba[i]>>>24;
      if(coverage==0)continue;
      float a=Math.max(0,d[i]-.45f)/bevel;
      float z=.5f+(.5f-x/(float)w)*dx+(.5f-y/(float)h)*dy;
      float band=falloff((z-.29f)*3.7f)+.55f*falloff((z-.94f)*5);
      float alpha=(liquid?.15f:.30f)+(liquid?.19f:.10f)*band;
      if(!bright)alpha+=.06f;
      int rgb=mix(base,0xffffff,shine*band*(bright?.36f:.13f));
      if(a<1.6f && shine>0){
        int nx=Math.min(k,Math.min(x,w-1-x)),ny=w*Math.min(k,Math.min(y,h-1-y));
        float gx=d[i-nx]-d[i+nx],gy=d[i-ny]-d[i+ny];
        float direction=(gx*dx+gy*dy)/(float)Math.sqrt(gx*gx+gy*gy+.001f);
        float direct=Math.max(0,direction);
        float bounce=Math.max(0,-direction);
        float spec=direct*direct+.83f*bounce*bounce;
        float edge=falloff((a-.14f)*(liquid?2.55f:1.4f));
        float inside=falloff((a-.63f)*1.25f);
        float glint;
        if(liquid){
          // A sharp reflection, then an inner shadow and a displaced counter-light.
          float shadow=inside*(.09f+.31f*direct);
          rgb=mix(rgb,0x254169,shadow*shine);
          glint=edge*(.19f+1.16f*spec)+inside*(.03f+.57f*bounce*bounce);
          alpha+=shine*(.21f*inside+edge*(.34f+.34f*spec));
        }else{
          glint=edge*(.67f+.27f*spec)+.16f*inside;
          if(!bright)glint*=.82f;
          alpha+=shine*(.39f*edge+.10f*inside);
        }
        rgb=mix(rgb,bright?0xffffff:0xebf6ff,glint*shine);
      }
      rgba[i]=(Math.round(coverage*Math.min(.99f,alpha))<<24)|rgb;
    }
    image.setPixels(rgba,0,w,0,0,w,h);
  }
}
