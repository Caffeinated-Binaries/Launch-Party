package com.caffeinatedbinaries.launchparty.launchbox.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.FileNotFoundAction;
import com.electronwill.nightconfig.toml.TomlParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class LBConfigHelper {
  private LBConfigHelper() {}

  public static <T extends LBConfig> T loadOrCreateDefault(
      final Path configFilePath,
      final String defaultConfigResource,
      final LBConfigParser<T> parser) throws IOException {
    if (Files.notExists(configFilePath)) {
      final Path parent = configFilePath.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      try (InputStream in = LBConfigHelper.class.getResourceAsStream(defaultConfigResource)) {
        if (in == null) {
          throw new IOException("Default config resource not found: " + defaultConfigResource);
        }
        Files.copy(in, configFilePath);
      }
    }

    final CommentedConfig rawConfig = new TomlParser().parse(configFilePath, FileNotFoundAction.THROW_ERROR);
    return parser.parse(rawConfig);
  }

  public static <T extends LBConfig> T parseResource(
      final String configResource,
      final LBConfigParser<T> parser) throws IOException {
    try (InputStream in = LBConfigHelper.class.getResourceAsStream(configResource)) {
      if (in == null) {
        throw new IOException("Config resource not found: " + configResource);
      }
      final CommentedConfig rawConfig = new TomlParser().parse(in);
      return parser.parse(rawConfig);
    }
  }

  public static <T extends LBConfig> T parseString(
      final String toml,
      final LBConfigParser<T> parser) {
    final CommentedConfig rawConfig = new TomlParser().parse(toml);
    return parser.parse(rawConfig);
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
