package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PodmanNetworkCreateProcessBuilder
    extends AbstractPodmanProcessBuilder<PodmanNetworkCreateProcessBuilder> {
  private boolean internal;
  private boolean disableDns;
  private final Map<String, String> labels;
  private String name;

  PodmanNetworkCreateProcessBuilder() {
    super("network");
    this.internal = false;
    this.disableDns = false;
    this.labels = new LinkedHashMap<>();
  }

  @Override
  protected PodmanNetworkCreateProcessBuilder self() {
    return this;
  }

  public PodmanNetworkCreateProcessBuilder internal() {
    this.internal = true;
    return this;
  }

  public PodmanNetworkCreateProcessBuilder disableDns() {
    this.disableDns = true;
    return this;
  }

  public PodmanNetworkCreateProcessBuilder label(final String key, final String value) {
    this.labels.put(key, value);
    return this;
  }

  public PodmanNetworkCreateProcessBuilder name(final String networkName) {
    this.name = networkName;
    return this;
  }

  @Override
  protected void appendArgs(final List<String> command) {
    command.add("create");

    if (this.internal) {
      command.add("--internal");
    }

    if (this.disableDns) {
      command.add("--disable-dns");
    }

    this.labels.forEach((key, value) -> {
      command.add("--label");
      command.add(key + "=" + value);
    });

    command.add(this.name);
  }
}
