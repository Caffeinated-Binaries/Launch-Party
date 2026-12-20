package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class PodmanIsolationHelper {
  public static final String RUNTIME_DEFAULT = "";
  public static final String RUNTIME_RUNSC = "runsc";

  private static final String CACHE_DIR_NAME = "cache";
  private static final String CONTAINERS_CONF_FILE_NAME = "containers.conf";
  private static final String RUNSC_CONTAINERS_CONF = """
      # Managed by launch-box for gVisor (runsc) kernel isolation.
      # Layered via CONTAINERS_CONF_OVERRIDE so user/system containers.conf settings remain intact.

      [engine.runtimes]
      runsc = [
        "/usr/bin/runsc",
        "/usr/local/bin/runsc",
      ]

      [engine.runtimes_flags]
      runsc = [
        "platform=kvm",
        "ignore-cgroups",
      ]
      """;

  private PodmanIsolationHelper() {}

  public static String normalizeAndValidateRuntime(final String runtime) {
    final String normalized = (runtime == null) ? RUNTIME_DEFAULT : runtime.trim();
    if (!normalized.isEmpty() && !RUNTIME_RUNSC.equals(normalized)) {
      throw new IllegalArgumentException(
          "Config '[isolation] runtime' = \"" + normalized + "\": only \"\" or \"" + RUNTIME_RUNSC + "\" is supported");
    }
    return normalized;
  }

  public static boolean isRunsc(final String runtime) {
    return RUNTIME_RUNSC.equals(runtime);
  }

  /**
   * Ensures a launcher-owned {@code cache/containers.conf} exists under {@code launchBoxDir}
   * for use with {@code CONTAINERS_CONF_OVERRIDE}.
   */
  public static Path prepareRunscIsolation(final Path launchBoxDir) throws IOException {
    final Path cacheDir = launchBoxDir.resolve(CACHE_DIR_NAME);
    Files.createDirectories(cacheDir);
    final Path containersConf = cacheDir.resolve(CONTAINERS_CONF_FILE_NAME);

    // If file exists
    if (Files.exists(containersConf)) {
      final String existing = Files.readString(containersConf, StandardCharsets.UTF_8);

      // And is the same as expected
      if (existing.equals(RUNSC_CONTAINERS_CONF)) {
        // Return file
        return containersConf;
      }
    }

    // Else create file and return
    Files.writeString(containersConf, RUNSC_CONTAINERS_CONF, StandardCharsets.UTF_8);
    return containersConf;
  }
}
