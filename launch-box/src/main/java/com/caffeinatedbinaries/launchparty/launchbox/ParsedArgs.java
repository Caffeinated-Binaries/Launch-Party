package com.caffeinatedbinaries.launchparty.launchbox;

public record ParsedArgs(boolean verbose, boolean trainAot, boolean noSandbox, String[] forwardedArgs) { }
