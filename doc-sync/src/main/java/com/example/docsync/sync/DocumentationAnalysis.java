package com.example.docsync.sync;

import com.example.docsync.analysis.ApiAnalysis;
import com.example.docsync.analysis.ApiAnalyzer;
import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.render.MarkdownRenderer;
import java.nio.file.Path;
import java.util.Optional;

final class DocumentationAnalysis {

  static Optional<byte[]> render(Path root, Diagnostics diagnostics) {
    Path source = root.resolve("complete").resolve("src").resolve("main").resolve("java");
    ApiAnalysis analysis = new ApiAnalyzer().analyze(source);
    diagnostics.addAll(analysis.diagnostics());
    return analysis.model().map(model -> new MarkdownRenderer().render(model));
  }

  private DocumentationAnalysis() {
  }
}
