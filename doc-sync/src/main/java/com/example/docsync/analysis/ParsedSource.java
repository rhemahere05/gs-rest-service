package com.example.docsync.analysis;

import com.github.javaparser.ast.CompilationUnit;
import java.nio.file.Path;
import java.util.Objects;

public record ParsedSource(Path path, CompilationUnit compilationUnit) {

  public ParsedSource {
    path = Objects.requireNonNull(path, "path").normalize();
    Objects.requireNonNull(compilationUnit, "compilationUnit");
  }
}
