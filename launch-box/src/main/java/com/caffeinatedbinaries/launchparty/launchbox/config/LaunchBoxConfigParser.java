package com.caffeinatedbinaries.launchparty.launchbox.config;

import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanIsolationHelper;
import com.electronwill.nightconfig.core.UnmodifiableConfig;

import java.util.List;

public class LaunchBoxConfigParser {
  private LaunchBoxConfigParser() {}

  public static LaunchBoxConfig parse(final UnmodifiableConfig rawConfig, final String defaultImage) {
    final String image = LBConfigUtils.getStringOrDefault(rawConfig, "image", defaultImage);
    if (image == null || image.isBlank()) {
      throw new IllegalArgumentException("Config 'image' must not be blank");
    }
    final String hostBinary = LBConfigUtils.getStringOrDefault(rawConfig, "host_binary", "").trim();
    final List<String> volumes = List.copyOf(LBConfigUtils.getStringListOrEmpty(rawConfig, "volumes"));
    final String isolationRuntime = PodmanIsolationHelper.normalizeAndValidateRuntime(
        LBConfigUtils.getStringOrDefault(
            rawConfig,
            "isolation.runtime",
            PodmanIsolationHelper.RUNTIME_DEFAULT));
    final GatewayConfig gateway = LBGatewayConfigParser.parseGateway(rawConfig);
    final NetworkConfig network = LBGatewayConfigParser.parseNetwork(rawConfig);
    return new LaunchBoxConfig(image, hostBinary, volumes, isolationRuntime, gateway, network);
  }
}
