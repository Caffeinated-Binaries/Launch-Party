package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.Arrays;
import java.util.List;

public class PodmanUnshareProcessBuilder extends AbstractPodmanProcessBuilder<PodmanUnshareProcessBuilder> {
  private String[] command;

  PodmanUnshareProcessBuilder() {
    super("unshare");
  }

  @Override
  protected PodmanUnshareProcessBuilder self() {
    return this;
  }

  public PodmanUnshareProcessBuilder command(final String... command) {
    this.command = command;
    return this;
  }

  @Override
  protected void appendArgs(final List<String> command) {
    if (this.command != null) {
      command.addAll(Arrays.asList(this.command));
    }
  }
}
