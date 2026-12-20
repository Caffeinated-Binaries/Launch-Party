package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.List;

public class PodmanStartProcessBuilder extends AbstractPodmanProcessBuilder<PodmanStartProcessBuilder> {
  private boolean attach;
  private boolean interactive;
  private String container;

  PodmanStartProcessBuilder() {
    super("start");
    this.attach = false;
    this.interactive = false;
  }

  @Override
  protected PodmanStartProcessBuilder self() {
    return this;
  }

  public PodmanStartProcessBuilder attach() {
    this.attach = true;
    return this;
  }

  public PodmanStartProcessBuilder interactive() {
    this.interactive = true;
    return this;
  }

  public PodmanStartProcessBuilder container(final String containerName) {
    this.container = containerName;
    return this;
  }

  @Override
  protected void appendArgs(final List<String> command) {
    if (this.attach) {
      command.add("--attach");
    }
    if (this.interactive) {
      command.add("--interactive");
    }
    command.add(this.container);
  }
}
