package com.nirlvy.mistclock;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the editor and the picker thumbnail use these examples. */
final class SampleWeather {
  static final String DEFAULT = "晴 23°";
  private static final Pattern READING = Pattern.compile("(.+?)\\s+(-?\\d+)°([CF]?)");

  static Boolean wet(String sample) {
    if (sample == null || sample.isEmpty()) return null;
    return sample.contains("雨") || sample.contains("雪");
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
          (format.isEmpty() ? icon : sky) + " " + degrees + "°";
      case "temp": return degrees + ("number".equals(format) ? "" : "unit".equals(format) ? unit : "°");
      case "city": return "示例市";
    }
    if (!DEFAULT.equals(sample)) return "";
    switch (type) {
      case "range": return "16°~25°";
      case "feel": return "24°";
      case "wind": return "南风 2级";
      case "humidity": return "65%";
      case "forecast": return "明天 多云 17°~25°";
      case "sun": return "rise".equals(format) ? "06:15" : "set".equals(format) ? "18:32" : "06:15  18:32";
      case "rain": return "10%";
      case "aqi": return "42";
      case "uv": return "3";
      case "updated": return "08:15";
      default: return "";
    }
  }
}
