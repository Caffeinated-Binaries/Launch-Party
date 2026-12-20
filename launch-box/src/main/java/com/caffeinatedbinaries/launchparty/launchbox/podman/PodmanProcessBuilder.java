package com.caffeinatedbinaries.launchparty.launchbox.podman;

public final class PodmanProcessBuilder {
  private PodmanProcessBuilder() {}

  public static PodmanRunProcessBuilder run() {
    return new PodmanRunProcessBuilder();
  }

  public static PodmanCreateProcessBuilder create() {
    return new PodmanCreateProcessBuilder();
  }

  public static PodmanInitProcessBuilder init() {
    return new PodmanInitProcessBuilder();
  }

  public static PodmanStartProcessBuilder start() {
    return new PodmanStartProcessBuilder();
  }

  public static PodmanUnshareProcessBuilder unshare() {
    return new PodmanUnshareProcessBuilder();
  }

  public static PodmanRmProcessBuilder rm() {
    return new PodmanRmProcessBuilder();
  }

  public static PodmanExecProcessBuilder exec() {
    return new PodmanExecProcessBuilder();
  }

  public static PodmanInspectProcessBuilder inspect() {
    return new PodmanInspectProcessBuilder();
  }

  public static PodmanLogsProcessBuilder logs() {
    return new PodmanLogsProcessBuilder();
  }

  public static PodmanNetworkCreateProcessBuilder networkCreate() {
    return new PodmanNetworkCreateProcessBuilder();
  }

  public static PodmanNetworkRmProcessBuilder networkRm() {
    return new PodmanNetworkRmProcessBuilder();
  }
}
