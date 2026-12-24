package com.caffeinatedbinaries.launchparty.launchbox.config;

import java.util.List;

public record HostConfig(
    String binary,
    List<String> ensureDirs) { }
