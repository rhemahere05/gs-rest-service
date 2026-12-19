package com.example.docsync.sync;

import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.SourceLocation;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

public final class DocumentationValidator {

  public DocumentationResult validate(Path repositoryRoot) {
    Path root = Objects.requireNonNull(repositoryRoot, "repositoryRoot");
    Path target = root.resolve("docs").resolve("api.md");
    Diagnostics diagnostics = new Diagnostics();
    try {
      ManagedReference reference = new ManagedReference(root, ManagedReference::atomicMove);
      Optional<byte[]> expected = DocumentationAnalysis.render(root, diagnostics);
      if (expected.isPresent()) {
        Optional<byte[]> existing = reference.read();
        if (existing.isEmpty()) {
          diagnostics.error(SourceLocation.file(target), "Managed documentation is missing; generate docs/api.md");
        } else if (!ManagedReference.hasMarker(existing.orElseThrow())) {
          diagnostics.error(SourceLocation.file(target), "Managed documentation is unmarked; preserve or relocate it before generation");
        } else if (!Arrays.equals(expected.orElseThrow(), existing.orElseThrow())) {
          diagnostics.error(SourceLocation.file(target), "Managed documentation is stale; regenerate docs/api.md");
        }
      }
    } catch (IOException exception) {
      diagnostics.error(SourceLocation.file(target), "Cannot validate managed documentation: " + exception.getMessage());
    }
    return new DocumentationResult(diagnostics.snapshot());
  }
}
