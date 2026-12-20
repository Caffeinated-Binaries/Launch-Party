package com.caffeinatedbinaries.launchparty.launchbox.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;

import java.util.ArrayList;
import java.util.List;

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
}
