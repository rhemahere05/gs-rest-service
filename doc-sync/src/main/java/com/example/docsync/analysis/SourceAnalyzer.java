package com.example.docsync.analysis;

import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.KnownValue;
import com.example.docsync.model.SourceLocation;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.Position;
import com.github.javaparser.Problem;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.CombinedTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.JarTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.JavaParserTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.ReflectionTypeSolver;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.annotation.AliasFor;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RestController;

public final class SourceAnalyzer {

  public SourceAnalysis analyze(Path sourceRoot) {
    Path root = Objects.requireNonNull(sourceRoot, "sourceRoot").toAbsolutePath().normalize();
    Diagnostics diagnostics = new Diagnostics();
    if (!Files.isDirectory(root) || !Files.isReadable(root)) {
      diagnostics.error(SourceLocation.file(root), "Source root is missing, not a directory, or unreadable");
      return new SourceAnalysis(List.of(), diagnostics.snapshot());
    }

    JavaParser parser;
    List<Path> javaFiles;
    try {
      checkSourceAncestors(root);
      try (Stream<Path> paths = Files.walk(root)) {
        List<Path> entries = paths.sorted().toList();
        javaFiles = new ArrayList<>();
        for (Path entry : entries) {
          BasicFileAttributes attributes = Files.readAttributes(entry, BasicFileAttributes.class,
              LinkOption.NOFOLLOW_LINKS);
          if (attributes.isSymbolicLink() || attributes.isOther()) {
            throw new IOException("Unsafe source path (link or reparse point): " + entry);
          }
          if (attributes.isRegularFile() && entry.getFileName().toString().endsWith(".java")) {
            javaFiles.add(entry);
          }
        }
      }
      parser = createParser(root);
    } catch (IOException | UncheckedIOException exception) {
      diagnostics.error(SourceLocation.file(root), "Cannot scan or configure source root: " + exception.getMessage());
      return new SourceAnalysis(List.of(), diagnostics.snapshot());
    }

    List<ParsedSource> sources = new ArrayList<>();
    for (Path file : javaFiles) {
      parseFile(parser, file, sources, diagnostics);
    }

    if (!diagnostics.hasErrors()) {
      for (ParsedSource source : sources) {
        checkAnnotations(source, diagnostics);
      }
    }
    return new SourceAnalysis(diagnostics.hasErrors() ? List.of() : sources, diagnostics.snapshot());
  }

  private void checkSourceAncestors(Path root) throws IOException {
    Path current = root.getRoot();
    for (Path part : root) {
      current = current.resolve(part);
      BasicFileAttributes attributes = Files.readAttributes(current, BasicFileAttributes.class,
          LinkOption.NOFOLLOW_LINKS);
      if (attributes.isSymbolicLink() || attributes.isOther() || !attributes.isDirectory()) {
        throw new IOException("Unsafe source directory (link, reparse point, or non-directory): " + current);
      }
    }
  }

  public KnownValue<String> resolveType(Type type, Path sourceFile, Diagnostics diagnostics) {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(sourceFile, "sourceFile");
    Objects.requireNonNull(diagnostics, "diagnostics");
    try {
      return KnownValue.known(type.resolve().describe());
    } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
      diagnostics.warning(location(sourceFile, type), "Cannot resolve type '" + type + "': " + exception.getMessage());
      return KnownValue.unknown();
    }
  }

  private JavaParser createParser(Path root) throws IOException {
    ParserConfiguration configuration = new ParserConfiguration()
        .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17);
    CombinedTypeSolver solver = new CombinedTypeSolver();
    solver.add(new ReflectionTypeSolver());
    solver.add(new JavaParserTypeSolver(root, configuration));
    for (Path jar : toolDependencyJars()) {
      solver.add(new JarTypeSolver(jar));
    }
    configuration.setSymbolResolver(new JavaSymbolSolver(solver));
    return new JavaParser(configuration);
  }

  private Set<Path> toolDependencyJars() throws IOException {
    Set<Path> jars = new LinkedHashSet<>();
    for (Class<?> dependency : List.of(RestController.class, SpringBootApplication.class,
        SpringBootConfiguration.class, AliasFor.class, Component.class)) {
      if (dependency.getProtectionDomain().getCodeSource() == null) {
        throw new IOException("Cannot locate dependency containing " + dependency.getName());
      }
      try {
        jars.add(Path.of(dependency.getProtectionDomain().getCodeSource().getLocation().toURI()));
      } catch (URISyntaxException | IllegalArgumentException exception) {
        throw new IOException("Cannot locate dependency containing " + dependency.getName(), exception);
      }
    }
    Enumeration<URL> manifests = SourceAnalyzer.class.getClassLoader().getResources("META-INF/MANIFEST.MF");
    while (manifests.hasMoreElements()) {
      URLConnection connection = manifests.nextElement().openConnection();
      if (connection instanceof JarURLConnection jarConnection) {
        try {
          jars.add(Path.of(jarConnection.getJarFileURL().toURI()));
        } catch (URISyntaxException | IllegalArgumentException exception) {
          throw new IOException("Cannot locate tool dependency JAR", exception);
        }
      }
    }
    return jars;
  }

  private void parseFile(JavaParser parser, Path file, List<ParsedSource> sources, Diagnostics diagnostics) {
    try (InputStream input = Files.newInputStream(file, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
      ParseResult<CompilationUnit> result = parser.parse(input);
      if (!result.isSuccessful() || result.getResult().isEmpty()) {
        if (result.getProblems().isEmpty()) {
          diagnostics.error(SourceLocation.file(file), "Cannot parse Java source");
        }
        for (Problem problem : result.getProblems()) {
          SourceLocation location = problem.getLocation()
              .flatMap(range -> range.getBegin().getRange())
              .map(range -> location(file, range.begin))
              .orElseGet(() -> SourceLocation.file(file));
          diagnostics.error(location, "Cannot parse Java source: " + problem.getMessage());
        }
      } else {
        sources.add(new ParsedSource(file, result.getResult().orElseThrow()));
      }
    } catch (IOException exception) {
      diagnostics.error(SourceLocation.file(file), "Cannot read Java source: " + exception.getMessage());
    }
  }

  private void checkAnnotations(ParsedSource source, Diagnostics diagnostics) {
    for (AnnotationExpr annotation : source.compilationUnit().findAll(AnnotationExpr.class)) {
      Node parent = annotation.getParentNode().orElse(null);
      if (!(parent instanceof TypeDeclaration<?>) && !(parent instanceof MethodDeclaration)) {
        continue;
      }
      try {
        annotation.resolve();
        checkAnnotationReferences(annotation, source.path(), diagnostics);
      } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
        diagnostics.error(location(source.path(), annotation),
            "Cannot resolve potentially mapping-bearing annotation '" + annotation.getNameAsString()
                + "': " + exception.getMessage());
      }
    }
  }

  private void checkAnnotationReferences(AnnotationExpr annotation, Path file, Diagnostics diagnostics) {
    for (NameExpr name : annotation.findAll(NameExpr.class)) {
      if (!isFieldAccessScope(name)) {
        try {
          name.resolve();
        } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
          diagnostics.error(location(file, name),
              "Cannot resolve annotation value '" + name + "': " + exception.getMessage());
        }
      }
    }
    for (FieldAccessExpr field : annotation.findAll(FieldAccessExpr.class)) {
      if (!isFieldAccessScope(field)) {
        try {
          field.resolve();
        } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
          diagnostics.error(location(file, field),
              "Cannot resolve annotation value '" + field + "': " + exception.getMessage());
        }
      }
    }
  }

  private boolean isFieldAccessScope(Expression expression) {
    return expression.getParentNode()
        .filter(FieldAccessExpr.class::isInstance)
        .map(FieldAccessExpr.class::cast)
        .map(parent -> parent.getScope() == expression)
        .orElse(false);
  }

  private static SourceLocation location(Path file, Node node) {
    return node.getBegin().map(position -> location(file, position))
        .orElseGet(() -> SourceLocation.file(file));
  }

  private static SourceLocation location(Path file, Position position) {
    return new SourceLocation(file, position.line, position.column);
  }
}
