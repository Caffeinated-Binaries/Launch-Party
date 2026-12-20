package com.caffeinatedbinaries.launchparty.launchbox;

import com.caffeinatedbinaries.launchparty.launchbox.config.LBConfig;
import com.caffeinatedbinaries.launchparty.launchbox.config.LBConfigHelper;
import com.caffeinatedbinaries.launchparty.launchbox.config.LBConfigParser;
import com.caffeinatedbinaries.launchparty.launchbox.config.LBGatewayConfigParser;
import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanIsolationHelper;
import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanProcessBuilder;
import com.caffeinatedbinaries.launchparty.launchbox.podman.PodmanProcessHelper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class AOTTrainer {
  private static final String SAMPLE_TOML = """
      image = "localhost/launchbox/train:latest"
      volumes = [
        "/tmp:/tmp:ro",
      ]

      [isolation]
      runtime = ""

      [gateway]
      enabled = true
      image = "launchbox-gateway"

      [network]
      http = ["example.com", "*.example.com"]
      other = ["example.com:22"]
      """;

  private AOTTrainer() {}

  public static void train() throws IOException {
    train(null, null);
  }

  public static void train(
      final String defaultConfigResource,
      final LBConfigParser<?> configParser) throws IOException {
    // Shutdown hook
    final OrderedDelegatingShutdownHook shutdownHook = new OrderedDelegatingShutdownHook();
    Runtime.getRuntime().addShutdownHook(new Thread(shutdownHook::executeHooks));

    // Filesystem + console/env paths
    final Path cwd = Path.of("").toAbsolutePath().normalize();
    Files.exists(cwd);
    if (System.console() != null) {
      System.console().isTerminal();
    }
    System.getenv("TERM");

    // TOML parser + LBConfigHelper + volume resolution
    LBConfigHelper.parseString(SAMPLE_TOML, raw -> {
      raw.get("image");
      raw.get("volumes");
      raw.get("isolation.runtime");
      LBGatewayConfigParser.parseGateway(raw);
      LBGatewayConfigParser.parseNetwork(raw);
      return new LBConfig() {};
    });
    PodmanIsolationHelper.isRunsc(PodmanIsolationHelper.RUNTIME_DEFAULT);
    PodmanIsolationHelper.isRunsc(PodmanIsolationHelper.RUNTIME_RUNSC);
    if (defaultConfigResource != null && configParser != null) {
      LBConfigHelper.parseResource(defaultConfigResource, configParser);
    }
    final String resolvedVolume = LBConfigHelper.resolveVolume(cwd + ":" + cwd + ":ro", cwd);

    // PodmanProcessBuilder + ProcessRunner
    final String containerName = PodmanProcessHelper.generateContainerName("train");
    final Path sampleContainersConf = cwd.resolve("containers.conf");
    final ProcessBuilder processBuilder = PodmanProcessBuilder.run()
        .runtime(PodmanIsolationHelper.RUNTIME_RUNSC)
        .containersConfOverride(sampleContainersConf)
        .name(containerName)
        .rm()
        .init()
        .initPath("/tmp/launch-wrapper")
        .interactive()
        .tty()
        .volume(resolvedVolume)
        .userns("keep-id")
        .workdir(cwd.toString())
        .env("HOME", "/home/train")
        .env("TERM", "xterm-256color")
        .imageReference("localhost/launchbox/train:latest")
        .imageCommand("true")
        .inheritIO()
        .build();

    PodmanProcessBuilder.rm()
        .containersConfOverride(sampleContainersConf)
        .container(containerName)
        .force()
        .ignore()
        .time(3)
        .discardOutput()
        .build();

    PodmanProcessBuilder.run()
        .detach()
        .name(containerName + "-gw")
        .label("launchbox.role", "gateway")
        .capAdd("NET_ADMIN")
        .sysctl("net.ipv4.ip_forward", "1")
        .env("GW_HTTP", "example.com")
        .env("GW_OTHER", "")
        .imageReference(LBGatewayConfigParser.DEFAULT_GATEWAY_IMAGE)
        .build();

    PodmanProcessBuilder.exec()
        .container(containerName + "-gw")
        .command("ready.sh")
        .build();

    PodmanProcessBuilder.inspect()
        .format("{{.State.Running}}")
        .target(containerName + "-gw")
        .build();

    PodmanProcessBuilder.logs()
        .container(containerName + "-gw")
        .build();

    PodmanProcessBuilder.networkCreate()
        .internal()
        .disableDns()
        .label("launchbox.role", "network")
        .name(containerName + "-net")
        .build();

    PodmanProcessBuilder.networkRm()
        .force()
        .network(containerName + "-net")
        .build();

    PodmanProcessBuilder.create()
        .name(containerName)
        .network(containerName + "-net")
        .dns("10.89.0.2")
        .imageReference("localhost/launchbox/train:latest")
        .build();

    PodmanProcessBuilder.init()
        .containersConfOverride(sampleContainersConf)
        .container(containerName)
        .build();

    PodmanProcessBuilder.start()
        .containersConfOverride(sampleContainersConf)
        .attach()
        .interactive()
        .container(containerName)
        .build();

    PodmanProcessBuilder.unshare()
        .command("nsenter", "--net=/tmp/netns", "ip", "route", "replace", "default", "via", "10.89.0.2")
        .build();

    processBuilder.command("true");

    final ProcessRunner processRunner = new ProcessRunner();
    processRunner.runProcessSynchronously(
        processBuilder,
        shutdownHook::registerShutdownHook,
        shutdownHook::unregisterShutdownHook);
    processRunner.runProcessSynchronously(processBuilder);
    processRunner.runAndCapture(new ProcessBuilder("true"));
  }
}
