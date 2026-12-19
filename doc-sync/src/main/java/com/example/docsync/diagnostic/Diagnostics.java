package com.example.docsync.diagnostic;

import com.example.docsync.model.SourceLocation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Diagnostics {

  private static final Comparator<Diagnostic> ORDER =
      Comparator.comparing((Diagnostic diagnostic) -> diagnostic.location().file().toString())
          .thenComparingInt(diagnostic -> diagnostic.location().line())
          .thenComparingInt(diagnostic -> diagnostic.location().column())
          .thenComparing(Diagnostic::severity)
          .thenComparing(Diagnostic::message);

  private final List<Diagnostic> entries = new ArrayList<>();

  public void addAll(List<Diagnostic> diagnostics) {
    entries.addAll(List.copyOf(diagnostics));
  }

  public void warning(SourceLocation location, String message) {
    entries.add(new Diagnostic(Diagnostic.Severity.WARNING, location, message));
  }

  public void error(SourceLocation location, String message) {
    entries.add(new Diagnostic(Diagnostic.Severity.ERROR, location, message));
  }

  public boolean hasErrors() {
    return entries.stream().anyMatch(entry -> entry.severity() == Diagnostic.Severity.ERROR);
  }

  public List<Diagnostic> snapshot() {
    return entries.stream().sorted(ORDER).toList();
  }
}
