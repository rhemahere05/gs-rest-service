package com.example.docsync.model;

import java.util.List;
import java.util.Objects;

public record Endpoint(
    String method,
    String path,
    List<String> conditions,
    List<RequestParameter> parameters,
    ResponseDetails response,
    SourceLocation source) {

  public Endpoint {
    Objects.requireNonNull(method, "method");
    Objects.requireNonNull(path, "path");
    if (method.isBlank() || path.isBlank()) {
      throw new IllegalArgumentException("Method and path must not be blank");
    }
    conditions = List.copyOf(conditions);
    parameters = List.copyOf(parameters);
    Objects.requireNonNull(response, "response");
    Objects.requireNonNull(source, "source");
  }
}
