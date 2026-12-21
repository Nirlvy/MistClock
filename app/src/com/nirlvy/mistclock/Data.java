package com.nirlvy.mistclock;

import android.app.AlarmManager;
import android.content.Context;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A single, immutable instant shared by all layers of a frame. No network calls or access to
 * weather providers during drawing or widget event handling.
 */
final class Data {
  private final Context context;
  private final Design design;
  private final ZonedDateTime system;
  private final Map<LocalDate, Almanac> calendars = new HashMap<>();
  final long now;

  /** UI-only override. Empty simulates missing weather. Never written to storage. */
  public String sampleWeather;

  Data(Context c, Design d, long now) {
    context = c;
    design = d;
    this.now = now;
    system = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault());
  }

  private ZonedDateTime clock(Design.Layer l) {
    String zone = l == null || l.zone.isEmpty() ? design.zone : l.zone;
    try {
      if (!zone.isEmpty()) return system.withZoneSameInstant(ZoneId.of(zone));
    } catch (DateTimeException ignored) {
    }
    return system;
  }

  private Almanac chinese(LocalDate date) {
    Almanac a = calendars.get(date);
    if (a == null) calendars.put(date, a = new Almanac(date));
    return a;
  }

  boolean visible(Design.Layer l) {
    return !l.hidden && matches(l.when, l);
  }

  boolean matches(String rule) {
    return matches(rule, null);
  }

  private boolean matches(String rule, Design.Layer l) {
    switch (rule) {
      case "always":
        return true;
      case "day":
      case "night":
        {
          int hour = clock(l).getHour(), start = design.nightStart, end = design.nightEnd;
          boolean night =
              start > end ? (hour >= start || hour < end) : (hour >= start && hour < end);
          return "night".equals(rule) == night;
        }
      case "weekday":
      case "weekend":
        return ("weekend".equals(rule)) == (clock(l).getDayOfWeek().getValue() >= 6);
      case "rain":
      case "dry":
        {
          Boolean wet = SampleWeather.wet(sampleWeather);
          return wet != null && ("rain".equals(rule) == wet);
        }
      default:
        return false;
    }
  }

  private static String formatted(ZonedDateTime t, String format, String fallback, Locale locale) {
    if (format != null && !format.isEmpty() && format.length() <= 90) {
      try {
        return t.format(DateTimeFormatter.ofPattern(format, locale));
      } catch (RuntimeException badPattern) {
        /* a malformed shared style may specify an invalid pattern */
      }
    }
    return t.format(DateTimeFormatter.ofPattern(fallback, locale));
  }

  private static String zoneName(ZonedDateTime t, Locale locale) {
    try {
      android.icu.text.TimeZoneNames names = android.icu.text.TimeZoneNames.getInstance(locale);
      String name = names.getExemplarLocationName(t.getZone().getId());
      if (name != null && !name.isEmpty()) return name;
    } catch (RuntimeException ignored) {
    }
    return formatted(t, "z", "XXX", locale);
  }

  private static String difference(int seconds) {
    if (seconds == 0) return "无时差";
    int m = Math.abs(seconds) / 60;
    return (seconds > 0 ? "+" : "−") + (m / 60) + "时" + (m % 60 == 0 ? "" : (m % 60) + "分");
  }

  String text(Design.Layer l) {
    try {
      return display(l);
    } catch (RuntimeException badData) {
      return "";
    }
  }

  private String display(Design.Layer l) {
    String f = l.format;
    if (Design.weather(l.type)) return SampleWeather.text(sampleWeather, l.type, f, design.fahrenheit);
    ZonedDateTime t = clock(l);
    LocalDate date = t.toLocalDate();
    Locale locale = l.locale.isEmpty() ? Locale.getDefault() : Locale.forLanguageTag(l.locale);
    switch (l.type) {
      case "time":
      case "custom":
        return formatted(t, f, "HH:mm", locale);
      case "hour":
        return formatted(t, f, "HH", locale);
      case "minute":
        return formatted(t, f, "mm", locale);
      case "second":
        return formatted(t, f, "ss", locale);
      case "ampm":
        return formatted(t, f, "a", locale);
      case "colon":
        return f.isEmpty() ? ":" : f;
      case "h1":
        return String.valueOf(t.getHour() / 10);
      case "h2":
        return String.valueOf(t.getHour() % 10);
      case "m1":
        return String.valueOf(t.getMinute() / 10);
      case "m2":
        return String.valueOf(t.getMinute() % 10);
      case "date":
        switch (f) {
          case "month":
            return miniCalendar(date, false);
          case "sunday":
            return miniCalendar(date, true);
          case "holiday":
            return Almanac.shift(date);
          case "weekNo":
            return "第" + date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) + "周";
          case "dayNo":
            return "第" + date.getDayOfYear() + "天";
          default:
            return formatted(t, f, "M月d日", locale);
        }
      case "week":
        return "upper".equals(f)
            ? formatted(t, "EEE", "EEE", Locale.ENGLISH).toUpperCase(Locale.ENGLISH)
            : formatted(t, f, "EEE", locale);
      case "lunar":
        return chinese(date).lunar(f);
      case "festival":
        return chinese(date).festival();
      case "year":
        return chinese(date).year(f);
      case "term":
        return Almanac.term(date, "today".equals(f));
      case "zone":
        switch (f) {
          case "offset":
            return "UTC" + formatted(t, "xxx", "xxx", Locale.ROOT);
          case "diff":
            return difference(
                t.getOffset().getTotalSeconds() - system.getOffset().getTotalSeconds());
          case "cross":
            long diff = ChronoUnit.DAYS.between(system.toLocalDate(), date);
            return diff == 0
                ? "今天"
                : diff == 1 ? "明天" : diff == -1 ? "昨天" : (diff > 0 ? "+" : "") + diff + "天";
          default:
            return zoneName(t, locale);
        }
      case "alarm":
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        AlarmManager.AlarmClockInfo alarm = manager == null ? null : manager.getNextAlarmClock();
        if (alarm == null || alarm.getTriggerTime() <= now) return "";
        if ("left".equals(f)) {
          long minutes = (alarm.getTriggerTime() - now + 59999) / 60000;
          return (minutes > 59 ? (minutes / 60) + "时" : "") + (minutes % 60) + "分后";
        }
        ZonedDateTime trigger = Instant.ofEpochMilli(alarm.getTriggerTime()).atZone(t.getZone());
        return formatted(
            trigger, f, trigger.toLocalDate().equals(date) ? "HH:mm" : "EEE HH:mm", locale);
      default:
        return "";
    }
  }

  private static String miniCalendar(LocalDate date, boolean sundayFirst) {
    LocalDate start = date.withDayOfMonth(1);
    int pad = (start.getDayOfWeek().getValue() + (sundayFirst ? 0 : 6)) % 7;
    StringBuilder s = new StringBuilder(sundayFirst ? "日 一 二 三 四 五 六" : "一 二 三 四 五 六 日");
    // Pad the final week as well. The canvas centers each line separately.
    int cells = 7 * ((pad + start.lengthOfMonth() + 6) / 7);
    for (int i = 0; i < cells; i++) {
      int day = i - pad + 1;
      s.append(i % 7 == 0 ? '\n' : ' ');
      if (day <= 0 || day > start.lengthOfMonth()) s.append("\u2007\u2007");
      else if (day == date.getDayOfMonth())
        s.append((char) (day <= 20 ? 0x2460 + day - 1 : 0x3251 + day - 21));
      else {
        if (day < 10) s.append('\u2007');
        s.append(day);
      }
    }
    return s.toString();
  }

  /**
   * Resolve a local *civil date* to China's published lunar calendar. Avoid converting an instant
   * through GMT before looking up a calendar day.
   */
  static final class Almanac {
    private static final String STEMS = "甲乙丙丁戊己庚辛壬癸",
        BRANCHES = "子丑寅卯辰巳午未申酉戌亥",
        ANIMALS = "鼠牛虎兔龙蛇马羊猴鸡狗猪",
        MONTHS = "正二三四五六七八九十冬腊";
    private static final String[] DAYS = {
      "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十", "十一", "十二", "十三", "十四", "十五",
      "十六", "十七", "十八", "十九", "二十", "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    };
    private static final String[] TERMS = {
      "小寒", "大寒", "立春", "雨水", "惊蛰", "春分", "清明", "谷雨", "立夏", "小满", "芒种", "夏至", "小暑", "大暑", "立秋",
      "处暑", "白露", "秋分", "寒露", "霜降", "立冬", "小雪", "大雪", "冬至"
    };
    final LocalDate date;
    int y, m, d;
    boolean last, leap;

    private static int pair(String row, int i) {
      return (row.charAt(i) - '0') * 10 + (row.charAt(i + 1) - '0');
    }

    private static String facts(int year) {
      return CalendarFacts.YEARS[year - CalendarFacts.BASE];
    }

    Almanac(LocalDate date) {
      this.date = date;
      if (date.getYear() < 1900 || date.getYear() > 2100) return;
      y = date.getYear();
      String row = facts(y);
      if (date.getDayOfYear() < pair(row, 0)) row = facts(--y);
      int off = (int) (date.toEpochDay() - LocalDate.ofYearDay(y, pair(row, 0)).toEpochDay());
      int leapMonth = pair(row, 2), count = leapMonth == 0 ? 12 : 13;
      for (int i = 1; i <= count; i++) {
        int len = row.charAt(3 + i) == '1' ? 30 : 29;
        if (off < len) {
          m = leapMonth > 0 && i > leapMonth ? i - 1 : i;
          leap = leapMonth > 0 && i == leapMonth + 1;
          d = off + 1;
          last = i == count && len == d;
          return;
        }
        off -= len;
      }
    }

    String lunar(String f) {
      if (d == 0) return "";
      String month = (leap ? "闰" : "") + MONTHS.charAt(m - 1) + "月";
      if ("day".equals(f)) return DAYS[d - 1];
      if ("first".equals(f)) return d == 1 ? month : DAYS[d - 1];
      if ("festival".equals(f) || "auto".equals(f)) {
        String festive = festival();
        if (!festive.isEmpty()) return festive;
        if ("auto".equals(f)) {
          String solar = term(date, true);
          if (!solar.isEmpty()) return solar;
        }
      }
      return ("year".equals(f) ? year("ganzhi") + " " : "") + month + DAYS[d - 1];
    }

    static String cyclical(long index) {
      return ""
          + STEMS.charAt((int) Math.floorMod(index, 10L))
          + BRANCHES.charAt((int) Math.floorMod(index, 12L));
    }

    String year(String f) {
      if (d == 0) return "";
      String gz = cyclical(y - 4);
      char animal = ANIMALS.charAt(Math.floorMod(y - 4, 12));
      if ("ganzhi".equals(f)) return gz + "年";
      if ("zodiac".equals(f)) return animal + "年";
      if ("day".equals(f)) return cyclical(date.toEpochDay() + 2440588L - 11L) + "日";
      return gz + animal + "年";
    }

    static final Map<Integer,String> LUNAR_DAYS = new LinkedHashMap<>();
    static final Map<Integer,String> SOLAR_DAYS = new LinkedHashMap<>();
    static {
      LUNAR_DAYS.put(101,"春节");
      LUNAR_DAYS.put(115,"元宵节");
      LUNAR_DAYS.put(202,"龙抬头");
      LUNAR_DAYS.put(505,"端午节");
      LUNAR_DAYS.put(707,"七夕");
      LUNAR_DAYS.put(715,"中元节");
      LUNAR_DAYS.put(815,"中秋节");
      LUNAR_DAYS.put(909,"重阳节");
      LUNAR_DAYS.put(1208,"腊八节");
      SOLAR_DAYS.put(101,"元旦");
      SOLAR_DAYS.put(214,"情人节");
      SOLAR_DAYS.put(308,"妇女节");
      SOLAR_DAYS.put(312,"植树节");
      SOLAR_DAYS.put(501,"劳动节");
      SOLAR_DAYS.put(504,"青年节");
      SOLAR_DAYS.put(601,"儿童节");
      SOLAR_DAYS.put(701,"建党节");
      SOLAR_DAYS.put(801,"建军节");
      SOLAR_DAYS.put(910,"教师节");
      SOLAR_DAYS.put(1001,"国庆节");
      SOLAR_DAYS.put(1225,"圣诞节");
    }

    static String monthDay(int key) {
      return MONTHS.charAt(key/100-1)+"月"+DAYS[key%100-1];
    }

    String festival() {
      if (last) return "除夕";
      if (!leap) {
        String lunar=LUNAR_DAYS.get(m*100+d);
        if (lunar!=null) return lunar;
      }
      if ("清明".equals(term(date, true))) return "清明节";
      return SOLAR_DAYS.getOrDefault(date.getMonthValue()*100+date.getDayOfMonth(),"");
    }

    static String term(LocalDate date, boolean todayOnly) {
      if (date.getYear() < 1900 || date.getYear() > 2100) return "";
      int first = 2 * (date.getMonthValue() - 1);
      for (int n = first; n <= first + 2; n++) {
        int i = n % 24;
        String r = facts(date.getYear() + n / 24);
        int day = pair(r, r.length() - 48 + 2 * i);
        LocalDate t = LocalDate.of(date.getYear() + n / 24, i / 2 + 1, day);
        long delta = t.toEpochDay() - date.toEpochDay();
        if (delta < 0) continue;
        if (delta == 0) return TERMS[i];
        return todayOnly ? "" : TERMS[i] + "还有" + delta + "天";
      }
      return "";
    }

    static String shift(LocalDate date) {
      if (date.getYear() < 2001 || date.getYear() > 2100) return "";
      String key = date.format(DateTimeFormatter.BASIC_ISO_DATE);
      int i = CalendarFacts.SHIFTS.indexOf(key);
      if (i < 0) return "";
      return CalendarFacts.SHIFTS.charAt(i + 8) == '+' ? "补班" : "休假";
    }
  }
}
