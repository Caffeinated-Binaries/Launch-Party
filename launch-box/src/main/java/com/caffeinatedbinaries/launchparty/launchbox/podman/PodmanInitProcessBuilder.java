package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.List;

public class PodmanInitProcessBuilder extends AbstractPodmanProcessBuilder<PodmanInitProcessBuilder> {
  private String container;

  PodmanInitProcessBuilder() {
    super("init");
  }

  @Override
  protected PodmanInitProcessBuilder self() {
    return this;
  }

  public PodmanInitProcessBuilder container(final String containerName) {
    this.container = containerName;
    return this;
  }

  @Override
  protected void appendArgs(final List<String> command) {
    command.add(this.container);
  }
}
