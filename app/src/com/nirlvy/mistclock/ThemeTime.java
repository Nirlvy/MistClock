package com.nirlvy.mistclock;

import java.time.*;
import java.time.zone.*;
import java.util.*;

/** Expressions use only system variables, generated identifiers and numeric zone rules. */
final class ThemeTime {
  final String hour, minute, weekday, shift, difference, offset, noon, year, month, day;
  static final ThemeTime LOCAL=new ThemeTime();

  private ThemeTime() {
    hour="#hour24";
    minute="#minute";
    weekday="#day_of_week";
    shift=difference="0";
    offset="#ws_local_offset";
    noon="(#time_sys+(720-#hour24*60-#minute)*60000)";
    year="#year";
    month="(#month+1)";
    day="#date";
  }

  static final class Zones {
    private final Map<String,ThemeTime> clocks=new LinkedHashMap<>();
    final StringBuilder variables=new StringBuilder();

    ThemeTime get(String id) {
      if(variables.length()==0) {
        // UTC day 0 was Thursday. The phone's civil date is at most one day away.
        var(variables,"ws_utc_day","int(#time_sys/86400000)");
        var(variables,"ws_local_day","#ws_utc_day+(#day_of_week+9-(#ws_utc_day+4)%7)%7-3");
        var(variables,"ws_local_offset","#ws_local_day*1440+#hour24*60+#minute-int(#time_sys/60000)");
      }
      if(id.isEmpty())return LOCAL;
      ThemeTime result=clocks.get(id);
      if(result==null) {
        result=new ThemeTime(variables,"ws_z"+clocks.size()+"_",ZoneId.of(id).getRules());
        clocks.put(id,result);
      }
      return result;
    }
  }

  private static String var(StringBuilder definitions,String name,String expr) {
    definitions.append("<Var").append(ThemeWriter.attrs("name",name,"expression",expr)).append("/>\n");
    return "#"+name;
  }

  private ThemeTime(StringBuilder vars,String id,ZoneRules rules) {
    offset=var(vars,id+"offset",offsetExpression(rules));
    difference=var(vars,id+"diff",offset+"-#ws_local_offset");
    String total=var(vars,id+"total","2880+#hour24*60+#minute+"+difference);
    hour=var(vars,id+"hour","int("+total+"%1440/60)");
    minute=var(vars,id+"minute",total+"%60");
    shift=var(vars,id+"shift","int("+total+"/1440)-2");
    weekday=var(vars,id+"weekday","(#day_of_week+6+"+shift+")%7+1");
    // Rebase calendar expressions at local noon, away from midnight and DST transitions.
    noon=var(vars,id+"noon",LOCAL.noon+"+"+shift+"*86400000");
    year=var(vars,id+"year","int(formatDate('yyyy',"+noon+"))");
    month=var(vars,id+"month","int(formatDate('M',"+noon+"))");
    day=var(vars,id+"day","int(formatDate('d',"+noon+"))");
  }

  // MAML DateTime accepts a zone ID. Conditions and split digits need numeric fields.
  // Only include transitions for the zones that use these expressions.
  static String offsetExpression(ZoneRules rules) {
    Instant cursor=Instant.parse("2000-01-01T00:00:00Z");
    Instant end=Instant.parse("2101-01-01T00:00:00Z");
    StringBuilder expr=new StringBuilder();
    int minutes=rules.getOffset(cursor).getTotalSeconds()/60;
    for(ZoneOffsetTransition t=rules.nextTransition(cursor);
        t!=null && t.getInstant().isBefore(end);t=rules.nextTransition(cursor)) {
      cursor=t.getInstant();
      expr.append("lt(#time_sys,").append(cursor.toEpochMilli()).append("),").append(minutes).append(',');
      minutes=t.getOffsetAfter().getTotalSeconds()/60;
    }
    return expr.length()==0 ? String.valueOf(minutes) : "ifelse("+expr+minutes+")";
  }

  String zoneLabel(String format) {
    switch(format) {
      case "offset":
        String abs="abs("+offset+")";
        return "'UTC'+ifelse(lt("+offset+",0),'-','+')+ifelse(lt("+abs+",600),'0','')"
            +"+int("+abs+"/60)+':'+ifelse(lt("+abs+"%60,10),'0','')+int("+abs+"%60)";
      case "diff":
        if(this==LOCAL)return "'无时差'";
        String magnitude="abs("+difference+")";
        return "ifelse(eq("+difference+",0),'无时差',ifelse(lt("+difference+",0),'−','+')"
            +"+int("+magnitude+"/60)+'时'+ifelse(eq("+magnitude+"%60,0),'',int("+magnitude+"%60)+'分'))";
      case "cross":
        if(this==LOCAL)return "'今天'";
        return "ifelse(eq("+shift+",0),'今天',eq("+shift+",1),'明天',eq("+shift+",-1),'昨天',"
            +"ifelse(gt("+shift+",0),'+','')+int("+shift+")+'天')";
      default: return null;
    }
  }
}
