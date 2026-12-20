package com.nirlvy.mistclock;

import android.graphics.*;
import com.nirlvy.mistclock.Design.Layer;

/** A tabular clock face. Build the contours in their stretched dimensions so
 * stems and circular caps keep the same thickness when the aspect ratio changes. */
final class TallDigits implements DigitFace {
  private final Layer l;
  private final Path[] paths=new Path[12];

  TallDigits(Layer layer){l=layer;}

  static boolean supports(String text) {
    return !text.isEmpty() && text.matches("[0-9:. \\n]+");
  }

  float advance(char ch) {
    return l.size*(ch==':' || ch=='.' || ch==' ' ? .214f : .444f);
  }

  public float height(){return l.size;}

  public float width(String text){
    float w=0;
    for(int i=0;i<text.length();i++)w+=advance(text.charAt(i))+l.spacing;
    return text.isEmpty()?0:w-l.spacing;
  }

  public void draw(Canvas canvas,String text,float x,float y,Paint paint){
    draw(canvas,text,x,y,paint,null);
  }

  void draw(Canvas canvas,String text,float x,float y,Paint paint,Integer tint){
    float cursor=x-width(text)/2;
    for(int i=0;i<text.length();i++){
      char ch=text.charAt(i);
      float step=advance(ch);
      if(ch!=' '){
        int index=ch==':' ? 10 : ch=='.' ? 11 : ch-'0';
        if(paths[index]==null)paths[index]=outline(ch);
        int saved=canvas.save();
        canvas.translate(cursor+step/2,y);
        if(tint==null)canvas.drawPath(paths[index],paint);
        else GlassLens.draw(canvas,paths[index],ch,l,tint);
        canvas.restoreToCount(saved);
      }
      cursor+=step+l.spacing;
    }
  }

  private Path outline(char ch){
    boolean liquid="liquid".equals(l.material);
    boolean soft="glass".equals(l.material);
    float w=(liquid?.374f:.367f)*l.size*l.wide, h=l.size*l.stretch;
    float weight=Math.min(w*.42f,h*.27f);
    float stroke=Math.min(weight,w*((liquid?.132f:soft?.104f:.123f)+.00031f*l.weight));
    float left=stroke/2, right=w-left, top=left, bottom=h-top, mid=h*.46f;
    float radius=Math.min((right-left)/2,(bottom-top)*.232f);
    float cap=liquid?stroke*.5f:0;
    Path p=new Path(), result=new Path();
    switch(ch){
      case '0':
        p.addRoundRect(left,top,right,bottom,radius,radius,Path.Direction.CW);
        break;
      case '1':
        p.moveTo(w*.14f+cap*.4f,Math.max(top*1.5f,h*.145f));
        p.lineTo(w*.57f,top);
        p.lineTo(w*.57f,h-cap);
        break;
      case '2':
        p.moveTo(left,liquid?top+radius:h*.31f);
        p.lineTo(left,top+radius);
        arch(p,left,top,right,radius);
        if(soft){
          // Straight upper wall and diagonal, with a flat foot and square terminal.
          p.lineTo(right,Math.max(top+radius,h*.246f));
          p.cubicTo(right,h*.30f,w*.84f,h*.344f,w*.78f,h*.39f);
          p.lineTo(left,bottom-stroke*.30f);
          p.lineTo(left,bottom);
        }else if(liquid){
          p.cubicTo(right,h*.43f,left,h*.68f,left,bottom);
        }else{
          p.cubicTo(right,h*.35f,w*.79f,h*.37f,w*.6f,h*.56f);
          p.lineTo(left,bottom-stroke*.22f);
          p.lineTo(left,bottom);
        }
        p.lineTo(w-cap,bottom);
        break;
      case '3':
        p.moveTo(left,h*.26f);
        p.lineTo(left,top+radius);
        arch(p,left,top,right,radius);
        p.lineTo(right,mid-radius);
        p.quadTo(right,mid,w*.45f,mid);
        p.quadTo(right,mid,right,mid+radius);
        p.lineTo(right,bottom-radius);
        bowl(p,left,bottom,right,radius);
        p.lineTo(left,h*.72f);
        break;
      case '4':
        p.moveTo(w*.74f,h-cap);
        p.lineTo(w*.74f,top);
        p.lineTo(w*.65f,top);
        p.lineTo(left,h*.60f);
        p.lineTo(left,h*.67f);
        p.lineTo(w-cap,h*.67f);
        break;
      case '5':
        p.moveTo(Math.min(w*.94f,w-cap),top);
        p.lineTo(left,top);
        p.lineTo(left,h*.45f);
        arch(p,left,h*.45f-radius,right,radius);
        p.lineTo(right,bottom-radius);
        bowl(p,left,bottom,right,radius);
        p.lineTo(left,h*.72f);
        break;
      case '6': case '9':
        p.moveTo(right,h*.26f);
        p.lineTo(right,top+radius);
        p.cubicTo(right,top-radius*.32f,left,top-radius*.32f,left,top+radius);
        float split=h*.39f;
        p.lineTo(left,bottom-radius);
        bowl(p,right,bottom,left,radius);
        p.lineTo(right,split+radius);
        p.cubicTo(right,split-radius*.32f,left,split-radius*.32f,left,split+radius);
        if(ch=='9'){
          Matrix flip=new Matrix();
          flip.setRotate(180,w/2,h/2);
          p.transform(flip);
        }
        break;
      case '7':
        p.moveTo(cap,top);
        p.lineTo(right,top);
        if(liquid){
          // Turn the diagonal into an upright lower stem under the top bar.
          p.cubicTo(right,h*.31f,w*.40f,h*.40f,w*.40f,h*.80f);
          p.lineTo(w*.40f,bottom);
        }else{
          p.lineTo(right,h*.15f);
          p.lineTo(w*.3f,h*.992f);
        }
        break;
      case '8':
        p.addRoundRect(left,top,right,mid,radius,radius,Path.Direction.CW);
        p.addRoundRect(left,mid,right,bottom,radius,radius,Path.Direction.CW);
        break;
      case ':': case '.':
        float r=Math.min(stroke*(liquid?.53f:.56f),advance(ch)*l.wide*.42f);
        float gap=liquid?.18f:soft?.211f:.21f;
        if(ch==':')result.addCircle(w/2,h*(.5f-gap),r,Path.Direction.CW);
        result.addCircle(w/2,ch==':'?h*(.5f+gap):h-r,r,Path.Direction.CW);
        break;
    }
    if(!p.isEmpty()){
      Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
      pen.setStyle(Paint.Style.STROKE);
      pen.setStrokeWidth(stroke);
      pen.setStrokeJoin(soft && ch=='2'?Paint.Join.MITER:Paint.Join.ROUND);
      if(liquid)pen.setStrokeCap(Paint.Cap.ROUND);
      pen.getFillPath(p,result);
      // Union overlapping stems before drawing a translucent rim.
      result.op(result,Path.Op.UNION);
    }
    Matrix t=new Matrix();
    t.setTranslate(-w/2,-h/2);
    t.postScale(1/l.wide,1/l.stretch);
    t.postSkew(l.skew-(l.italic?.1f:0),0);
    result.transform(t);
    return result;
  }

  private static void arch(Path p,float l,float y,float r,float a){
    p.cubicTo(l,y-a*.32f,r,y-a*.32f,r,y+a);
  }
  private static void bowl(Path p,float l,float y,float r,float a){
    p.cubicTo(r,y+a*.32f,l,y+a*.32f,l,y-a);
  }
}
