package com.example.docsync.model;

import java.util.Objects;

public record ResponseField(String name, KnownValue<String> type, SourceLocation source) {

  public ResponseField {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(source, "source");
  }
}
