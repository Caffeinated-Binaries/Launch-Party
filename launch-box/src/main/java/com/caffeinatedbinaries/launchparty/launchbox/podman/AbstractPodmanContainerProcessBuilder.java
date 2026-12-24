package com.caffeinatedbinaries.launchparty.launchbox.podman;

import java.util.*;

public abstract class AbstractPodmanContainerProcessBuilder<SELF extends AbstractPodmanContainerProcessBuilder<SELF>>
    extends AbstractPodmanProcessBuilder<SELF> {
  private final Set<String> shortOps;
  private String name;
  private String hostname;
  private boolean rm;
  private boolean init;
  private String initPath;
  private String userns;
  private String tz;
  private String workdir;
  private String imageReference;
  private String[] imageCommand;
  private final Set<String> volumes;
  private final Map<String, String> env;
  private final Map<String, String> labels;
  private final Set<String> capAdds;
  private final Set<String> capDrops;
  private final Set<String> securityOpts;
  private final Map<String, String> sysctls;
  private final List<String> networks;
  private final List<String> dnsServers;

  protected AbstractPodmanContainerProcessBuilder(final String subCommand) {
    super(subCommand);
    this.shortOps = new HashSet<>();
    this.rm = false;
    this.init = false;
    this.volumes = new HashSet<>();
    this.env = new LinkedHashMap<>();
    this.labels = new LinkedHashMap<>();
    this.capAdds = new LinkedHashSet<>();
    this.capDrops = new LinkedHashSet<>();
    this.securityOpts = new LinkedHashSet<>();
    this.sysctls = new LinkedHashMap<>();
    this.networks = new ArrayList<>();
    this.dnsServers = new ArrayList<>();
  }

  protected void addShortOp(final String shortOp) {
    this.shortOps.add(shortOp);
  }

  public SELF name(final String name) {
    this.name = name;
    return self();
  }

  public SELF hostname(final String hostname) {
    this.hostname = hostname;
    return self();
  }

  public SELF rm() {
    this.rm = true;
    return self();
  }

  public SELF init() {
    this.init = true;
    return self();
  }

  public SELF initPath(final String initPath) {
    this.initPath = initPath;
    return self();
  }

  public SELF interactive() {
    this.shortOps.add("i");
    return self();
  }

  public SELF tty() {
    this.shortOps.add("t");
    return self();
  }

  public SELF userns(final String userns) {
    this.userns = userns;
    return self();
  }

  public SELF tz(final String tz) {
    this.tz = tz;
    return self();
  }

  public SELF workdir(final String workdir) {
    this.workdir = workdir;
    return self();
  }

  public SELF volume(final String volumeDef) {
    this.volumes.add(volumeDef);
    return self();
  }

  public SELF env(final String key, final String value) {
    this.env.put(key, value);
    return self();
  }

  public SELF label(final String key, final String value) {
    this.labels.put(key, value);
    return self();
  }

  public SELF capAdd(final String capability) {
    this.capAdds.add(capability);
    return self();
  }

  public SELF capDrop(final String capability) {
    this.capDrops.add(capability);
    return self();
  }

  public SELF securityOpt(final String securityOpt) {
    this.securityOpts.add(securityOpt);
    return self();
  }

  public SELF sysctl(final String key, final String value) {
    this.sysctls.put(key, value);
    return self();
  }

  public SELF network(final String network) {
    this.networks.add(network);
    return self();
  }

  public SELF dns(final String dnsServer) {
    this.dnsServers.add(dnsServer);
    return self();
  }

  public SELF imageReference(final String imageReference) {
    this.imageReference = imageReference;
    return self();
  }

  public SELF imageCommand(final String... imageCommand) {
    this.imageCommand = imageCommand;
    return self();
  }

  @Override
  protected void appendArgs(final List<String> command) {
    if (this.name != null) {
      command.add("--name");
      command.add(this.name);
    }

    if (this.hostname != null) {
      command.add("--hostname");
      command.add(this.hostname);
    }

    if (this.rm) {
      command.add("--rm");
    }

    if (this.init) {
      command.add("--init");
    }

    if (this.initPath != null) {
      command.add("--init-path");
      command.add(this.initPath);
    }

    if (!this.shortOps.isEmpty()) {
      final StringBuilder stringBuilder = new StringBuilder();
      stringBuilder.append("-");
      this.shortOps.forEach(stringBuilder::append);
      command.add(stringBuilder.toString());
    }

    if (this.userns != null) {
      command.add("--userns");
      command.add(this.userns);
    }

    if (this.tz != null) {
      command.add("--tz");
      command.add(this.tz);
    }

    if (this.workdir != null) {
      command.add("-w");
      command.add(this.workdir);
    }

    this.volumes.forEach(volume -> {
      command.add("-v");
      command.add(volume);
    });

    this.labels.forEach((key, value) -> {
      command.add("--label");
      command.add(key + "=" + value);
    });

    this.capAdds.forEach(capability -> {
      command.add("--cap-add");
      command.add(capability);
    });

    this.capDrops.forEach(capability -> {
      command.add("--cap-drop");
      command.add(capability);
    });

    this.securityOpts.forEach(securityOpt -> {
      command.add("--security-opt");
      command.add(securityOpt);
    });

    this.sysctls.forEach((key, value) -> {
      command.add("--sysctl");
      command.add(key + "=" + value);
    });

    this.networks.forEach(network -> {
      command.add("--network");
      command.add(network);
    });

    this.dnsServers.forEach(dnsServer -> {
      command.add("--dns");
      command.add(dnsServer);
    });

    this.env.forEach((key, value) -> {
      command.add("-e");
      command.add(key + "=" + value); // TODO escape
    });

    command.add(this.imageReference);

    if (this.imageCommand != null) {
      command.addAll(Arrays.asList(this.imageCommand));
    }
  }
}
