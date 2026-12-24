package com.caffeinatedbinaries.launchparty.launchbox.config;

public record LaunchBoxConfig(
    ContainerConfig container,
    HostConfig host,
    String isolationRuntime,
    GatewayConfig gateway,
    NetworkConfig network) implements LBConfig { }
