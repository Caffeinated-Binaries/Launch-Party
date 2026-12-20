package com.caffeinatedbinaries.launchparty.launchbox;

public record ProcessResult(int exitCode, String stdout, String stderr) { }
