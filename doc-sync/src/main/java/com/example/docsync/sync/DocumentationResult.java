package com.example.docsync.sync;

import com.example.docsync.diagnostic.Diagnostic;
import java.util.List;

public record DocumentationResult(List<Diagnostic> diagnostics) {

  public DocumentationResult {
    diagnostics = List.copyOf(diagnostics);
  }

  public boolean successful() {
    return diagnostics.stream().noneMatch(item -> item.severity() == Diagnostic.Severity.ERROR);
  }
}
