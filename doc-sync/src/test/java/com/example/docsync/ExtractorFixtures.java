package com.example.docsync;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.example.docsync.analysis.DiscoveredEndpoint;
import com.example.docsync.analysis.EndpointExtractor;
import com.example.docsync.analysis.SourceAnalysis;
import com.example.docsync.analysis.SourceAnalyzer;
import com.example.docsync.diagnostic.Diagnostics;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

final class ExtractorFixtures {

  static SourceAnalysis parse(Path root, String file, String source) throws IOException {
    Files.writeString(root.resolve(file), source);
    SourceAnalysis result = new SourceAnalyzer().analyze(root);
    assertFalse(result.hasErrors(), () -> result.diagnostics().toString());
    return result;
  }

  static List<DiscoveredEndpoint> endpoints(SourceAnalysis sources, Diagnostics diagnostics) {
    return new EndpointExtractor().extract(sources.sources(), diagnostics);
  }

  private ExtractorFixtures() {
  }
}
