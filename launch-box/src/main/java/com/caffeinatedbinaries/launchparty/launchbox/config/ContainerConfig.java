package com.caffeinatedbinaries.launchparty.launchbox.config;

import java.util.List;
import java.util.Map;

public record ContainerConfig(
    String image,
    String command,
    boolean mountCwd,
    boolean setWdToCwd,
    List<String> volumes,
    Map<String, String> env) { }
