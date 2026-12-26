package com.nirlvy.mistclock;

import android.graphics.Paint;
import android.graphics.Rect;
import com.nirlvy.mistclock.Design.Layer;
import java.util.ArrayList;
import java.util.List;

/** A shared, time-independent set of tabular positions for the canvas and clock_2x4. */
final class DigitLayout {
  static final class Slot {
    final char key;
    final int row, column;
    final float x, y;

    Slot(char key, int row, int column, float x, float y) {
      this.key=key;
      this.row=row;
      this.column=column;
      this.x=x;
      this.y=y;
    }

    boolean secondary(Layer l) {
      return "duo".equals(l.material) && key >= 'C' && key <= 'F';
    }
  }

  final List<Slot> slots = new ArrayList<>();
  final float width, height, baseline, cellWidth, cellHeight, digitWidth;

  DigitLayout(Layer l, String pattern, Paint paint, DigitFace face) {
    float digit=0;
    for (int i=0;i<=9;i++) digit=Math.max(digit,advance(paint,face,(char)('0'+i)));
    digitWidth=digit;
    String[] rows=pattern.split("\n",-1);
    float longest=1, step=l.size*l.lineSpacing;
    for(int i=0;i<rows.length;i++) {
      String row=rows[i];
      float[] widths=new float[row.length()];
      float total=0;
      for (int j=0;j<row.length();j++) {
        char ch=row.charAt(j);
        widths[j]=ch>='A' ? digit : advance(paint,face,ch);
        total+=widths[j]+(j==0 ? 0 : l.spacing);
      }
      longest=Math.max(longest,total);
      float cursor=-total/2;
      for(int j=0;j<row.length();j++) {
        char ch=row.charAt(j);
        if (ch!=' ') slots.add(new Slot(ch,i,j,cursor+widths[j]/2,(i-(rows.length-1)/2f)*step));
        cursor+=widths[j]+l.spacing;
      }
    }
    Rect ink=new Rect();
    paint.getTextBounds("08",0,2,ink);
    baseline=face==null ? -(ink.top+ink.bottom)/2f : 0;
    width=longest;
    height=(face==null ? Math.max(1,ink.height()) : face.height())+(rows.length-1)*step;
    // Padding is part of the transparent PNG, never the advance between digits.
    float margin=Math.max(l.size*.15f,Math.min(l.size*.5f,l.shadow*2+l.blur+l.stroke));
    float shear=face==null ? Math.abs(l.skew)+(l.italic?.24f:0)
        : face instanceof TallDigits ? Math.abs(l.skew-(l.italic?.1f:0))*.55f : 0;
    cellWidth=digit+2*(margin+shear*l.size);
    cellHeight=Math.max(l.size*1.1f,face==null ? ink.height() : face.height())+2*margin;
  }

  private static float advance(Paint p, DigitFace face, char ch) {
    String s=String.valueOf(ch);
    return face==null ? p.measureText(s) : face.width(s);
  }
}
