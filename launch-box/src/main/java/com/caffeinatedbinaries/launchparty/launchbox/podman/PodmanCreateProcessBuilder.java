package com.caffeinatedbinaries.launchparty.launchbox.podman;

public class PodmanCreateProcessBuilder
    extends AbstractPodmanContainerProcessBuilder<PodmanCreateProcessBuilder> {
  PodmanCreateProcessBuilder() {
    super("create");
  }

  @Override
  protected PodmanCreateProcessBuilder self() {
    return this;
  }
}
