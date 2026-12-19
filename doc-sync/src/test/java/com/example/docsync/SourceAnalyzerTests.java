package com.example.docsync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.docsync.analysis.ParsedSource;
import com.example.docsync.analysis.SourceAnalysis;
import com.example.docsync.analysis.SourceAnalyzer;
import com.example.docsync.diagnostic.Diagnostic;
import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.KnownValue;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringBootVersion;
import org.springframework.core.SpringVersion;
import org.springframework.web.bind.annotation.RestController;

class SourceAnalyzerTests {

  @TempDir
  Path temporaryDirectory;

  private final SourceAnalyzer analyzer = new SourceAnalyzer();

  @Test
  void parsesActualApplicationRecordsAndResolvesSpringAnnotations() {
    Path root = Path.of("..", "complete", "src", "main", "java").toAbsolutePath().normalize();
    SourceAnalysis result = analyzer.analyze(root);

    assertFalse(result.hasErrors(), () -> result.diagnostics().toString());
    ParsedSource controller = source(result, "GreetingController.java");
    MethodDeclaration greeting = controller.compilationUnit().findAll(MethodDeclaration.class).stream()
        .filter(method -> method.getNameAsString().equals("greeting"))
        .findFirst().orElseThrow();
    AnnotationExpr mapping = greeting.findAll(AnnotationExpr.class).stream()
        .filter(annotation -> annotation.getNameAsString().equals("GetMapping"))
        .findFirst().orElseThrow();
    assertEquals("org.springframework.web.bind.annotation.GetMapping",
        mapping.resolve().getQualifiedName());
    AnnotationExpr parameter = greeting.findAll(AnnotationExpr.class).stream()
        .filter(annotation -> annotation.getNameAsString().equals("RequestParam"))
        .findFirst().orElseThrow();
    assertEquals("org.springframework.web.bind.annotation.RequestParam",
        parameter.resolve().getQualifiedName());
    assertTrue(mapping.getBegin().orElseThrow().line > 0);

    RecordDeclaration record = source(result, "Greeting.java").compilationUnit()
        .findFirst(RecordDeclaration.class).orElseThrow();
    assertEquals(List.of("id", "content"),
        record.getParameters().stream().map(parameterDeclaration -> parameterDeclaration.getNameAsString()).toList());
    Diagnostics diagnostics = new Diagnostics();
    assertEquals("com.example.restservice.Greeting",
        analyzer.resolveType(greeting.getType(), controller.path(), diagnostics).value().orElseThrow());
    assertTrue(diagnostics.snapshot().isEmpty());
  }

  @Test
  void springDependenciesMatchApplicationParent() throws IOException {
    String pom = Files.readString(Path.of("..", "complete", "pom.xml"));
    Matcher parentVersion = Pattern.compile("(?s)<parent>.*?<version>([^<]+)</version>.*?</parent>")
        .matcher(pom);
    assertTrue(parentVersion.find());
    assertEquals(parentVersion.group(1), SpringBootVersion.getVersion());
    assertEquals(SpringVersion.getVersion(), RestController.class.getPackage().getImplementationVersion());
  }

  @Test
  void reportsMissingAndNonDirectorySourceRoots() throws IOException {
    Path missing = temporaryDirectory.resolve("missing");
    SourceAnalysis absent = analyzer.analyze(missing);
    assertTrue(absent.hasErrors());
    assertTrue(absent.sources().isEmpty());
    assertEquals(missing.toAbsolutePath(), absent.diagnostics().get(0).location().file());

    Path file = Files.createFile(temporaryDirectory.resolve("not-a-directory"));
    SourceAnalysis notDirectory = analyzer.analyze(file);
    assertTrue(notDirectory.hasErrors());
    assertEquals(file.toAbsolutePath(), notDirectory.diagnostics().get(0).location().file());
  }

  @Test
  void reportsMalformedSourceWithoutReturningPartialResults() throws IOException {
    write("Good.java", "class Good {}");
    Path bad = write("Bad.java", "class Bad {\n  void broken( {\n}\n");

    SourceAnalysis result = analyzer.analyze(temporaryDirectory);
    assertTrue(result.hasErrors());
    assertTrue(result.sources().isEmpty());
    Diagnostic diagnostic = result.diagnostics().get(0);
    assertEquals(bad.toAbsolutePath(), diagnostic.location().file());
    assertTrue(diagnostic.location().line() > 0);
    assertTrue(diagnostic.message().contains("Cannot parse Java source"));
  }

  @Test
  void unresolvedTypeOrMethodAnnotationsFailConservatively() throws IOException {
    Path file = write("Example.java", """
        @MissingController
        class Example {
          @MissingMapping
          void handler() {}
        }
        """);

    SourceAnalysis result = analyzer.analyze(temporaryDirectory);
    assertTrue(result.hasErrors());
    assertTrue(result.sources().isEmpty());
    assertEquals(2, result.diagnostics().size());
    assertTrue(result.diagnostics().stream().allMatch(diagnostic ->
        diagnostic.severity() == Diagnostic.Severity.ERROR
            && diagnostic.location().file().equals(file.toAbsolutePath())
            && diagnostic.location().line() > 0));
  }

  @Test
  void resolvesAnnotationsFromToolDependencyClasspath() throws IOException {
    write("Example.java", """
        @com.google.common.annotations.Beta
        class Example {}
        """);

    SourceAnalysis result = analyzer.analyze(temporaryDirectory);
    assertFalse(result.hasErrors(), () -> result.diagnostics().toString());
    AnnotationExpr annotation = result.sources().get(0).compilationUnit()
        .findFirst(AnnotationExpr.class).orElseThrow();
    assertEquals("com.google.common.annotations.Beta", annotation.resolve().getQualifiedName());
  }

  @Test
  void resolvesAnnotationConstantsAndSpringEnumValues() throws IOException {
    write("Example.java", """
        import org.springframework.web.bind.annotation.RequestMapping;
        import org.springframework.web.bind.annotation.RequestMethod;
        @RequestMapping(path = Example.PATH, method = RequestMethod.GET)
        class Example { static final String PATH = "/example"; }
        """);

    SourceAnalysis result = analyzer.analyze(temporaryDirectory);
    assertFalse(result.hasErrors(), () -> result.diagnostics().toString());
  }

  @Test
  void unresolvedAnnotationValueFailsWithItsSourceLocation() throws IOException {
    Path file = write("Example.java", """
        import org.springframework.web.bind.annotation.GetMapping;
        class Example {
          @GetMapping(MISSING_PATH)
          void handler() {}
        }
        """);

    SourceAnalysis result = analyzer.analyze(temporaryDirectory);
    assertTrue(result.hasErrors());
    assertTrue(result.sources().isEmpty());
    assertEquals(file.toAbsolutePath(), result.diagnostics().get(0).location().file());
    assertEquals(3, result.diagnostics().get(0).location().line());
    assertTrue(result.diagnostics().get(0).message().contains("MISSING_PATH"));
  }

  @Test
  void unresolvedExternalTypeIsUnknownWithWarning() throws IOException {
    write("Example.java", """
        class Example {
          MissingExternalType response() { return null; }
        }
        """);
    SourceAnalysis result = analyzer.analyze(temporaryDirectory);
    assertFalse(result.hasErrors(), () -> result.diagnostics().toString());
    ParsedSource source = result.sources().get(0);
    MethodDeclaration method = source.compilationUnit().findFirst(MethodDeclaration.class).orElseThrow();
    Diagnostics diagnostics = new Diagnostics();

    KnownValue<String> resolved = analyzer.resolveType(method.getType(), source.path(), diagnostics);
    assertEquals(KnownValue.State.UNKNOWN, resolved.state());
    assertFalse(diagnostics.hasErrors());
    assertEquals(Diagnostic.Severity.WARNING, diagnostics.snapshot().get(0).severity());
    assertEquals(source.path(), diagnostics.snapshot().get(0).location().file());
    assertEquals(2, diagnostics.snapshot().get(0).location().line());
  }

  @Test
  void rejectsLinkedSourceEntriesAndLinkedRoot() throws IOException {
    Path root = Files.createDirectory(temporaryDirectory.resolve("source"));
    Path external = Files.createDirectory(temporaryDirectory.resolve("external"));
    Path externalFile = Files.writeString(external.resolve("Outside.java"), "class Outside {}");
    Path link = root.resolve("Linked.java");
    try {
      Files.createSymbolicLink(link, externalFile);
    } catch (UnsupportedOperationException | FileSystemException exception) {
      Assumptions.abort("Symbolic link creation is unavailable: " + exception.getMessage());
    }
    SourceAnalysis linkedFile = analyzer.analyze(root);
    assertTrue(linkedFile.hasErrors());
    assertTrue(linkedFile.diagnostics().stream().anyMatch(item -> item.message().contains("Unsafe source")));
    Files.delete(link);
    Files.createSymbolicLink(root.resolve("linked-directory"), external);
    assertTrue(analyzer.analyze(root).hasErrors());
    assertTrue(analyzer.analyze(root.resolve("linked-directory")).hasErrors());
  }

  @Test
  void rejectsWindowsSourceJunctions() throws Exception {
    Assumptions.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
    Path root = Files.createDirectory(temporaryDirectory.resolve("source"));
    Path external = Files.createDirectory(temporaryDirectory.resolve("external"));
    Files.writeString(external.resolve("Outside.java"), "class Outside {}");
    Path junction = root.resolve("junction");
    Process process = new ProcessBuilder("cmd.exe", "/c", "mklink", "/J",
        junction.toString(), external.toString()).redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assertEquals(0, process.waitFor(), output);
    SourceAnalysis nested = analyzer.analyze(root);
    assertTrue(nested.hasErrors(), () -> nested.diagnostics().toString());
    assertTrue(nested.diagnostics().stream().anyMatch(item -> item.message().contains("Unsafe source")));
    assertTrue(analyzer.analyze(junction).hasErrors());
    Files.delete(junction);
  }

  private Path write(String name, String contents) throws IOException {
    return Files.writeString(temporaryDirectory.resolve(name), contents);
  }

  private static ParsedSource source(SourceAnalysis analysis, String name) {
    return analysis.sources().stream()
        .filter(source -> source.path().getFileName().toString().equals(name))
        .findFirst().orElseThrow();
  }
}
