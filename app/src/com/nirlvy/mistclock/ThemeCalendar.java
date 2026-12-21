package com.nirlvy.mistclock;

import com.nirlvy.mistclock.Design.Layer;
import java.time.*;
import java.time.format.TextStyle;
import java.util.*;
import static com.nirlvy.mistclock.ThemeWriter.attrs;
import static com.nirlvy.mistclock.ThemeWriter.n;

/** Calendar fields with no one-to-one DateTime pattern. Never evaluate imported text. */
final class ThemeCalendar {
  private ThemeCalendar() {}

  static String expression(Layer l,ThemeTime t) {
    String f=l.format;
    Locale locale=Locale.forLanguageTag(l.locale);
    switch(l.type) {
      case "week":
        if(f.equals("upper"))return "substr('SUNMONTUEWEDTHUFRISAT',("+t.weekday+"-1)*3,3)";
        if(!l.locale.isEmpty() && (f.isEmpty() || f.equals("EEE") || f.equals("EEEE")))
          return names(t.weekday,true,f.equals("EEEE") ? TextStyle.FULL : TextStyle.SHORT,locale);
        break;
      case "date":
        if(f.equals("weekNo")) {
          String thu=t.noon+"+(3-("+t.weekday+"+5)%7)*86400000";
          return "'第'+int((int(formatDate('D',"+thu+"))+6)/7)+'周'";
        }
        if(f.equals("holiday")) {
          String key="formatDate('yyyyMMdd',"+t.noon+")";
          return "ifelse(strContains(@ws_shifts,"+key+"+'+'),'补班',strContains(@ws_shifts,"+key+"+'-'),'休假','')";
        }
        if(!l.locale.isEmpty() && (f.equals("MMM d") || f.equals("dd MMM"))) {
          String m=names(t.month,false,TextStyle.SHORT,locale);
          if(m!=null)return f.equals("MMM d") ? m+"+' '+int("+t.day+")" : "formatDate('dd',"+t.noon+")+' '+"+m;
        }
        break;
      case "term":
        if(!f.equals("today"))return nextTerm(t.noon);
        break;
      case "lunar":
        String date="formatDate('N月e',"+t.noon+")";
        if(f.equals("first"))
          return "ifelse(eqs(formatDate('e',"+t.noon+"),'初一'),formatDate('N月',"+t.noon+"),formatDate('e',"+t.noon+"))";
        if(f.equals("festival") || f.equals("auto")) {
          String term="formatDate('t',"+t.noon+")";
          return festival(t,f.equals("auto") ? "ifelse(len("+term+"),"+term+","+date+")" : date);
        }
        break;
      case "festival": return festival(t,"''");
      case "zone": return t.zoneLabel(f);
      case "h1": return "int("+t.hour+"/10)";
      case "h2": return "int("+t.hour+"%10)";
      case "m1": return "int("+t.minute+"/10)";
      case "m2": return "int("+t.minute+"%10)";
    }
    return null;
  }

  private static String names(String value,boolean weekdays,TextStyle style,Locale locale) {
    StringBuilder exp=new StringBuilder("ifelse(");
    int last=weekdays ? 7 : 12;
    for(int i=1;i<=last;i++) {
      String name=weekdays ? DayOfWeek.of(i==1?7:i-1).getDisplayName(style,locale)
          : Month.of(i).getDisplayName(style,locale);
      if(!name.matches("[\\p{L}\\p{M}\\p{N}. -]+"))return null;
      if(i<last)exp.append("eq(").append(value).append(',').append(i).append("),");
      exp.append('\'').append(name).append('\'').append(i<last?',':')');
    }
    return exp.toString();
  }

  private static String nextTerm(String noon) {
    StringBuilder b=new StringBuilder("ifelse(");
    // Adjacent solar terms are at most 16 civil days apart.
    for(int i=0;i<=16;i++) {
      String value="formatDate('t',"+noon+"+"+i+"*86400000)";
      b.append("len(").append(value).append("),").append(value);
      if(i!=0)b.append("+'还有").append(i).append("天'");
      b.append(',');
    }
    return b.append("'')").toString();
  }

  private static String festival(ThemeTime t,String fallback) {
    StringBuilder b=new StringBuilder("ifelse(eqs(formatDate('N月e',"+t.noon+"+86400000),'正月初一'),'除夕',");
    for(Map.Entry<Integer,String> day:Data.Almanac.LUNAR_DAYS.entrySet()) {
      if(t==ThemeTime.LOCAL) {
        b.append("eq(#month_lunar_leap,0)*eq((#month_lunar+1)*100+#date_lunar,").append(day.getKey()).append(")");
      } else {
        b.append("eqs(formatDate('N月e',").append(t.noon).append("),'").append(Data.Almanac.monthDay(day.getKey())).append("')");
      }
      b.append(",'").append(day.getValue()).append("',");
    }
    b.append("eqs(formatDate('t',").append(t.noon).append("),'清明'),'清明节',");
    for(Map.Entry<Integer,String> day:Data.Almanac.SOLAR_DAYS.entrySet()) {
      b.append("eq(").append(t.month).append("*100+").append(t.day).append(',')
          .append(day.getKey()).append("),'").append(day.getValue()).append("',");
    }
    return b.append(fallback).append(')').toString();
  }

  // Six rows of dates plus a heading. A slot is blank when its day falls outside this month.
  static String month(Layer l,ThemeTime t,int serial,float size,float scaleX,float scaleY,
                      String family,String color,float shadow) {
    String id="ws_cal"+serial+"_", i="#"+id+"i", day="("+i+"-#"+id+"pad-6)";
    boolean sunday=l.format.equals("sunday");
    String pad="(14+("+t.weekday+"-"+t.day+")%7"+(sunday?"":"-1")+")%7";
    String leap="eq("+t.year+"%4,0)*ne("+t.year+"%100,0)+eq("+t.year+"%400,0)";
    String m=t.month;
    String days="ifelse(eq("+m+",2),28+"+leap+",eq("+m+",4)+eq("+m+",6)+eq("+m+",9)+eq("+m+",11),30,31)";
    String content="ifelse(lt("+i+",7),substr('"+(sunday?"日一二三四五六":"一二三四五六日")+"',"+i+",1),"
        +"eq("+day+","+t.day+"),substr('①②③④⑤⑥⑦⑧⑨⑩⑪⑫⑬⑭⑮⑯⑰⑱⑲⑳㉑㉒㉓㉔㉕㉖㉗㉘㉙㉚㉛',"+day+"-1,1),"
        +"gt("+day+",0)*le("+day+",#"+id+"days),int("+day+"),'')";
    return "<Group"+attrs("scaleX",scaleX,"scaleY",scaleY)+">"
        +"<Var"+attrs("name",id+"pad","expression",pad)+"/>"
        +"<Var"+attrs("name",id+"days","expression",days)+"/>"
        +"<Array"+attrs("name",id+"cells","count",49,"indexName",id+"i")+">"
        +"<Text"+attrs("x","("+i+"%7-3)*"+n(size*1.9f),"y","(int("+i+"/7)-3)*"+n(size*l.lineSpacing),
            "textExp",content,"size",size,"fontFamily",family,"bold",l.weight>=550,"color",color,
            "shadowRadius",shadow,"shadowDy",shadow*.5f,"align","center","alignV","center")
        +"/></Array></Group>\n";
  }
}
