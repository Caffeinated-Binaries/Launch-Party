package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.List;

public class PodmanInspectProcessBuilder extends AbstractPodmanProcessBuilder<PodmanInspectProcessBuilder> {
  private String format;
  private String target;

  PodmanInspectProcessBuilder() {
    super("inspect");
  }

  @Override
  protected PodmanInspectProcessBuilder self() {
    return this;
  }

  public PodmanInspectProcessBuilder format(final String format) {
    this.format = format;
    return this;
  }

  public PodmanInspectProcessBuilder target(final String target) {
    this.target = target;
    return this;
  }

  @Override
  protected void appendArgs(final List<String> command) {
    if (this.format != null) {
      command.add("--format");
      command.add(this.format);
    }
    command.add(this.target);
  }
}
