package com.example.docsync.model;

import java.nio.file.Path;
import java.util.Objects;

public record SourceLocation(Path file, int line, int column) {

  public SourceLocation {
    file = Objects.requireNonNull(file, "file").normalize();
    if (line < 0 || column < 0 || (line == 0) != (column == 0)) {
      throw new IllegalArgumentException("Line and column must both be positive or both be zero");
    }
  }

  public static SourceLocation file(Path file) {
    return new SourceLocation(file, 0, 0);
  }
}
