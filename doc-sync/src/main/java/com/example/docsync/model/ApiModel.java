package com.example.docsync.model;

import java.util.Comparator;
import java.util.List;

public record ApiModel(List<Endpoint> endpoints) {

  public ApiModel {
    endpoints = endpoints.stream()
        .sorted(Comparator.comparing(Endpoint::path)
            .thenComparing(Endpoint::method)
            .thenComparing(endpoint -> endpoint.source().file().toString())
            .thenComparingInt(endpoint -> endpoint.source().line())
            .thenComparingInt(endpoint -> endpoint.source().column()))
        .toList();
  }
}
