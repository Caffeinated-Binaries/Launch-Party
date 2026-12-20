package com.caffeinatedbinaries.launchparty.launchbox;

import java.util.Arrays;

public class ArgumentHelper {
  public static ParsedArgs parseArgs(final String[] args) {
    int separatorIndex = -1;

    // Find separator
    for (int i = 0; i < args.length; i++) {
      if ("--".equals(args[i])) {
        separatorIndex = i;
        break;
      }
    }

    // If no separator, launcher flags are false and args are passed as is
    if (separatorIndex == -1) {
      return new ParsedArgs(false, false, false, args);
    }

    // Go through all arguments before separator
    boolean verbose = false;
    boolean trainAot = false;
    boolean noSandbox = false;
    for (int i = 0; i < separatorIndex; i++) {
      switch (args[i]) {
        // If it matches one of ours read
        case "-v", "--verbose" -> verbose = true;
        case "--train-aot" -> trainAot = true;
        case "--no-sandbox" -> noSandbox = true;
        // If unknown assume this is not for us and forward like no separator
        default -> {
          return new ParsedArgs(false, false, false, args);
        }
      }
    }

    // If no unknown, copy arg without ours
    return new ParsedArgs(verbose, trainAot, noSandbox, Arrays.copyOfRange(args, separatorIndex + 1, args.length));
  }
}
