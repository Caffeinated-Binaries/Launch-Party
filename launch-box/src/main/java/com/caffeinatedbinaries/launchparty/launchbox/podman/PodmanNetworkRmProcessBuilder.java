package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.ArrayList;
import java.util.List;

public class PodmanNetworkRmProcessBuilder
    extends AbstractPodmanProcessBuilder<PodmanNetworkRmProcessBuilder> {
  private boolean force;
  private final List<String> networks;

  PodmanNetworkRmProcessBuilder() {
    super("network");
    this.force = false;
    this.networks = new ArrayList<>(1);
  }

  @Override
  protected PodmanNetworkRmProcessBuilder self() {
    return this;
  }

  public PodmanNetworkRmProcessBuilder force() {
    this.force = true;
    return this;
  }

  public PodmanNetworkRmProcessBuilder network(final String networkName) {
    this.networks.add(networkName);
    return this;
  }

  @Override
  protected void appendArgs(final List<String> command) {
    command.add("rm");

    if (this.force) {
      command.add("--force");
    }

    command.addAll(this.networks);
  }
}
