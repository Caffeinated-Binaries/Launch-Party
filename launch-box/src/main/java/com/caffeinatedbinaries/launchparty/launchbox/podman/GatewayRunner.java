package com.caffeinatedbinaries.launchparty.launchbox.podman;

import com.caffeinatedbinaries.launchparty.launchbox.ProcessResult;
import com.caffeinatedbinaries.launchparty.launchbox.ProcessRunner;
import com.caffeinatedbinaries.launchparty.launchbox.config.GatewayConfig;
import com.caffeinatedbinaries.launchparty.launchbox.config.NetworkConfig;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public final class GatewayRunner implements AutoCloseable {
  private static final String EXTERNAL_NETWORK = "podman";
  private static final int PROXY_PORT = 3128;
  private static final String NO_PROXY_VALUE = "localhost,127.0.0.1,::1";
  private static final Duration DEFAULT_READY_TIMEOUT = Duration.ofSeconds(20);
  private static final long READY_POLL_INTERVAL_MS = 200L;
  private static final int STOP_TIMEOUT_SECONDS = 3;
  private static final String READY_SCRIPT = "ready.sh";

  private final String containerName;
  private final String internalNetworkName;
  private final NetworkConfig networkConfig;
  private final ProcessRunner processRunner;
  private final Runnable shutdownHook;
  private final Consumer<Runnable> cleanupHookUnregister;
  private final AtomicBoolean closed;
  private String ipAddress;

  private GatewayRunner(
      final String containerName,
      final String internalNetworkName,
      final NetworkConfig networkConfig,
      final ProcessRunner processRunner,
      final Consumer<Runnable> cleanupHookRegister,
      final Consumer<Runnable> cleanupHookUnregister) {
    this.containerName = containerName;
    this.internalNetworkName = internalNetworkName;
    this.networkConfig = networkConfig;
    this.processRunner = processRunner;
    this.cleanupHookUnregister = cleanupHookUnregister;
    this.closed = new AtomicBoolean(false);
    this.shutdownHook = this::stopQuietly;

    if (cleanupHookRegister != null) {
      cleanupHookRegister.accept(this.shutdownHook);
    }
  }

  public static GatewayRunner start(
      final String containerName,
      final String internalNetworkName,
      final GatewayConfig gatewayConfig,
      final NetworkConfig networkConfig,
      final ProcessRunner processRunner,
      final boolean verbose,
      final Consumer<Runnable> cleanupHookRegister,
      final Consumer<Runnable> cleanupHookUnregister) throws IOException {
    if (networkConfig.http().isEmpty() && networkConfig.other().isEmpty()) {
      System.err.println(
          "Warning: [network] in config.toml allows nothing; the container will have no outbound network access.");
    }

    final GatewayRunner runner = new GatewayRunner(
        containerName, internalNetworkName, networkConfig, processRunner, cleanupHookRegister, cleanupHookUnregister);

    try {
      final ProcessBuilder startProcess = PodmanProcessBuilder.run()
          .detach()
          .name(containerName)
          .network(EXTERNAL_NETWORK)
          .network(internalNetworkName)
          .capAdd("NET_ADMIN")
          .sysctl("net.ipv4.ip_forward", "1")
          .env("GW_HTTP", String.join(" ", networkConfig.http()))
          .env("GW_OTHER", String.join(" ", networkConfig.other()))
          .imageReference(gatewayConfig.image())
          .build();

      if (verbose) {
        System.out.println(startProcess.command());
      }

      final ProcessResult startResult = processRunner.runAndCapture(startProcess);
      if (startResult.exitCode() != 0) {
        throw new IllegalStateException(
            "Failed to start gateway container '" + containerName + "': " + startResult.stderr().trim());
      }

      runner.waitUntilReady(DEFAULT_READY_TIMEOUT);
      runner.ipAddress = runner.resolveIpAddress();
      return runner;
    } catch (Throwable t) {
      runner.close();
      throw t;
    }
  }

  public String containerName() {
    return this.containerName;
  }

  public String ipAddress() {
    return this.ipAddress;
  }

  /**
   * Configures a sandbox container builder to attach to the internal network, use the gateway for
   * DNS, export standard HTTP(S)_PROXY / NO_PROXY variables pointing at Squid, and expose
   * LAUNCHBOX_* network awareness env vars.
   */
  public void configureContainer(final AbstractPodmanContainerProcessBuilder<?> containerBuilder) {
    final String proxyUrl = "http://" + this.ipAddress + ":" + PROXY_PORT;
    containerBuilder
        .network(this.internalNetworkName)
        .dns(this.ipAddress)
        .env("HTTPS_PROXY", proxyUrl)
        .env("HTTP_PROXY", proxyUrl)
        .env("https_proxy", proxyUrl)
        .env("http_proxy", proxyUrl)
        .env("NO_PROXY", NO_PROXY_VALUE)
        .env("no_proxy", NO_PROXY_VALUE)
        .env("LAUNCHBOX_NETWORK", "filtered")
        .env("LAUNCHBOX_HTTP", String.join(" ", this.networkConfig.http()))
        .env("LAUNCHBOX_OTHER", String.join(" ", this.networkConfig.other()));
  }

  /**
   * Initializes a created sandbox container and sets its default route to this gateway from the
   * host user namespace (so the sandbox container never needs CAP_NET_ADMIN).
   */
  public void routeContainer(
      final String targetContainerName,
      final Path containersConfOverridePath,
      final boolean verbose) throws IOException {
    final PodmanInitProcessBuilder initBuilder = PodmanProcessBuilder.init()
        .container(targetContainerName);
    if (containersConfOverridePath != null) {
      initBuilder.containersConfOverride(containersConfOverridePath);
    }
    final ProcessBuilder initProcess = initBuilder.build();
    if (verbose) {
      System.out.println(initProcess.command());
    }
    final ProcessResult initResult = this.processRunner.runAndCapture(initProcess);
    if (initResult.exitCode() != 0) {
      throw new IllegalStateException(
          "Failed to initialize container '" + targetContainerName + "': " + initResult.stderr().trim());
    }

    final ProcessBuilder inspectNetns = PodmanProcessBuilder.inspect()
        .format("{{.NetworkSettings.SandboxKey}}")
        .target(targetContainerName)
        .build();
    final ProcessResult netnsResult = this.processRunner.runAndCapture(inspectNetns);
    final String netns = netnsResult.stdout().trim();
    if (netnsResult.exitCode() != 0 || netns.isEmpty()) {
      throw new IllegalStateException(
          "No network namespace found for container '" + targetContainerName + "': " + netnsResult.stderr().trim());
    }

    final ProcessBuilder routeProcess = PodmanProcessBuilder.unshare()
        .command("nsenter", "--net=" + netns, "ip", "route", "replace", "default", "via", this.ipAddress)
        .build();
    if (verbose) {
      System.out.println(routeProcess.command());
    }
    final ProcessResult routeResult = this.processRunner.runAndCapture(routeProcess);
    if (routeResult.exitCode() != 0) {
      throw new IllegalStateException(
          "Failed to set default route for container '" + targetContainerName + "': " + routeResult.stderr().trim());
    }
  }

  @Override
  public void close() throws IOException {
    if (this.cleanupHookUnregister != null) {
      this.cleanupHookUnregister.accept(this.shutdownHook);
    }
    stopOnce();
  }

  private void stopOnce() throws IOException {
    if (!this.closed.compareAndSet(false, true)) {
      return;
    }
    final ProcessBuilder rmBuilder = PodmanProcessBuilder.rm()
        .container(this.containerName)
        .force()
        .ignore()
        .time(STOP_TIMEOUT_SECONDS)
        .discardOutput()
        .build();
    this.processRunner.runProcessSynchronously(rmBuilder);
  }

  private void stopQuietly() {
    try {
      stopOnce();
    } catch (IOException e) {
      e.printStackTrace(); // TODO log
    }
  }

  private String resolveIpAddress() throws IOException {
    final ProcessBuilder inspectIp = PodmanProcessBuilder.inspect()
        .format("{{(index .NetworkSettings.Networks \"" + this.internalNetworkName + "\").IPAddress}}")
        .target(this.containerName)
        .build();
    final ProcessResult result = this.processRunner.runAndCapture(inspectIp);
    final String ip = result.stdout().trim();
    if (result.exitCode() != 0 || ip.isEmpty()) {
      throw new IllegalStateException(
          "No IP address for gateway '" + this.containerName + "' on network '"
              + this.internalNetworkName + "': " + result.stderr().trim());
    }
    return ip;
  }

  private void waitUntilReady(final Duration timeout) throws IOException {
    final long deadlineNanos = System.nanoTime() + timeout.toNanos();
    final ProcessBuilder readyBuilder = PodmanProcessBuilder.exec()
        .container(this.containerName)
        .command(READY_SCRIPT)
        .build();

    String reason = "not ready after " + timeout.toSeconds() + "s";
    String lastStderr = "";

    while (System.nanoTime() < deadlineNanos) {
      final ProcessResult readyResult = this.processRunner.runAndCapture(readyBuilder);
      if (readyResult.exitCode() == 0) {
        return;
      }
      lastStderr = readyResult.stderr().trim();

      if (!isRunning()) {
        reason = "stopped";
        break;
      }

      try {
        Thread.sleep(READY_POLL_INTERVAL_MS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        reason = "interrupted";
        break;
      }
    }

    final String logs = readLogsQuietly();
    final StringBuilder message = new StringBuilder();
    message.append("Gateway '").append(this.containerName).append("' ").append(reason);
    if (!lastStderr.isEmpty()) {
      message.append(": ").append(lastStderr);
    }
    if (!logs.isBlank()) {
      message.append("\n").append(logs);
    }
    throw new IllegalStateException(message.toString());
  }

  private boolean isRunning() throws IOException {
    final ProcessBuilder inspectBuilder = PodmanProcessBuilder.inspect()
        .format("{{.State.Running}}")
        .target(this.containerName)
        .build();
    final ProcessResult result = this.processRunner.runAndCapture(inspectBuilder);
    return result.exitCode() == 0 && "true".equals(result.stdout().trim());
  }

  private String readLogsQuietly() {
    try {
      final ProcessBuilder logsBuilder = PodmanProcessBuilder.logs()
          .container(this.containerName)
          .build();
      final ProcessResult result = this.processRunner.runAndCapture(logsBuilder);
      return result.stdout() + result.stderr();
    } catch (IOException e) {
      return "";
    }
  }
}
