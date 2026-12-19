package com.example.docsync.sync;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.docsync.diagnostic.Diagnostic;
import com.example.docsync.render.MarkdownRenderer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.FileSystemException;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocumentationOperationsTests {
  @TempDir
  Path root;
  Path source;
  Path target;
  private final DocumentationSynchronizer synchronizer = new DocumentationSynchronizer();
  private final DocumentationValidator validator = new DocumentationValidator();

  @BeforeEach
  void prepare() throws IOException {
    source = Files.createDirectories(root.resolve("complete").resolve("src").resolve("main").resolve("java"))
        .resolve("Controller.java");
    target = root.resolve("docs").resolve("api.md");
    writeSource("@GetMapping(\"/first\") String first() { return \"\"; }");
  }

  @Test
  void createsUpdatesAndValidatesWithoutTouchingManualFiles() throws IOException {
    Path manual = root.resolve("README.adoc");
    Files.writeString(manual, "manual tutorial\n");
    DocumentationResult created = synchronizer.generate(root);
    assertTrue(created.successful(), () -> created.diagnostics().toString());
    assertTrue(created.diagnostics().stream().anyMatch(item -> item.severity() == Diagnostic.Severity.WARNING));
    byte[] first = Files.readAllBytes(target);
    assertTrue(new String(first, StandardCharsets.UTF_8).startsWith(MarkdownRenderer.GENERATED_MARKER));
    assertTrue(validator.validate(root).successful());
    assertTrue(synchronizer.generate(root).successful());
    assertArrayEquals(first, Files.readAllBytes(target));

    writeSource("@PostMapping(\"/second\") String second() { return \"\"; }");
    assertFalse(validator.validate(root).successful());
    assertTrue(synchronizer.generate(root).successful());
    String changed = Files.readString(target);
    assertTrue(changed.contains("## POST /second"));
    assertFalse(changed.contains("## GET /first"));
    byte[] updated = Files.readAllBytes(target);
    assertTrue(validator.validate(root).successful());
    assertArrayEquals(updated, Files.readAllBytes(target));
    assertArrayEquals("manual tutorial\n".getBytes(StandardCharsets.UTF_8), Files.readAllBytes(manual));
  }

  @Test
  void reflectsAddedModifiedAndDeletedEndpoints() throws IOException {
    assertTrue(synchronizer.generate(root).successful());
    writeSource("""
        @GetMapping("/first") String first() { return ""; }
        @PostMapping("/added") String added() { return ""; }
        """);
    assertStale();
    assertTrue(synchronizer.generate(root).successful());
    assertTrue(Files.readString(target).contains("## POST /added"));

    writeSource("""
        @GetMapping("/modified") String first() { return ""; }
        @PostMapping("/added") String added() { return ""; }
        """);
    assertStale();
    assertTrue(synchronizer.generate(root).successful());
    assertTrue(Files.readString(target).contains("## GET /modified"));
    assertFalse(Files.readString(target).contains("## GET /first"));

    writeSource("@GetMapping(\"/modified\") String first() { return \"\"; }");
    assertStale();
    assertTrue(synchronizer.generate(root).successful());
    assertFalse(Files.readString(target).contains("## POST /added"));
    assertTrue(validator.validate(root).successful());
  }

  @Test
  void missingStaleAndUnmarkedReferencesFailWithoutWriting() throws IOException {
    DocumentationResult missing = validator.validate(root);
    assertError(missing, "missing");
    assertFalse(Files.exists(target.getParent()));
    assertTrue(synchronizer.generate(root).successful());
    byte[] original = Files.readAllBytes(target);
    byte[] stale = java.util.Arrays.copyOf(original, original.length + 1);
    stale[stale.length - 1] = 'x';
    Files.write(target, stale);
    assertError(validator.validate(root), "stale");
    assertArrayEquals(stale, Files.readAllBytes(target));
    byte[] unmarked = "manual notes".getBytes(StandardCharsets.UTF_8);
    Files.write(target, unmarked);
    assertError(validator.validate(root), "unmarked");
    assertError(synchronizer.generate(root), "unmarked");
    assertArrayEquals(unmarked, Files.readAllBytes(target));
  }

  @Test
  void unsupportedSourceFailsAndPreservesPreviousDocumentation() throws IOException {
    assertTrue(synchronizer.generate(root).successful());
    byte[] original = Files.readAllBytes(target);
    writeSource("@GetMapping(value=\"/bad\", params=\"x\") String bad() { return \"\"; }");
    assertError(synchronizer.generate(root), "params");
    assertError(validator.validate(root), "params");
    assertArrayEquals(original, Files.readAllBytes(target));
  }

  @Test
  void unsupportedSourceDoesNotCreateDocumentation() throws IOException {
    writeSource("@GetMapping(value=\"/bad\", params=\"x\") String bad() { return \"\"; }");
    assertError(synchronizer.generate(root), "params");
    assertError(validator.validate(root), "params");
    assertFalse(Files.exists(target.getParent()));
  }

  @Test
  void rejectsNonRegularManagedTarget() throws IOException {
    Files.createDirectories(target);
    assertError(synchronizer.generate(root), "Unsafe managed reference");
    assertError(validator.validate(root), "Unsafe managed reference");
    assertTrue(Files.isDirectory(target));
  }

  @Test
  void replacementFailurePreservesOldBytesAndRemovesTemporaryFile() throws IOException {
    assertTrue(synchronizer.generate(root).successful());
    byte[] original = Files.readAllBytes(target);
    writeSource("@GetMapping(\"/changed\") String changed() { return \"\"; }");
    DocumentationSynchronizer failing = new DocumentationSynchronizer((temporary, destination) -> {
      throw new IOException("injected replacement failure");
    });
    assertError(failing.generate(root), "injected replacement failure");
    assertArrayEquals(original, Files.readAllBytes(target));
    try (var files = Files.list(target.getParent())) {
      assertTrue(files.noneMatch(path -> path.getFileName().toString().startsWith(".api-md-")));
    }
  }

  @Test
  void unchangedReferenceDoesNotInvokeReplacement() throws IOException {
    assertTrue(synchronizer.generate(root).successful());
    byte[] original = Files.readAllBytes(target);
    DocumentationSynchronizer noReplace = new DocumentationSynchronizer((temporary, destination) -> {
      throw new IOException("replacement should not occur");
    });
    DocumentationResult result = noReplace.generate(root);
    assertTrue(result.successful(), () -> result.diagnostics().toString());
    assertArrayEquals(original, Files.readAllBytes(target));
  }

  @Test
  void rejectsNonDirectoryManagedParentAndParentTraversal() throws IOException {
    Files.writeString(root.resolve("docs"), "manual");
    assertError(synchronizer.generate(root), "Unsafe managed path");
    assertError(validator.validate(root), "Unsafe managed path");
    assertError(synchronizer.generate(root.resolve("..").resolve(root.getFileName())), "parent traversal");
    assertTrue(Files.readString(root.resolve("docs")).equals("manual"));
  }

  @Test
  void rejectsWindowsDirectoryJunction() throws Exception {
    Assumptions.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
    Path outside = Files.createDirectory(root.resolve("outside"));
    Path outsideFile = outside.resolve("api.md");
    Files.writeString(outsideFile, "manual");
    Process process = new ProcessBuilder("cmd.exe", "/c", "mklink", "/J",
        root.resolve("docs").toString(), outside.toString()).redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assertTrue(process.waitFor() == 0, output);
    assertError(synchronizer.generate(root), "Unsafe managed path");
    assertError(validator.validate(root), "Unsafe managed path");
    assertTrue(Files.readString(outsideFile).equals("manual"));
    Files.delete(root.resolve("docs"));
  }

  @Test
  void rejectsSymbolicLinkTargetWithoutTouchingItsDestination() throws IOException {
    Path outside = root.resolve("manual.md");
    Files.writeString(outside, "manual");
    Files.createDirectory(target.getParent());
    createLinkOrSkip(target, outside);
    assertError(synchronizer.generate(root), "Unsafe managed reference");
    assertError(validator.validate(root), "Unsafe managed reference");
    assertTrue(Files.readString(outside).equals("manual"));
  }

  @Test
  void rejectsSymbolicLinkDirectoryWithoutTouchingItsContents() throws IOException {
    Path outside = Files.createDirectory(root.resolve("outside"));
    Files.writeString(outside.resolve("api.md"), "manual");
    createLinkOrSkip(root.resolve("docs"), outside);
    assertError(synchronizer.generate(root), "Unsafe managed path");
    assertError(validator.validate(root), "Unsafe managed path");
    assertTrue(Files.readString(outside.resolve("api.md")).equals("manual"));
  }

  private static void createLinkOrSkip(Path link, Path destination) throws IOException {
    try {
      Files.createSymbolicLink(link, destination);
    } catch (UnsupportedOperationException | FileSystemException exception) {
      Assumptions.abort("Symbolic link creation is unavailable: " + exception.getMessage());
    }
  }

  private void assertStale() {
    assertError(validator.validate(root), "stale");
  }

  private static void assertError(DocumentationResult result, String text) {
    assertFalse(result.successful(), () -> result.diagnostics().toString());
    assertTrue(result.diagnostics().stream().anyMatch(item -> item.severity() == Diagnostic.Severity.ERROR
        && item.message().contains(text)), () -> result.diagnostics().toString());
  }

  private void writeSource(String methods) throws IOException {
    Files.writeString(source, """
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
        %s
        }
        """.formatted(methods));
  }
}
