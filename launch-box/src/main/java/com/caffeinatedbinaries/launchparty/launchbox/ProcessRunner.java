package com.caffeinatedbinaries.launchparty.launchbox;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public class ProcessRunner {

  /**
   * Run a process and wait for it without registering a shutdown hook (e.g. from inside a shutdown hook).
   * @param processBuilder process to run
   * @return status code of the process that ran
   * @throws IOException if IOException when starting the process
   */
  public int runProcessSynchronously(ProcessBuilder processBuilder) throws IOException {
    return runProcessSynchronously(processBuilder, null, null);
  }

  /**
   * Run a process and wait for it, killing it if interrupted
   * @param processBuilder process to run
   * @param cleanupHookRegister function to call to register shutdown hook (optional)
   * @param cleanupHookUnregister function to call to unregister shutdown hook (optional)
   * @return status code of the process that ran
   * @throws IOException if IOException when starting the process
   */
  public int runProcessSynchronously(ProcessBuilder processBuilder,
                                     Consumer<Runnable> cleanupHookRegister,
                                     Consumer<Runnable> cleanupHookUnregister) throws IOException {
    final Process process = processBuilder.start();

    final Runnable shutdownHook;
    if (cleanupHookRegister != null) {
      shutdownHook = () -> stop(process);
      cleanupHookRegister.accept(shutdownHook);
    } else {
      shutdownHook = null;
    }

    try {
      // Safety check; if a command reads stdin and is not in inherit mode that would hang. That is an
      // error on the caller, but it's free to protect against
      // Yes java named stdin "getOutputStream" despite the fact that it's correctly named in
      // ProcessBuilder...
      if(processBuilder.redirectInput() == ProcessBuilder.Redirect.PIPE) {
        try {
          process.getOutputStream().close();
        } catch (IOException ignored) {
          // Child already closed its stdin or exited; waitFor reports what happened
        }
      }

      return waitFor(process);
    } finally {
      if (shutdownHook != null && cleanupHookUnregister != null) {
        cleanupHookUnregister.accept(shutdownHook);
      }
    }
  }

  /**
   * Run a process quietly, capturing its stdout and stderr as UTF-8 strings.
   * @param processBuilder process to run
   * @return exit code and captured stdout/stderr
   * @throws IOException if IOException when starting or reading the process
   */
  public ProcessResult runAndCapture(ProcessBuilder processBuilder) throws IOException {
    final Process process = processBuilder.start();

    if (processBuilder.redirectInput() == ProcessBuilder.Redirect.PIPE) {
      try {
        process.getOutputStream().close();
      } catch (IOException ignored) {
        // Child already closed stdin or exited
      }
    }

    final AtomicReference<String> stderrRef = new AtomicReference<>("");
    final AtomicReference<IOException> stderrError = new AtomicReference<>();
    final Thread stderrReader = Thread.startVirtualThread(() -> {
      try {
        // Empty the process error log into a string. Read all bytes won't finish until EOF is sent by the process
        stderrRef.set(new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8));
      } catch (IOException e) {
        stderrError.set(e);
      }
    });

    // Empty the process log into a string. Read all bytes won't finish until EOF is sent by the process
    // This block this thread. The error log is doing the same on a side thread.
    final String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

    final int exitCode = waitFor(process);
    try {
      stderrReader.join();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    if (stderrError.get() != null) {
      throw stderrError.get();
    }

    return new ProcessResult(exitCode, stdout, stderrRef.get());
  }

  private int waitFor(Process process) {
    try {
      return process.waitFor();
    } catch (InterruptedException e) {
      // Handle interrup outside
    }

    // Stop the process
    int exitCode = stop(process);
    Thread.currentThread().interrupt();
    return exitCode;
  }

  private int stop(Process process) {
    // Kill the process gently first
    process.destroy();
    try {
      if(process.waitFor(Duration.of(5, ChronoUnit.SECONDS))) {
        return process.waitFor();
      }
    } catch (InterruptedException e) {
      // Handle interrup outside
    }

    // Force kill the sub process
    process.destroyForcibly();

    while (true) {
      try {
        return process.waitFor();
      } catch (InterruptedException ignored) {
        // Loop
      }
    }
  }
}
