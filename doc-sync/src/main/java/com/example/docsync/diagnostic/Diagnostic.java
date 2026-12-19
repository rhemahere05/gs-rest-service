package com.example.docsync.diagnostic;

import com.example.docsync.model.SourceLocation;
import java.util.Objects;

public record Diagnostic(Severity severity, SourceLocation location, String message) {

  public enum Severity {
    WARNING, ERROR
  }

  public Diagnostic {
    Objects.requireNonNull(severity, "severity");
    Objects.requireNonNull(location, "location");
    Objects.requireNonNull(message, "message");
    if (message.isBlank()) {
      throw new IllegalArgumentException("Diagnostic message must not be blank");
    }
  }
}
