package com.caffeinatedbinaries.launchparty.agylauncher;

import com.caffeinatedbinaries.launchparty.launchbox.LaunchBoxMain;
import com.caffeinatedbinaries.launchparty.launchbox.LauncherSpec;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public class Main {
  private static final LauncherSpec SPEC = new LauncherSpec(
      "agy",
      ".launchparty-agy",
      "/home/agy",
      "localhost/launchbox/agy:latest",
      "/default-config.toml",
      List.of(),
      Map.of());

  public static void main(String[] args) throws IOException {
    System.exit(LaunchBoxMain.run(SPEC, args));
  }
}
