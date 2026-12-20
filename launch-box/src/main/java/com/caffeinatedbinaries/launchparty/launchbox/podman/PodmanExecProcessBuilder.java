package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.Arrays;
import java.util.List;

public class PodmanExecProcessBuilder extends AbstractPodmanProcessBuilder<PodmanExecProcessBuilder> {
  private String container;
  private String[] command;

  PodmanExecProcessBuilder() {
    super("exec");
  }

  @Override
  protected PodmanExecProcessBuilder self() {
    return this;
  }

  public PodmanExecProcessBuilder container(final String containerName) {
    this.container = containerName;
    return this;
  }

  public PodmanExecProcessBuilder command(final String... command) {
    this.command = command;
    return this;
  }

  @Override
  protected void appendArgs(final List<String> command) {
    command.add(this.container);
    if (this.command != null) {
      command.addAll(Arrays.asList(this.command));
    }
  }
}
