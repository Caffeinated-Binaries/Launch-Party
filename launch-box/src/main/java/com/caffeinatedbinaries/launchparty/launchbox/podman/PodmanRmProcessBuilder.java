package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.ArrayList;
import java.util.List;

public class PodmanRmProcessBuilder extends AbstractPodmanProcessBuilder<PodmanRmProcessBuilder> {
  private boolean force;
  private boolean ignore;
  private Integer time;
  private final List<String> containers;

  PodmanRmProcessBuilder() {
    super("rm");
    this.force = false;
    this.ignore = false;
    this.containers = new ArrayList<>(1);
  }

  @Override
  protected PodmanRmProcessBuilder self() {
    return this;
  }

  public PodmanRmProcessBuilder force() {
    this.force = true;
    return this;
  }

  public PodmanRmProcessBuilder ignore() {
    this.ignore = true;
    return this;
  }

  public PodmanRmProcessBuilder time(final int seconds) {
    this.time = seconds;
    return this;
  }

  public PodmanRmProcessBuilder container(final String containerName) {
    this.containers.add(containerName);
    return this;
  }

  @Override
  protected void appendArgs(final List<String> command) {
    if (this.force) {
      command.add("--force");
    }

    if (this.ignore) {
      command.add("--ignore");
    }

    if (this.time != null) {
      command.add("-t");
      command.add(String.valueOf(this.time));
    }

    command.addAll(this.containers);
  }
}
