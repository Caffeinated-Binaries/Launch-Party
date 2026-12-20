package com.caffeinatedbinaries.launchparty.launchbox.podman;

import com.caffeinatedbinaries.launchparty.launchbox.ProcessResult;
import com.caffeinatedbinaries.launchparty.launchbox.ProcessRunner;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public final class NetworkRunner implements AutoCloseable {
  private final String networkName;
  private final ProcessRunner processRunner;
  private final Runnable shutdownHook;
  private final Consumer<Runnable> cleanupHookUnregister;
  private final AtomicBoolean closed;

  private NetworkRunner(
      final String networkName,
      final ProcessRunner processRunner,
      final Consumer<Runnable> cleanupHookRegister,
      final Consumer<Runnable> cleanupHookUnregister) {
    this.networkName = networkName;
    this.processRunner = processRunner;
    this.cleanupHookUnregister = cleanupHookUnregister;
    this.closed = new AtomicBoolean(false);
    this.shutdownHook = this::removeQuietly;

    if (cleanupHookRegister != null) {
      cleanupHookRegister.accept(this.shutdownHook);
    }
  }

  public static NetworkRunner create(
      final String networkName,
      final ProcessRunner processRunner,
      final boolean verbose,
      final Consumer<Runnable> cleanupHookRegister,
      final Consumer<Runnable> cleanupHookUnregister) throws IOException {
    final NetworkRunner runner = new NetworkRunner(
        networkName, processRunner, cleanupHookRegister, cleanupHookUnregister);

    try {
      final ProcessBuilder createProcess = PodmanProcessBuilder.networkCreate()
          .internal()
          .disableDns()
          .name(networkName)
          .build();

      if (verbose) {
        System.out.println(createProcess.command());
      }

      final ProcessResult result = processRunner.runAndCapture(createProcess);
      if (result.exitCode() != 0) {
        throw new IllegalStateException(
            "Failed to create internal network '" + networkName + "': " + result.stderr().trim());
      }

      return runner;
    } catch (Throwable t) {
      runner.close();
      throw t;
    }
  }

  public String networkName() {
    return this.networkName;
  }

  @Override
  public void close() throws IOException {
    if (this.cleanupHookUnregister != null) {
      this.cleanupHookUnregister.accept(this.shutdownHook);
    }
    removeOnce();
  }

  private void removeOnce() throws IOException {
    if (!this.closed.compareAndSet(false, true)) {
      return;
    }
    final ProcessBuilder rmBuilder = PodmanProcessBuilder.networkRm()
        .force()
        .network(this.networkName)
        .discardOutput()
        .build();
    this.processRunner.runProcessSynchronously(rmBuilder);
  }

  private void removeQuietly() {
    try {
      removeOnce();
    } catch (IOException e) {
      e.printStackTrace(); // TODO log
    }
  }
}
