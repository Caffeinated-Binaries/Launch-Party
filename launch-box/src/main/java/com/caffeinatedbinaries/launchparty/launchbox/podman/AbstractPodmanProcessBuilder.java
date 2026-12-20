package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public abstract class AbstractPodmanProcessBuilder<SELF extends AbstractPodmanProcessBuilder<SELF>> {
  private static final String CONTAINERS_CONF_OVERRIDE_ENV = "CONTAINERS_CONF_OVERRIDE";

  private final String subCommand;
  private String runtime;
  private Path containersConfOverride;
  private ProcessBuilder.Redirect inputRedirect;
  private ProcessBuilder.Redirect outputRedirect;
  private ProcessBuilder.Redirect errorRedirect;

  protected AbstractPodmanProcessBuilder(final String subCommand) {
    this.subCommand = subCommand;
    this.inputRedirect = ProcessBuilder.Redirect.PIPE;
    this.outputRedirect = ProcessBuilder.Redirect.PIPE;
    this.errorRedirect = ProcessBuilder.Redirect.PIPE;
  }

  protected abstract SELF self();

  protected abstract void appendArgs(List<String> command);

  public SELF runtime(final String runtime) {
    this.runtime = runtime;
    return self();
  }

  public SELF containersConfOverride(final Path containersConfPath) {
    this.containersConfOverride = containersConfPath;
    return self();
  }

  public SELF inheritIO() {
    this.inputRedirect = ProcessBuilder.Redirect.INHERIT;
    this.outputRedirect = ProcessBuilder.Redirect.INHERIT;
    this.errorRedirect = ProcessBuilder.Redirect.INHERIT;
    return self();
  }

  public SELF discardOutput() {
    this.outputRedirect = ProcessBuilder.Redirect.DISCARD;
    this.errorRedirect = ProcessBuilder.Redirect.DISCARD;
    return self();
  }

  public ProcessBuilder build() {
    final List<String> command = new ArrayList<>(16);
    command.add("podman");
    if (this.runtime != null && !this.runtime.isBlank()) {
      command.add("--runtime");
      command.add(this.runtime);
    }
    command.add(this.subCommand);

    appendArgs(command);

    final ProcessBuilder processBuilder = new ProcessBuilder(command.toArray(String[]::new));
    if (this.containersConfOverride != null) {
      processBuilder.environment().put(
          CONTAINERS_CONF_OVERRIDE_ENV,
          this.containersConfOverride.toAbsolutePath().normalize().toString());
    }
    processBuilder.redirectInput(this.inputRedirect);
    processBuilder.redirectOutput(this.outputRedirect);
    processBuilder.redirectError(this.errorRedirect);

    return processBuilder;
  }
}
