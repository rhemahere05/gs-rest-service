package com.example.docsync.analysis;

import com.example.docsync.diagnostic.Diagnostic;
import com.example.docsync.model.ApiModel;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record ApiAnalysis(Optional<ApiModel> model, List<Diagnostic> diagnostics) {

  public ApiAnalysis {
    Objects.requireNonNull(model, "model");
    diagnostics = List.copyOf(diagnostics);
    boolean errors = diagnostics.stream().anyMatch(item -> item.severity() == Diagnostic.Severity.ERROR);
    if (model.isPresent() == errors) {
      throw new IllegalArgumentException("An API model is available exactly when analysis has no errors");
    }
  }

  public boolean hasErrors() {
    return model.isEmpty();
  }
}
