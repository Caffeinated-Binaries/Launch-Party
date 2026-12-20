package com.caffeinatedbinaries.launchparty.launchbox.podman;

public class PodmanRunProcessBuilder
    extends AbstractPodmanContainerProcessBuilder<PodmanRunProcessBuilder> {
  PodmanRunProcessBuilder() {
    super("run");
  }

  @Override
  protected PodmanRunProcessBuilder self() {
    return this;
  }

  public PodmanRunProcessBuilder detach() {
    addShortOp("d");
    return this;
  }
}
