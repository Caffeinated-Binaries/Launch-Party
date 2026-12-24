package com.caffeinatedbinaries.launchparty.launchbox.config;

import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanIsolationHelper;
import com.electronwill.nightconfig.core.UnmodifiableConfig;

import java.util.List;
import java.util.Map;

public class LaunchBoxConfigParser {
  private LaunchBoxConfigParser() {}

  public static LaunchBoxConfig parse(final UnmodifiableConfig rawConfig) {
    final String image = LBConfigUtils.getStringOrDefault(rawConfig, "container.image", "").trim();
    if (image.isEmpty()) {
      throw new IllegalArgumentException("Config 'container.image' must not be blank");
    }
    final String command = LBConfigUtils.getStringOrDefault(rawConfig, "container.command", "").trim();
    final boolean mountCwd = LBConfigUtils.getBooleanOrDefault(rawConfig, "container.mount_cwd", true);
    final boolean setWdToCwd = LBConfigUtils.getBooleanOrDefault(rawConfig, "container.set_wd_to_cwd", true);
    final List<String> volumes = List.copyOf(LBConfigUtils.getStringListOrEmpty(rawConfig, "container.volumes"));
    final Map<String, String> env = LBConfigUtils.getStringMapOrEmpty(rawConfig, "container.env");
    final ContainerConfig container = new ContainerConfig(image, command, mountCwd, setWdToCwd, volumes, env);

    final String hostBinary = LBConfigUtils.getStringOrDefault(rawConfig, "host.binary", "").trim();
    final List<String> ensureDirs = List.copyOf(LBConfigUtils.getStringListOrEmpty(rawConfig, "host.ensure_dirs"));
    final HostConfig host = new HostConfig(hostBinary, ensureDirs);

    final String isolationRuntime = PodmanIsolationHelper.normalizeAndValidateRuntime(
        LBConfigUtils.getStringOrDefault(
            rawConfig,
            "isolation.runtime",
            PodmanIsolationHelper.RUNTIME_DEFAULT));
    final GatewayConfig gateway = LBGatewayConfigParser.parseGateway(rawConfig);
    final NetworkConfig network = LBGatewayConfigParser.parseNetwork(rawConfig);

    return new LaunchBoxConfig(container, host, isolationRuntime, gateway, network);
  }
}
