package com.nirlvy.mistclock;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the editor and the picker thumbnail use these examples. */
final class SampleWeather {
  static final String DEFAULT = "晴 23°";
  static final String[] EXAMPLES = {DEFAULT, "雷阵雨 -12°", "多云 100°", "雾 -4°C", ""};
  private static final Pattern READING = Pattern.compile("(.+?)\\s+(-?\\d+)°([CF]?)");

  static Boolean wet(String sample) {
    if (sample == null || sample.isEmpty()) return null;
    return sample.contains("雨") || sample.contains("雪");
  }

  private static String temp(double c, boolean fahrenheit) {
    return Math.round(fahrenheit ? c * 1.8 + 32 : c) + "°";
  }

  private static String range(double c, int lo, int hi, boolean fahrenheit) {
    return temp(c + lo, fahrenheit) + "~" + temp(c + hi, fahrenheit);
  }

  static String text(String sample, String type, String format, boolean fahrenheit) {
    Matcher m = READING.matcher(sample == null ? "" : sample);
    if (!m.matches()) return "";
    String sky = m.group(1);
    double value = Double.parseDouble(m.group(2));
    if ("F".equals(m.group(3))) value = (value - 32) / 1.8;
    long degrees = Math.round(fahrenheit ? value * 1.8 + 32 : value);
    String unit = fahrenheit ? "°F" : "°C";
    String icon = sky.contains("雪") ? "❄" : sky.contains("雨") ? "☂" :
        sky.contains("雾") ? "≋" : sky.contains("晴") ? "☀" : "☁";
    switch (type) {
      case "condition": return sky;
      case "icon": return icon;
      case "weather": return ("full".equals(format) ? "示例市 " : "") +
          (format.isEmpty() ? icon : sky) + " " + degrees + (m.group(3).isEmpty() ? "°" : unit);
      case "temp": return degrees + ("number".equals(format) ? "" : "unit".equals(format) ? unit : "°");
      case "city": return "示例市";
    }
    // Only the complete picker fixtures supply illustrative secondary readings.
    if (!java.util.Arrays.asList(EXAMPLES).contains(sample)) return "";
    boolean rainy = Boolean.TRUE.equals(wet(sample));
    switch (type) {
      case "range": return range(value, -7, 2, fahrenheit);
      case "feel": return temp(value + (rainy ? -2 : 1), fahrenheit);
      case "wind": return rainy ? "东北风 4级" : "南风 2级";
      case "humidity": return rainy ? "92%" : "65%";
      case "forecast":
        String first = (rainy ? "小雨 " : "多云 ") + range(value, -6, 2, fahrenheit);
        if (!"three".equals(format)) return "明天 " + first;
        return first + "  阴 " + range(value, -5, 1, fahrenheit)
            + "  晴 " + range(value, -4, 3, fahrenheit);
      case "sun": return "rise".equals(format) ? "06:15" : "set".equals(format) ? "18:32" : "06:15  18:32";
      case "rain": return rainy ? "85%" : "10%";
      case "aqi": return "42";
      case "uv": return "3";
      case "updated": return "08:15";
      default: return "";
    }
  }
}
