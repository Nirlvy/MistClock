package com.nirlvy.mistclock;

import android.graphics.*;
import com.nirlvy.mistclock.Design.Layer;

interface DigitFace {
  float width(String text);
  float height();
  void draw(Canvas canvas,String text,float x,float y,Paint paint);
}

final class MatrixDigits implements DigitFace {
  private static final int[][] ROWS={
    {14,17,19,21,25,17,14},{4,12,4,4,4,4,14},{14,17,1,2,4,8,31},
    {30,1,1,14,1,1,30},{2,6,10,18,31,2,2},{31,16,30,1,1,17,14},
    {14,16,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},
    {14,17,17,15,1,1,14},{0,0,1,0,1,0,0},{0,0,0,0,0,0,1}};
  private final Layer layer;
  private final float step;

  MatrixDigits(Layer layer){
    this.layer=layer;
    step=layer.size*.102f;
  }

  private float advance(char ch){return (ch>='0' && ch<='9'?6:2)*step;}

  public float height(){return 7*step;}
  public float width(String text){
    float total=0;
    for(int i=0;i<text.length();i++)total+=advance(text.charAt(i))+layer.spacing;
    return text.isEmpty()?0:total-layer.spacing;
  }

  public void draw(Canvas c,String text,float x,float y,Paint ink){
    float cursor=x-width(text)/2;
    float radius=step*(.29f+.0002f*layer.weight)*Math.min(layer.wide,layer.stretch);
    for(int i=0;i<text.length();i++){
      char ch=text.charAt(i);
      float w=advance(ch);
      if(ch!=' '){
        int index=ch==':'?10:ch=='.'?11:ch-'0';
        int cols=index>=10?1:5;
        for(int row=0;row<7;row++)for(int col=0;col<cols;col++){
          if((ROWS[index][row] & (1<<(cols-col-1)))==0)continue;
          float px=cursor+w/2+(col-(cols-1)/2f)*step,py=y+(row-3)*step;
          c.drawOval(px-radius/layer.wide,py-radius/layer.stretch,
              px+radius/layer.wide,py+radius/layer.stretch,ink);
        }
      }
      cursor+=w+layer.spacing;
    }
  }
}
