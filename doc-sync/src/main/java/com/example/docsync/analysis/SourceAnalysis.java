package com.example.docsync.analysis;

import com.example.docsync.diagnostic.Diagnostic;
import java.util.List;

public record SourceAnalysis(List<ParsedSource> sources, List<Diagnostic> diagnostics) {

  public SourceAnalysis {
    sources = List.copyOf(sources);
    diagnostics = List.copyOf(diagnostics);
  }

  public boolean hasErrors() {
    return diagnostics.stream().anyMatch(diagnostic -> diagnostic.severity() == Diagnostic.Severity.ERROR);
  }
}
