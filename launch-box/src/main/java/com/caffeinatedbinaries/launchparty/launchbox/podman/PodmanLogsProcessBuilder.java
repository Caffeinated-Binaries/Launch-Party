package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.List;

public class PodmanLogsProcessBuilder extends AbstractPodmanProcessBuilder<PodmanLogsProcessBuilder> {
  private String container;

  PodmanLogsProcessBuilder() {
    super("logs");
  }

  @Override
  protected PodmanLogsProcessBuilder self() {
    return this;
  }

  public PodmanLogsProcessBuilder container(final String containerName) {
    this.container = containerName;
    return this;
  }

  @Override
  protected void appendArgs(final List<String> command) {
    command.add(this.container);
  }
}
