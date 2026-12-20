package com.caffeinatedbinaries.launchparty.launchbox.config;

import java.util.List;

public record LaunchBoxConfig(
    String image,
    String hostBinary,
    List<String> volumes,
    String isolationRuntime,
    GatewayConfig gateway,
    NetworkConfig network) implements LBConfig { }
