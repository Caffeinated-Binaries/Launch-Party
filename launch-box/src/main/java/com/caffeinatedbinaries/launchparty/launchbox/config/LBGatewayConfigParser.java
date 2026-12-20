package com.caffeinatedbinaries.launchparty.launchbox.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LBGatewayConfigParser {
  public static final String DEFAULT_GATEWAY_IMAGE = "localhost/launchbox/gateway:latest";

  private static final String LABEL = "[a-z0-9](?:[a-z0-9-]*[a-z0-9])?";
  private static final String HOST = "(?:\\*\\.)?(?:" + LABEL + "\\.)*(?=[a-z0-9-]*[a-z])" + LABEL;
  private static final Pattern HTTP_ENTRY = Pattern.compile("^" + HOST + "$");
  private static final Pattern OTHER_ENTRY =
      Pattern.compile("^(?<host>" + HOST + "):(?<port>\\d{1,5})(?:/(?<proto>tcp|udp))?$");

  private LBGatewayConfigParser() {}

  public static GatewayConfig parseGateway(final UnmodifiableConfig rawConfig) {
    final boolean enabled = LBConfigUtils.getBooleanOrDefault(rawConfig, "gateway.enabled", true);
    final String image = LBConfigUtils.getStringOrDefault(rawConfig, "gateway.image", DEFAULT_GATEWAY_IMAGE).trim();
    if (image.isEmpty()) {
      throw new IllegalArgumentException("Config 'gateway.image' must not be blank");
    }
    return new GatewayConfig(enabled, image);
  }

  public static NetworkConfig parseNetwork(final UnmodifiableConfig rawConfig) {
    final List<String> rawHttp = LBConfigUtils.getStringListOrEmpty(rawConfig, "network.http");
    final List<String> http = new ArrayList<>(rawHttp.size());
    for (String rawEntry : rawHttp) {
      final String entry = rawEntry.trim().toLowerCase(Locale.ROOT);
      if (!HTTP_ENTRY.matcher(entry).matches()) {
        throw new IllegalArgumentException(
            "Config '[network] http': '" + rawEntry + "' is not a valid host or *.domain");
      }
      http.add(entry);
    }

    final List<String> rawOther = LBConfigUtils.getStringListOrEmpty(rawConfig, "network.other");
    final List<String> other = new ArrayList<>(rawOther.size());
    for (String rawEntry : rawOther) {
      final String entry = rawEntry.trim().toLowerCase(Locale.ROOT);
      final Matcher matcher = OTHER_ENTRY.matcher(entry);
      if (!matcher.matches()) {
        throw new IllegalArgumentException(
            "Config '[network] other': '" + rawEntry + "' is not a valid host:port[/tcp|/udp]");
      }
      final int port = Integer.parseInt(matcher.group("port"));
      if (port <= 0 || port >= 65536) {
        throw new IllegalArgumentException(
            "Config '[network] other': '" + rawEntry + "' port must be between 1 and 65535");
      }
      final String proto = (matcher.group("proto") != null) ? matcher.group("proto") : "tcp";
      if ("tcp".equals(proto) && (port == 80 || port == 443)) {
        throw new IllegalArgumentException(
            "Config '[network] other': '" + rawEntry + "': web traffic goes through the proxy, put the host in [network] http");
      }
      other.add(matcher.group("host") + ":" + port + "/" + proto);
    }

    return new NetworkConfig(List.copyOf(http), List.copyOf(other));
  }
}
