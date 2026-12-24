package com.caffeinatedbinaries.launchparty.launchbox;

import com.caffeinatedbinaries.launchparty.launchbox.config.LBConfigHelper;
import com.caffeinatedbinaries.launchparty.launchbox.config.LaunchBoxConfig;
import com.caffeinatedbinaries.launchparty.launchbox.config.LaunchBoxConfigParser;
import com.caffeinatedbinaries.launchparty.launchbox.podman.AbstractPodmanContainerProcessBuilder;
import com.caffeinatedbinaries.launchparty.launchbox.podman.GatewayRunner;
import com.caffeinatedbinaries.launchparty.launchbox.podman.NetworkRunner;
import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanIsolationHelper;
import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanProcessBuilder;
import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanProcessHelper;
import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanRmProcessBuilder;
import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanStartProcessBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class LaunchBoxMain {
  private static final String CONFIG_FILE_NAME = "config.toml";
  private static final String PROP_APP_NAME = "launchbox.name";
  private static final String PROP_DIR = "launchbox.dir";

  private LaunchBoxMain() {}

  public static void main(final String[] args) throws IOException {
    System.exit(run(args));
  }

  public static int run(final String[] args) throws IOException {
    final ParsedArgs parsedArgs = ArgumentHelper.parseArgs(args);

    // If this is a training run shortcut exit
    if (parsedArgs.trainAot()) {
      AOTTrainer.train();
      return 0;
    }

    // Resolve launcher name, directory, and config file
    final String appName = resolveAppName();
    final Path launchBoxDir = resolveLaunchBoxDir(appName);
    final Path configFile = launchBoxDir.resolve(CONFIG_FILE_NAME);
    if (Files.notExists(configFile)) {
      System.err.println("Config file not found: " + configFile);
      return 1;
    }

    final LaunchBoxConfig config = LBConfigHelper.load(configFile, LaunchBoxConfigParser::parse);

    // Global shutdown hook setup
    final OrderedDelegatingShutdownHook orderedDelegatingShutdownHook
        = new OrderedDelegatingShutdownHook();
    Runtime.getRuntime().addShutdownHook(new Thread(orderedDelegatingShutdownHook::executeHooks));

    // Bypass sandbox and run the host executable directly if requested
    if (parsedArgs.noSandbox()) {
      return runHostExecutable(
          config.host().binary(),
          parsedArgs.forwardedArgs(),
          parsedArgs.verbose(),
          orderedDelegatingShutdownHook);
    }

    // Ensure configured host directories exist before mounting volumes
    LBConfigHelper.ensureDirectories(config.host().ensureDirs(), launchBoxDir);

    // Build forwarded command (empty command lets the image's ENTRYPOINT/CMD run)
    final String[] forwardedArgs = parsedArgs.forwardedArgs();
    final String configuredCommand = config.container().command();
    final String[] imageCommand;
    if (!configuredCommand.isEmpty()) {
      imageCommand = new String[forwardedArgs.length + 1];
      imageCommand[0] = configuredCommand;
      System.arraycopy(forwardedArgs, 0, imageCommand, 1, forwardedArgs.length);
    } else if (forwardedArgs.length > 0) {
      imageCommand = forwardedArgs;
    } else {
      imageCommand = null;
    }

    // Prepare kernel isolation if configured, we need to generate a config override to turn it on
    final Path containersConfOverridePath;
    if (PodmanIsolationHelper.isRunsc(config.isolationRuntime())) {
      containersConfOverridePath = PodmanIsolationHelper.prepareRunscIsolation(launchBoxDir);
    } else {
      containersConfOverridePath = null;
    }

    // Build podman command
    final String containerNamePrefix = !configuredCommand.isEmpty() ? configuredCommand : appName;
    final String containerName = PodmanProcessHelper.generateContainerName(containerNamePrefix);
    final boolean useGateway = config.gateway().enabled();
    final AbstractPodmanContainerProcessBuilder<?> podmanSandboxTargetProcessBuilder = (useGateway
        ? PodmanProcessBuilder.create()
        : PodmanProcessBuilder.run())
        .name(containerName)
        .hostname(containerName)
        .rm()
        .interactive()
        .userns("keep-id")
        .capDrop("ALL")
        .securityOpt("no-new-privileges")
        .tz("local")
        .env("LAUNCHBOX_CONTAINER_NAME", containerName)
        .env("LAUNCHBOX_RUNTIME", containersConfOverridePath != null ? PodmanIsolationHelper.RUNTIME_RUNSC : "default")
        .imageReference(config.container().image());

    if (imageCommand != null) {
      podmanSandboxTargetProcessBuilder.imageCommand(imageCommand);
    }

    if (config.container().mountCwd() || config.container().setWdToCwd()) {
      final String cwd = Path.of("").toAbsolutePath().normalize().toString();
      if (config.container().mountCwd()) {
        podmanSandboxTargetProcessBuilder.volume(cwd.concat(":").concat(cwd));
      }
      if (config.container().setWdToCwd()) {
        podmanSandboxTargetProcessBuilder.workdir(cwd);
      }
    }

    config.container().env().forEach(podmanSandboxTargetProcessBuilder::env);

    if (containersConfOverridePath != null) {
      podmanSandboxTargetProcessBuilder
          .runtime(PodmanIsolationHelper.RUNTIME_RUNSC)
          .containersConfOverride(containersConfOverridePath);
    }

    // Use bundled launch-wrapper as PID 1 when packaged via jpackage
    final Path initWrapper = resolveInitWrapper();
    if (initWrapper != null) {
      podmanSandboxTargetProcessBuilder.init().initPath(initWrapper.toString());
    }

    // Add volumes from the config
    for (String volumeSpec : config.container().volumes()) {
      podmanSandboxTargetProcessBuilder.volume(LBConfigHelper.resolveVolume(volumeSpec, launchBoxDir));
    }

    // If terminal do terminal only flags
    final boolean isTerminal = System.console() != null && System.console().isTerminal();
    if (isTerminal) {
      podmanSandboxTargetProcessBuilder.tty();

      // term color
      final String term = System.getenv("TERM");
      podmanSandboxTargetProcessBuilder.env("TERM", (term != null && !term.isBlank()) ? term : "xterm-256color");
      final String colorTerm = System.getenv("COLORTERM");
      if (colorTerm != null && !colorTerm.isBlank()) {
        podmanSandboxTargetProcessBuilder.env("COLORTERM", colorTerm);
      }
    }

    final ProcessRunner processRunner = new ProcessRunner();

    // Run network + gateway (if enabled) and sandbox container, tearing down in reverse order
    final int exitCode;
    try (NetworkRunner network = useGateway
            ? NetworkRunner.create(
                containerName + "-net",
                processRunner,
                parsedArgs.verbose(),
                orderedDelegatingShutdownHook::registerShutdownHook,
                orderedDelegatingShutdownHook::unregisterShutdownHook)
            : null;
         GatewayRunner gateway = useGateway
            ? GatewayRunner.start(
                containerName + "-gw",
                network.networkName(),
                config.gateway(),
                config.network(),
                processRunner,
                parsedArgs.verbose(),
                orderedDelegatingShutdownHook::registerShutdownHook,
                orderedDelegatingShutdownHook::unregisterShutdownHook)
            : null) {

      // Pre-register container cleanup hook (LIFO: runs before gateway and network teardown)
      orderedDelegatingShutdownHook.registerShutdownHook(
          createPodmanShutdownHook(processRunner, containerName, containersConfOverridePath));

      // The main process
      final ProcessBuilder mainProcessBuilder;

      // If gateway is on
      if (gateway != null) {
        // Configure container for gateway
        gateway.configureContainer(podmanSandboxTargetProcessBuilder);

        // Run create container
        final ProcessBuilder createProcess = podmanSandboxTargetProcessBuilder.build();
        if (parsedArgs.verbose()) {
          if (containersConfOverridePath != null) {
            System.out.println("CONTAINERS_CONF_OVERRIDE=" + containersConfOverridePath);
          }
          System.out.println(createProcess.command());
        }
        final ProcessResult createResult = processRunner.runAndCapture(createProcess);
        if (createResult.exitCode() != 0) {
          throw new IllegalStateException(
              "Failed to create container '" + containerName + "': " + createResult.stderr().trim());
        }

        // Route container
        gateway.routeContainer(containerName, containersConfOverridePath, parsedArgs.verbose());

        // Set main process as the start and attach of container
        final PodmanStartProcessBuilder startBuilder = PodmanProcessBuilder.start()
            .attach()
            .interactive()
            .container(containerName)
            .inheritIO();
        if (containersConfOverridePath != null) {
          startBuilder.containersConfOverride(containersConfOverridePath);
        }
        mainProcessBuilder = startBuilder.build();
        if (parsedArgs.verbose()) {
          System.out.println(mainProcessBuilder.command());
        }
      }
      // When gateway is off we start the launch process is run
      else {
        mainProcessBuilder = podmanSandboxTargetProcessBuilder
            .env("LAUNCHBOX_NETWORK", "open")
            .inheritIO()
            .build();
        if (parsedArgs.verbose()) {
          if (containersConfOverridePath != null) {
            System.out.println("CONTAINERS_CONF_OVERRIDE=" + containersConfOverridePath);
          }
          System.out.println(mainProcessBuilder.command());
        }
      }

      // Run and forward exit code
      exitCode = processRunner.runProcessSynchronously(
          mainProcessBuilder,
          orderedDelegatingShutdownHook::registerShutdownHook,
          orderedDelegatingShutdownHook::unregisterShutdownHook);
    }
    return exitCode;
  }

  private static int runHostExecutable(final String hostBinary,
                                       final String[] forwardedArgs,
                                       final boolean verbose,
                                       final OrderedDelegatingShutdownHook shutdownHook) throws IOException {
    if (hostBinary == null || hostBinary.isBlank()) {
      System.err.println("Real executable not set");
      return 1;
    }

    final Path executablePath = (hostBinary.startsWith("~/")
        ? Path.of(System.getProperty("user.home"), hostBinary.substring(2))
        : Path.of(hostBinary)).toAbsolutePath().normalize();

    if (!Files.isRegularFile(executablePath) || !Files.isExecutable(executablePath)) {
      System.err.println("Real executable at " + executablePath + " not found");
      return 1;
    }

    final String[] command = new String[forwardedArgs.length + 1];
    command[0] = executablePath.toString();
    System.arraycopy(forwardedArgs, 0, command, 1, forwardedArgs.length);

    final ProcessBuilder processBuilder = new ProcessBuilder(command).inheritIO();
    if (verbose) {
      System.out.println(processBuilder.command());
    }

    final ProcessRunner processRunner = new ProcessRunner();
    return processRunner.runProcessSynchronously(
        processBuilder,
        shutdownHook::registerShutdownHook,
        shutdownHook::unregisterShutdownHook);
  }

  private static Runnable createPodmanShutdownHook(final ProcessRunner processRunner,
                                                   final String containerName,
                                                   final Path containersConfOverridePath) {
    final PodmanRmProcessBuilder cleanupProcessBuilder = PodmanProcessBuilder.rm()
        .container(containerName)
        .force()
        .ignore()
        .time(3)
        .discardOutput();
    if (containersConfOverridePath != null) {
      cleanupProcessBuilder.containersConfOverride(containersConfOverridePath);
    }
    return () -> {
      try {
        processRunner.runProcessSynchronously(cleanupProcessBuilder.build());
      } catch (IOException e) {
        e.printStackTrace(); // TODO log
      }
    };
  }

  private static String resolveAppName() {
    final String explicitName = System.getProperty(PROP_APP_NAME);
    if (explicitName != null && !explicitName.isBlank()) {
      return explicitName.trim();
    }
    throw new IllegalStateException(
        "Cannot determine launcher name (set -D" + PROP_APP_NAME + "=<name>)");
  }

  private static Path resolveLaunchBoxDir(final String appName) {
    final String explicitDir = System.getProperty(PROP_DIR);
    if (explicitDir != null && !explicitDir.isBlank()) {
      final Path rawPath = Path.of(explicitDir.trim());
      return rawPath.isAbsolute()
          ? rawPath.normalize()
          : Path.of(System.getProperty("user.home")).resolve(rawPath).toAbsolutePath().normalize();
    }
    return Path.of(System.getProperty("user.home"), ".launchparty-" + appName);
  }

  private static Path resolveInitWrapper() {
    final String appPath = System.getProperty("jpackage.app-path");
    if (appPath == null || appPath.isBlank()) {
      return null;
    }
    final Path appBin = Path.of(appPath).toAbsolutePath().normalize();
    final Path appRoot = appBin.getParent() != null ? appBin.getParent().getParent() : null;
    if (appRoot == null) {
      return null;
    }
    final Path wrapper = appRoot.resolve("lib").resolve("app").resolve("launch-wrapper");
    return Files.isExecutable(wrapper) ? wrapper : null;
  }
}
