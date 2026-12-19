package com.example.docsync.analysis;

import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.ApiModel;
import com.example.docsync.model.Endpoint;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class ApiAnalyzer {

  public ApiAnalysis analyze(Path sourceRoot) {
    SourceAnalysis source = new SourceAnalyzer().analyze(sourceRoot);
    Diagnostics diagnostics = new Diagnostics();
    diagnostics.addAll(source.diagnostics());
    if (diagnostics.hasErrors()) {
      return new ApiAnalysis(Optional.empty(), diagnostics.snapshot());
    }

    List<DiscoveredEndpoint> discovered = new EndpointExtractor().extract(source.sources(), diagnostics);
    List<Endpoint> endpoints = new ArrayList<>();
    RequestParameterExtractor parameters = new RequestParameterExtractor();
    ResponseExtractor responses = new ResponseExtractor();
    for (DiscoveredEndpoint endpoint : discovered) {
      endpoints.add(new Endpoint(endpoint.method(), endpoint.path(),
          endpoint.consumes().stream().map(value -> "Consumes: " + value).toList(),
          parameters.extract(endpoint, diagnostics),
          responses.extract(endpoint, source.sources(), diagnostics),
          AnnotationSupport.location(endpoint.source(), endpoint.handler())));
    }
    return new ApiAnalysis(diagnostics.hasErrors() ? Optional.empty() : Optional.of(new ApiModel(endpoints)),
        diagnostics.snapshot());
  }
}
