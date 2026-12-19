package com.example.docsync.analysis;

import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

public record DiscoveredEndpoint(
    String method,
    String path,
    List<String> consumes,
    List<String> produces,
    Path source,
    TypeDeclaration<?> controller,
    MethodDeclaration handler) {

  public DiscoveredEndpoint {
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(path, "path");
    consumes = List.copyOf(consumes);
    produces = List.copyOf(produces);
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(controller, "controller");
    Objects.requireNonNull(handler, "handler");
  }
}
