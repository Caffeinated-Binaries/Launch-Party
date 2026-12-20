package com.caffeinatedbinaries.launchparty.launchbox.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;

@FunctionalInterface
public interface LBConfigParser<T extends LBConfig> {
  T parse(UnmodifiableConfig rawConfig);
}
