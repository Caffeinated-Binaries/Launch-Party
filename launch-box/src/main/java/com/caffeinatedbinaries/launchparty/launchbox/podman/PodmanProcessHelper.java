package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.UUID;

public final class PodmanProcessHelper {
  private PodmanProcessHelper() {}

  public static String generateContainerName(final String command) {
    return slugify(command) + "_" + UUID.randomUUID();
  }

  private static String slugify(final String input) {
    if (input == null || input.isBlank()) {
      return "container";
    }
    final StringBuilder sb = new StringBuilder(input.length());
    boolean lastWasDash = true;
    for (int i = 0; i < input.length(); i++) {
      final char c = Character.toLowerCase(input.charAt(i));
      if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
        sb.append(c);
        lastWasDash = false;
      } else if (!lastWasDash) {
        sb.append('-');
        lastWasDash = true;
      }
    }
    if (!sb.isEmpty() && sb.charAt(sb.length() - 1) == '-') {
      sb.setLength(sb.length() - 1);
    }
    return sb.isEmpty() ? "container" : sb.toString();
  }
}
