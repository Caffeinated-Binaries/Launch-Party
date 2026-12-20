package com.caffeinatedbinaries.launchparty.launchbox;

import java.util.List;
import java.util.Map;

public record LauncherSpec(
    String appName,
    String launchBoxDirName,
    String containerHome,
    String defaultImage,
    String defaultConfigResource,
    List<String> homeSubdirs,
    Map<String, String> extraEnv) { }
