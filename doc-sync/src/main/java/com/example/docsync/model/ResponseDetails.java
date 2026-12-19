package com.example.docsync.model;

import java.util.List;
import java.util.Objects;

public record ResponseDetails(
    KnownValue<Integer> status,
    KnownValue<List<String>> mediaConditions,
    KnownValue<String> type,
    KnownValue<List<ResponseField>> declaredFields,
    KnownValue<List<ResponseField>> serializedProperties) {

  public ResponseDetails {
    Objects.requireNonNull(status, "status");
    mediaConditions = copyListValue(mediaConditions);
    Objects.requireNonNull(type, "type");
    declaredFields = copyListValue(declaredFields);
    serializedProperties = copyListValue(serializedProperties);
  }

  private static <T> KnownValue<List<T>> copyListValue(KnownValue<List<T>> value) {
    Objects.requireNonNull(value, "value");
    return value.state() == KnownValue.State.KNOWN
        ? KnownValue.known(List.copyOf(value.value().orElseThrow()))
        : value;
  }
}
