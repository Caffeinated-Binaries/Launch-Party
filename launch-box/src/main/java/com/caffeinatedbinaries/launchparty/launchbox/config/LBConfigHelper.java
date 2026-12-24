package com.caffeinatedbinaries.launchparty.launchbox.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.FileNotFoundAction;
import com.electronwill.nightconfig.toml.TomlParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class LBConfigHelper {
  private LBConfigHelper() {}

  public static <T extends LBConfig> T load(
      final Path configFilePath,
      final LBConfigParser<T> parser) {
    final CommentedConfig rawConfig = new TomlParser().parse(configFilePath, FileNotFoundAction.THROW_ERROR);
    return parser.parse(rawConfig);
  }

  public static <T extends LBConfig> T parseString(
      final String toml,
      final LBConfigParser<T> parser) {
    final CommentedConfig rawConfig = new TomlParser().parse(toml);
    return parser.parse(rawConfig);
  }

  /**
   * Ensures each configured host directory exists, resolving relative paths against {@code baseDir}.
   */
  public static void ensureDirectories(final List<String> dirs, final Path baseDir) throws IOException {
    for (String dir : dirs) {
      if (dir == null || dir.isBlank()) {
        throw new IllegalArgumentException("Configured host.ensure_dirs entry must not be blank");
      }
      final Path rawPath = Path.of(dir);
      final Path resolvedPath = rawPath.isAbsolute()
          ? rawPath.normalize()
          : baseDir.resolve(rawPath).toAbsolutePath().normalize();
      Files.createDirectories(resolvedPath);
    }
  }

  /**
   * Resolves a Podman volume mount ("source:target[:options]").
   * Relative sources are resolved against {@code baseDir} and validated to exist on the host.
   */
  public static String resolveVolume(final String volumeSpec, final Path baseDir) {
    final String[] parts = volumeSpec.split(":", 3);
    if (parts.length < 2 || parts[0].isBlank() || parts[1].isBlank()) {
      throw new IllegalArgumentException(
          "Invalid volume mount (expected 'source:target[:options]'): " + volumeSpec);
    }

    final Path rawSource = Path.of(parts[0]);
    final Path resolvedSource = rawSource.isAbsolute()
        ? rawSource.normalize()
        : baseDir.resolve(rawSource).toAbsolutePath().normalize();

    if (Files.notExists(resolvedSource)) {
      throw new IllegalArgumentException(
          "Configured volume source does not exist: " + resolvedSource + " (from '" + volumeSpec + "')");
    }

    final String target = parts[1];
    if (parts.length == 3 && !parts[2].isBlank()) {
      return resolvedSource + ":" + target + ":" + parts[2];
    }
    return resolvedSource + ":" + target;
  }
}
