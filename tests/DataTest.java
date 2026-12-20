package com.nirlvy.mistclock;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.TimeZone;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "zh-rCN")
public class DataTest {
  Context context;
  Design design;
  Design.Layer item;
  Data frame;

  private static long stamp(String iso) {
    return Instant.parse(iso).toEpochMilli();
  }

  @Before
  public void init() {
    context = RuntimeEnvironment.getApplication();
    design = new Design();
    design.zone = "Asia/Shanghai";
    item = design.add("time", 200, 70, 100);
    item.locale = "zh-CN";
    frame = new Data(context, design, stamp("2026-12-19T18:11:35Z"));
  }

  String render(String type, String format) {
    item.type = type;
    item.format = format;
    return frame.text(item);
  }

  static Data.Almanac lunar(String date) {
    return new Data.Almanac(LocalDate.parse(date));
  }

  @Test
  public void preloadedChineseClock() {
    assertEquals("02:11", render("time", ""));
    assertEquals("02\n11", render("time", "HH\nmm"));
    assertEquals("02:11", render("time", "invalid"));
    assertEquals("02", render("hour", ""));
    assertEquals("11", render("minute", ""));
    assertEquals("35", render("second", ""));
    assertEquals("0211", render("h1", "") + render("h2", "") + render("m1", "") + render("m2", ""));
    assertEquals("12月20日", render("date", ""));
    assertEquals("星期日", render("week", "EEEE"));
    assertEquals("SUN", render("week", "upper"));
    assertEquals("冬月十二", render("lunar", ""));
    assertEquals("丙午马年", render("year", ""));
    assertEquals("丙午年 冬月十二", render("lunar", "year"));
    assertEquals("冬至还有2天", render("term", ""));
    assertEquals("", render("term", "today"));
    assertTrue(render("date", "month").contains("⑳"));
    assertTrue(render("date", "sunday").startsWith("日"));
    assertEquals("第354天", render("date", "dayNo"));
    assertTrue(frame.matches("night"));
    assertFalse(frame.matches("day"));
    assertTrue(frame.matches("weekend"));
    item.when = "day";
    assertFalse(frame.visible(item));
    item.when = "always";
    assertTrue(frame.visible(item));
    item.hidden = true;
    assertFalse(frame.visible(item));
  }

  @Test
  public void festivalsAndHolidays() {
    assertEquals("元旦", lunar("2026-01-01").festival());
    assertEquals("闰六月初一", lunar("2025-07-25").lunar(""));
    assertEquals("乙巳年", lunar("2026-02-16").year("ganzhi"));
    assertEquals("除夕", lunar("2026-02-16").festival());
    assertEquals("春节", lunar("2026-02-17").lunar("auto"));
    assertEquals("丙午年", lunar("2026-02-17").year("ganzhi"));
    assertEquals("中秋节", lunar("2026-09-25").festival());
    assertEquals("冬至", lunar("2026-12-22").lunar("auto"));
    assertTrue(Data.Almanac.term(LocalDate.parse("2026-12-30"), false).startsWith("小寒"));
    assertEquals("补班", Data.Almanac.shift(LocalDate.parse("2026-02-28")));
    assertEquals("休假", Data.Almanac.shift(LocalDate.parse("2026-02-17")));
    assertEquals("", Data.Almanac.shift(LocalDate.parse("2042-02-17")));
    assertEquals("闰冬月初一", lunar("2033-12-22").lunar(""));
    assertEquals("", lunar("1800-12-01").lunar(""));
    assertEquals("", lunar("2101-01-01").lunar(""));
  }

  @Test
  public void fullRange() {
    LocalDate start = LocalDate.of(1900, 1, 1), end = LocalDate.of(2101, 1, 1);
    Data.Almanac prev = null;
    int terms = 0, days = 0;
    for (LocalDate date = start; date.isBefore(end); date = date.plusDays(1)) {
      Data.Almanac a = new Data.Almanac(date);
      assertTrue(a.m > 0 && a.m <= 12 && a.d > 0 && a.d <= 30);
      if (prev != null && a.d == 1) assertTrue(prev.d == 29 || prev.d == 30);
      if (prev != null && a.d > 1) assertEquals(prev.d + 1, a.d);
      if (!Data.Almanac.term(date, true).isEmpty()) terms++;
      days++;
      prev = a;
    }
    assertEquals(201 * 24, terms);
    System.out.println("Verified " + days + " consecutive dates and " + terms + " solar terms");
  }

  @Test
  public void timeZonesAndRules() {
    TimeZone saved = TimeZone.getDefault();
    try {
      TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
      frame = new Data(context, design, stamp("2026-12-19T18:11:35Z"));
      item.zone = "America/New_York";
      assertEquals("13:11", render("time", ""));
      assertEquals("UTC-05:00", render("zone", "offset"));
      assertEquals("昨天", render("zone", "cross"));
      assertEquals("−13时", render("zone", "diff"));
      assertEquals("冬月十一", render("lunar", ""));
      item.when = "day";
      assertTrue(frame.visible(item));
      item.zone = "Asia/Kathmandu";
      assertEquals("−2时15分", render("zone", "diff"));
      item.zone = "America/New_York";
      frame = new Data(context, design, stamp("2026-07-17T18:11:35Z"));
      assertEquals("UTC-04:00", render("zone", "offset"));
      assertEquals("14:11", render("time", ""));
    } finally {
      TimeZone.setDefault(saved);
    }
  }

  @Test
  public void sampleWeatherIsolation() {
    frame.sampleWeather = "多云 -12°";
    assertEquals("多云 -12°", render("weather", "text"));
    assertEquals("-12", render("temp", "number"));
    design.fahrenheit = true;
    assertEquals("10°F", render("temp", "unit"));
    assertEquals("", render("wind", ""));
    assertFalse(frame.matches("rain"));
    assertTrue(frame.matches("dry"));
    frame.sampleWeather = "小雨 0°";
    assertTrue(frame.matches("rain"));
    assertFalse(frame.matches("dry"));
    frame.sampleWeather = "";
    assertFalse(frame.matches("dry"));
    assertEquals("", render("temp", ""));
    assertFalse(Store.prefs(context).contains("local"));
    assertEquals("", render("forecast", "hour"));
    frame.sampleWeather = null;
    assertEquals("", render("weather", ""));
  }

}
