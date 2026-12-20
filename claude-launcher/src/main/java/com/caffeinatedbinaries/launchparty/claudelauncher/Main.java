package com.caffeinatedbinaries.launchparty.claudelauncher;

import com.caffeinatedbinaries.launchparty.launchbox.LaunchBoxMain;
import com.caffeinatedbinaries.launchparty.launchbox.LauncherSpec;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public class Main {
  private static final LauncherSpec SPEC = new LauncherSpec(
      "claude",
      ".launchparty-claude",
      "/home/node",
      "localhost/launchbox/claude:latest",
      "/default-config.toml",
      List.of(".claude"),
      Map.of(
          "CLAUDE_CONFIG_DIR", "/home/node/.claude",
          "DISABLE_AUTOUPDATER", "1"));

  public static void main(String[] args) throws IOException {
    System.exit(LaunchBoxMain.run(SPEC, args));
  }
}
