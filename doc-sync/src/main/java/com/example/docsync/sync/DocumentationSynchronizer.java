package com.example.docsync.sync;

import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.SourceLocation;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

public final class DocumentationSynchronizer {
  private final ManagedReference.AtomicMove move;

  public DocumentationSynchronizer() {
    this(ManagedReference::atomicMove);
  }

  DocumentationSynchronizer(ManagedReference.AtomicMove move) {
    this.move = Objects.requireNonNull(move, "move");
  }

  public DocumentationResult generate(Path repositoryRoot) {
    Path root = Objects.requireNonNull(repositoryRoot, "repositoryRoot");
    Diagnostics diagnostics = new Diagnostics();
    try {
      ManagedReference reference = new ManagedReference(root, move);
      Optional<byte[]> content = DocumentationAnalysis.render(root, diagnostics);
      if (content.isPresent()) {
        reference.write(content.orElseThrow());
      }
    } catch (IOException exception) {
      diagnostics.error(SourceLocation.file(root.resolve("docs").resolve("api.md")),
          "Cannot generate managed documentation: " + exception.getMessage());
    }
    return new DocumentationResult(diagnostics.snapshot());
  }
}
