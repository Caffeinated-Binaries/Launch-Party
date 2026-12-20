package com.caffeinatedbinaries.launchparty.launchbox;

import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicBoolean;

public class OrderedDelegatingShutdownHook {
  private final Deque<Runnable> shutdownHooks;
  private final AtomicBoolean ran;

  public OrderedDelegatingShutdownHook() {
    shutdownHooks = new ConcurrentLinkedDeque<>();
    ran = new AtomicBoolean(false);
  }

  public void registerShutdownHook(Runnable shutdownHook) {
    if(ran.get()) {
      shutdownHook.run();
      return;
    }

    shutdownHooks.push(shutdownHook);
  }

  public void unregisterShutdownHook(Runnable shutdownHook) {
    shutdownHooks.remove(shutdownHook);
  }

  public void executeHooks() {
    ran.set(true);
    Runnable next;
    while ((next = shutdownHooks.poll()) != null) {
      try {
        next.run();
      } catch (Exception e) {
        e.printStackTrace(); // TODO log
      }
    }
  }
}
