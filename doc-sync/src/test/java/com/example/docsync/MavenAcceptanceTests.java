package com.example.docsync;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.docsync.sync.DocumentationSynchronizer;
import com.example.docsync.sync.DocumentationValidator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MavenAcceptanceTests {
  @TempDir
  Path temp;
  private int commandNumber;

  @Test
  void profilesAndIndependentGreetingExpectationsCoverCompleteWorkflow() throws Exception {
    Path actualRoot = Path.of("..").toAbsolutePath().normalize();
    Path root = Files.createDirectory(temp.resolve("fixture repository"));
    Path tool = root.resolve("doc-sync");
    Files.createDirectories(tool);
    Files.copy(actualRoot.resolve("doc-sync").resolve("pom.xml"), tool.resolve("pom.xml"));
    copyTree(actualRoot.resolve("doc-sync").resolve("src").resolve("main"),
        tool.resolve("src").resolve("main"));
    Path java = root.resolve("complete").resolve("src").resolve("main").resolve("java");
    copyTree(actualRoot.resolve("complete").resolve("src").resolve("main").resolve("java"), java);
    Path caller = Files.createDirectory(temp.resolve("caller"));
    Path manual = root.resolve("README.adoc");
    Files.writeString(manual, "Manual content must remain unchanged.\n");
    byte[] manualBefore = Files.readAllBytes(manual);
    Path api = root.resolve("docs").resolve("api.md");
    Path wrapper = actualRoot.resolve("complete").resolve(windows() ? "mvnw.cmd" : "mvnw");

    CommandResult missing = maven(wrapper, tool, caller, "doc-check");
    assertNotEquals(0, missing.exitCode(), missing.output());
    assertTrue(missing.output().contains("missing"), missing.output());
    assertFalse(Files.exists(api));

    CommandResult conflictMissing = maven(wrapper, tool, caller, "doc-generate,doc-check");
    assertNotEquals(0, conflictMissing.exitCode(), conflictMissing.output());
    assertTrue(conflictMissing.output().contains("Activate exactly one"), conflictMissing.output());
    assertFalse(Files.exists(api));
    CommandResult overriddenConflict = runMaven(wrapper, tool, caller, List.of(
        "-Pdoc-generate,doc-check", "-Ddoc.check.active=false", "-Dproject.activeProfiles=doc-generate",
        "-Dexec.skip=true",
        "-Dmaven.test.skip=true", "verify"));
    assertNotEquals(0, overriddenConflict.exitCode(), overriddenConflict.output());
    assertTrue(overriddenConflict.output().contains("Activate exactly one"), overriddenConflict.output());
    assertFalse(Files.exists(api));

    CommandResult generated = maven(wrapper, tool, caller, "doc-generate");
    assertEquals(0, generated.exitCode(), generated.output());
    assertTrue(generated.output().contains("WARNING"), generated.output());
    assertTrue(generated.output().contains("runtime negotiation"), generated.output());
    assertEquals(expectedGreeting(), greetingSection(Files.readString(api, StandardCharsets.UTF_8)));
    byte[] first = Files.readAllBytes(api);

    CommandResult checked = maven(wrapper, tool, caller, "doc-check");
    assertEquals(0, checked.exitCode(), checked.output());
    assertTrue(checked.output().contains("WARNING"), checked.output());
    assertArrayEquals(first, Files.readAllBytes(api));
    assertTrue(new DocumentationSynchronizer().generate(root).successful());
    assertArrayEquals(first, Files.readAllBytes(api));

    Path controller = java.resolve("com").resolve("example").resolve("restservice")
        .resolve("GreetingController.java");
    String originalController = Files.readString(controller);
    String modified = originalController.replace("@GetMapping(\"/greeting\")", "@GetMapping(\"/changed\")");
    assertNotEquals(originalController, modified);
    Files.writeString(controller, modified);
    Path extra = java.resolve("com").resolve("example").resolve("restservice")
        .resolve("DocSyncAcceptanceOnlyController.java");
    Files.writeString(extra, """
        package com.example.restservice;
        import org.springframework.web.bind.annotation.*;
        @RestController class DocSyncAcceptanceOnlyController {
          @PostMapping("/extra") String extra() { return ""; }
        }
        @RestController @RequestMapping("/records")
        record DocSyncAcceptanceRecordController() {
          @GetMapping("/item") String item() { return ""; }
        }
        """);
    CommandResult conflict = maven(wrapper, tool, caller, "doc-generate,doc-check");
    assertNotEquals(0, conflict.exitCode(), conflict.output());
    assertTrue(conflict.output().contains("Activate exactly one"), conflict.output());
    assertArrayEquals(first, Files.readAllBytes(api));

    CommandResult overriddenCheck = runMaven(wrapper, tool, caller, List.of(
        "-Pdoc-check", "-Ddoc.generate.active=true", "-Ddoc.check.active=false",
        "-Dmaven.test.skip=true", "verify"));
    assertNotEquals(0, overriddenCheck.exitCode(), overriddenCheck.output());
    assertTrue(overriddenCheck.output().contains("stale"), overriddenCheck.output());
    assertArrayEquals(first, Files.readAllBytes(api));

    CommandResult stale = maven(wrapper, tool, caller, "doc-check");
    assertNotEquals(0, stale.exitCode(), stale.output());
    assertTrue(stale.output().contains("stale"), stale.output());
    assertArrayEquals(first, Files.readAllBytes(api));

    CommandResult updated = maven(wrapper, tool, caller, "doc-generate");
    assertEquals(0, updated.exitCode(), updated.output());
    String updatedMarkdown = Files.readString(api);
    assertTrue(updatedMarkdown.contains("## GET /changed"));
    assertTrue(updatedMarkdown.contains("## POST /extra"));
    assertTrue(updatedMarkdown.contains("## GET /records/item"));
    assertFalse(updatedMarkdown.contains("## GET /greeting"));

    Files.delete(extra);
    assertFalse(new DocumentationValidator().validate(root).successful());
    assertTrue(new DocumentationSynchronizer().generate(root).successful());
    assertFalse(Files.readString(api).contains("## POST /extra"));
    byte[] beforeUnsupported = Files.readAllBytes(api);
    Files.writeString(controller,
        modified.replace("@GetMapping(\"/changed\")", "@GetMapping(value=\"/changed\", params=\"mode\")"));
    CommandResult unsupported = maven(wrapper, tool, caller, "doc-check");
    assertNotEquals(0, unsupported.exitCode(), unsupported.output());
    assertTrue(unsupported.output().contains("params"), unsupported.output());
    CommandResult unsupportedGeneration = maven(wrapper, tool, caller, "doc-generate");
    assertNotEquals(0, unsupportedGeneration.exitCode(), unsupportedGeneration.output());
    assertTrue(unsupportedGeneration.output().contains("params"), unsupportedGeneration.output());
    assertArrayEquals(beforeUnsupported, Files.readAllBytes(api));

    Files.move(java, temp.resolve("moved-sources"));
    CommandResult missingSource = maven(wrapper, tool, caller, "doc-generate");
    assertNotEquals(0, missingSource.exitCode(), missingSource.output());
    assertTrue(missingSource.output().contains("Source root is missing"), missingSource.output());
    assertArrayEquals(beforeUnsupported, Files.readAllBytes(api));
    assertArrayEquals(manualBefore, Files.readAllBytes(manual));
  }

  @Test
  void existingSourceTestsAllowAnotherEndpoint() throws Exception {
    Path actualRoot = Path.of("..").toAbsolutePath().normalize();
    Path root = Files.createDirectory(temp.resolve("additional endpoint repository"));
    Path tool = root.resolve("doc-sync");
    Files.createDirectories(tool);
    Files.copy(actualRoot.resolve("doc-sync").resolve("pom.xml"), tool.resolve("pom.xml"));
    copyTree(actualRoot.resolve("doc-sync").resolve("src"), tool.resolve("src"));
    Path complete = root.resolve("complete");
    Path java = complete.resolve("src").resolve("main").resolve("java");
    copyTree(actualRoot.resolve("complete").resolve("src").resolve("main").resolve("java"), java);
    Files.copy(actualRoot.resolve("complete").resolve("pom.xml"), complete.resolve("pom.xml"));
    Path extra = java.resolve("com").resolve("example").resolve("restservice")
        .resolve("AAdditionalController.java");
    Files.writeString(extra, """
        package com.example.restservice;
        import org.springframework.web.bind.annotation.*;
        @RestController class AAdditionalController {
          @GetMapping("/aaa") String extra() { return ""; }
        }
        """);
    Path wrapper = actualRoot.resolve("complete").resolve(windows() ? "mvnw.cmd" : "mvnw");
    Path caller = Files.createDirectory(temp.resolve("test caller"));
    CommandResult result = runMaven(wrapper, tool, caller, List.of(
        "-Dtest=ApiAnalyzerTests,SourceAnalyzerTests,ResponseExtractorTests", "test"));
    assertEquals(0, result.exitCode(), result.output());
  }

  @Test
  void greetingExpectationAllowsOtherEndpointEntries() {
    String greeting = expectedGreeting();
    int start = greeting.indexOf("\n## GET /greeting\n");
    String extended = greeting.substring(0, start) + "\n## GET /aaa\n\nOther endpoint.\n"
        + greeting.substring(start) + "\n## POST /zzz\n\nAnother endpoint.\n";
    assertEquals(greeting, greetingSection(extended));
  }

  private CommandResult maven(Path wrapper, Path tool, Path caller, String profiles) throws Exception {
    return runMaven(wrapper, tool, caller, List.of("-P" + profiles, "-Dmaven.test.skip=true", "verify"));
  }

  private CommandResult runMaven(Path wrapper, Path tool, Path caller, List<String> arguments) throws Exception {
    Path log = temp.resolve("maven-" + commandNumber++ + ".log");
    List<String> command = new ArrayList<>(List.of(wrapper.toString(), "--batch-mode", "--no-transfer-progress",
        "-f", tool.resolve("pom.xml").toString()));
    command.addAll(arguments);
    ProcessBuilder builder = new ProcessBuilder(command)
        .directory(caller.toFile()).redirectErrorStream(true).redirectOutput(log.toFile());
    String javaOptions = builder.environment().getOrDefault("JAVA_TOOL_OPTIONS", "");
    builder.environment().put("JAVA_TOOL_OPTIONS", javaOptions + " -Dfile.encoding=UTF-8");
    Process process = builder.start();
    if (!process.waitFor(120, TimeUnit.SECONDS)) {
      process.descendants().forEach(ProcessHandle::destroyForcibly);
      process.destroyForcibly();
      throw new AssertionError("Maven timed out for " + arguments);
    }
    return new CommandResult(process.exitValue(), Files.readString(log, StandardCharsets.UTF_8));
  }

  private static void copyTree(Path source, Path target) throws IOException {
    try (Stream<Path> paths = Files.walk(source)) {
      for (Path path : paths.toList()) {
        Path destination = target.resolve(source.relativize(path));
        if (Files.isDirectory(path)) {
          Files.createDirectories(destination);
        } else {
          Files.copy(path, destination);
        }
      }
    }
  }

  private static boolean windows() {
    return System.getProperty("os.name").startsWith("Windows");
  }

  private static String greetingSection(String markdown) {
    int firstEndpoint = markdown.indexOf("\n## ");
    int greeting = markdown.indexOf("\n## GET /greeting\n");
    if (firstEndpoint < 0 || greeting < 0) {
      throw new AssertionError("Greeting endpoint not found in generated reference");
    }
    int nextEndpoint = markdown.indexOf("\n## ", greeting + 1);
    return markdown.substring(0, firstEndpoint)
        + markdown.substring(greeting, nextEndpoint < 0 ? markdown.length() : nextEndpoint);
  }

  private static String expectedGreeting() {
    return """
        <!-- Generated by doc-sync; do not edit. -->
        # API Reference

        This file is generated and managed by doc-sync. It describes declared source metadata, not runtime guarantees.

        ## GET /greeting

        ### Request parameters

        | Location | Name | Name origin | Type | Required | Default |
        | --- | --- | --- | --- | --- | --- |
        | request parameter (query or form) | name | source-derived | java\\.lang\\.String | false | World |

        ### Response

        - Status: 200
        - Declared media conditions (not necessarily the negotiated media type): unknown
        - Declared return type: com\\.example\\.restservice\\.Greeting
        - Verified serialized properties: unknown

        #### Declared Java fields

        | Name | Type |
        | --- | --- |
        | content | java\\.lang\\.String |
        | id | long |
        """;
  }

  private record CommandResult(int exitCode, String output) {
  }
}
