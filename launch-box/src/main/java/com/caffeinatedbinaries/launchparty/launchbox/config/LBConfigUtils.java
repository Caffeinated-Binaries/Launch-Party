package com.caffeinatedbinaries.launchparty.launchbox.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LBConfigUtils {
  private LBConfigUtils() {}

  public static boolean getBooleanOrDefault(
      final UnmodifiableConfig rawConfig,
      final String key,
      final boolean defaultValue) {
    final Object value = rawConfig.get(key);
    if (value == null) {
      return defaultValue;
    }
    if (value instanceof Boolean bool) {
      return bool;
    }
    throw new IllegalArgumentException(
        "Config '" + key + "' must be a boolean, got: " + value.getClass().getSimpleName());
  }

  public static String getStringOrDefault(
      final UnmodifiableConfig rawConfig,
      final String key,
      final String defaultValue) {
    final Object value = rawConfig.get(key);
    if (value == null) {
      return defaultValue;
    }
    if (value instanceof String str) {
      return str;
    }
    throw new IllegalArgumentException(
        "Config '" + key + "' must be a string, got: " + value.getClass().getSimpleName());
  }

  public static List<String> getStringListOrEmpty(final UnmodifiableConfig rawConfig, final String key) {
    return getStringListOrDefault(rawConfig, key, List.of());
  }

  public static List<String> getStringListOrDefault(
      final UnmodifiableConfig rawConfig,
      final String key,
      final List<String> defaultValue) {
    final Object value = rawConfig.get(key);
    if (value == null) {
      return defaultValue;
    }
    if (!(value instanceof List<?> rawList)) {
      throw new IllegalArgumentException(
          "Config '" + key + "' must be a list of strings, got: " + value.getClass().getSimpleName());
    }
    final List<String> result = new ArrayList<>(rawList.size());
    for (Object item : rawList) {
      if (!(item instanceof String str)) {
        throw new IllegalArgumentException(
            "Config '" + key + "' entries must be strings, got: "
                + (item == null ? "null" : item.getClass().getSimpleName()));
      }
      result.add(str);
    }
    return result;
  }

  public static Map<String, String> getStringMapOrEmpty(final UnmodifiableConfig rawConfig, final String key) {
    final Object value = rawConfig.get(key);
    if (value == null) {
      return Map.of();
    }
    if (!(value instanceof UnmodifiableConfig table)) {
      throw new IllegalArgumentException(
          "Config '" + key + "' must be a table of strings, got: " + value.getClass().getSimpleName());
    }
    final Map<String, String> result = new LinkedHashMap<>();
    for (UnmodifiableConfig.Entry entry : table.entrySet()) {
      final String entryKey = entry.getKey();
      if (entryKey == null || entryKey.isBlank()) {
        throw new IllegalArgumentException("Config '" + key + "' contains a blank key");
      }
      final Object entryValue = entry.getValue();
      if (!(entryValue instanceof String str)) {
        throw new IllegalArgumentException(
            "Config '" + key + "." + entryKey + "' must be a string, got: "
                + (entryValue == null ? "null" : entryValue.getClass().getSimpleName()));
      }
      result.put(entryKey, str);
    }
    return Collections.unmodifiableMap(result);
  }
}
