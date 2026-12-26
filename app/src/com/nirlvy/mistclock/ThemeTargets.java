package com.nirlvy.mistclock;

import android.graphics.RectF;
import com.nirlvy.mistclock.Design.Layer;
import java.util.*;

/** Keep adjacent shortcuts from competing for the same tap. Never move the artwork. */
final class ThemeTargets {
  private static final class Target {
    final RectF box;
    final String command, when, rule, zone;
    Target(RectF box,String command,String when,String rule,String zone) {
      this.box=box;
      this.command=command;
      this.when=when;
      this.rule=rule;
      this.zone=zone;
    }

    boolean exclusiveWith(String other, String otherZone) {
      // Weather is shared. Civil times are complementary only in the same time zone.
      if (rule.equals("rain")) return other.equals("dry");
      if (rule.equals("dry")) return other.equals("rain");
      if (!zone.equals(otherZone)) return false;
      return rule.equals("day") && other.equals("night") || rule.equals("night") && other.equals("day")
          || rule.equals("weekday") && other.equals("weekend") || rule.equals("weekend") && other.equals("weekday");
    }
  }

  private final List<Target> targets=new ArrayList<>();

  void add(ThemeWriter.Frame frame,Art art,Layer l,float zoom,String command,String when,String zone) {
    RectF box=frame.bounds(art,l);
    float width=Math.max(72*zoom,box.width()),height=Math.max(80*zoom,box.height());
    if(l.angle==0) {
      width=Math.max(width,l.maxWidth*frame.sx);
      height=Math.max(height,l.size*l.stretch*art.scale(l)*frame.textY(l));
    }
    box.inset((box.width()-width)/2,(box.height()-height)/2);
    for(Target prev:targets) {
      if(prev.command.equals(command) || !RectF.intersects(prev.box,box)) continue;
      if(prev.exclusiveWith(l.when, zone))continue;
      divide(prev.box,box);
    }
    targets.add(new Target(box,command,when,l.when,zone));
  }

  private static void divide(RectF a,RectF b) {
    float dx=Math.abs(a.centerX()-b.centerX())/(a.width()+b.width());
    float dy=Math.abs(a.centerY()-b.centerY())/(a.height()+b.height());
    if(dx>=dy) {
      RectF left=a.centerX()<=b.centerX()?a:b, right=left==a?b:a;
      float cut=Design.clamp((left.right+right.left)/2,left.centerX(),right.centerX());
      left.right=right.left=cut;
    } else {
      RectF top=a.centerY()<=b.centerY()?a:b, bottom=top==a?b:a;
      float cut=Design.clamp((top.bottom+bottom.top)/2,top.centerY(),bottom.centerY());
      top.bottom=bottom.top=cut;
    }
  }

  void appendTo(StringBuilder layout) {
    for(Target target:targets) {
      RectF b=target.box;
      // Round the shared boundary once, not each start and width independently.
      float x=Math.round(b.left*100)/100f,y=Math.round(b.top*100)/100f;
      float w=Math.round(b.right*100)/100f-x,h=Math.round(b.bottom*100)/100f-y;
      layout.append("<Button").append(ThemeWriter.attrs("x",x,"y",y,"w",w,"h",h,"visibility",target.when))
          .append("><Triggers><Trigger action=\"up\">").append(target.command)
          .append("</Trigger></Triggers></Button>\n");
    }
  }
}
