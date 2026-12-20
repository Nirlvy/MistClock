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
    float cursor=x-width(text)/2;
    for(int i=0;i<text.length();i++){
      char ch=text.charAt(i);
      float step=advance(ch);
      if(ch!=' '){
        int index=ch==':' ? 10 : ch=='.' ? 11 : ch-'0';
        if(paths[index]==null)paths[index]=outline(ch);
        int saved=canvas.save();
        canvas.translate(cursor+step/2,y);
        canvas.drawPath(paths[index],paint);
        canvas.restoreToCount(saved);
      }
      cursor+=step+l.spacing;
    }
  }

  private Path outline(char ch){
    float w=.367f*l.size*l.wide, h=l.size*l.stretch;
    float weight=Math.min(w*.42f,h*.27f);
    float stroke=Math.min(weight,w*(.123f+.00031f*l.weight));
    float left=stroke/2, right=w-left, top=left, bottom=h-top, mid=h*.46f;
    float radius=Math.min((right-left)/2,(bottom-top)*.232f);
    Path p=new Path(), result=new Path();
    switch(ch){
      case '0':
        p.addRoundRect(left,top,right,bottom,radius,radius,Path.Direction.CW);
        break;
      case '1':
        p.moveTo(w*.14f,h*.145f);
        p.lineTo(w*.55f,top);
        p.lineTo(w*.55f,h);
        break;
      case '2':
        p.moveTo(left,h*.31f);
        p.lineTo(left,top+radius);
        arch(p,left,top,right,radius);
        p.cubicTo(right,h*.35f,w*.79f,h*.37f,w*.6f,h*.56f);
        p.lineTo(left,bottom-stroke*.22f);
        p.lineTo(left,bottom);
        p.lineTo(w,bottom);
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
        p.moveTo(w*.74f,h);
        p.lineTo(w*.74f,top);
        p.lineTo(w*.65f,top);
        p.lineTo(left,h*.60f);
        p.lineTo(left,h*.67f);
        p.lineTo(w,h*.67f);
        break;
      case '5':
        p.moveTo(w*.94f,top);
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
        p.moveTo(0,top);
        p.lineTo(right,top);
        p.lineTo(right,h*.15f);
        p.lineTo(w*.3f,h*.992f);
        break;
      case '8':
        p.addRoundRect(left,top,right,mid,radius,radius,Path.Direction.CW);
        p.addRoundRect(left,mid,right,bottom,radius,radius,Path.Direction.CW);
        break;
      case ':': case '.':
        float r=Math.min(stroke*.56f,advance(ch)*l.wide*.42f);
        if(ch==':')result.addCircle(w/2,h*.29f,r,Path.Direction.CW);
        result.addCircle(w/2,ch==':'?h*.71f:h-r,r,Path.Direction.CW);
        break;
    }
    if(!p.isEmpty()){
      Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
      pen.setStyle(Paint.Style.STROKE);
      pen.setStrokeWidth(stroke);
      pen.setStrokeJoin(Paint.Join.ROUND);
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
