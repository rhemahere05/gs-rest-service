package com.example.docsync.model;

import java.util.Objects;
import java.util.Optional;

public record KnownValue<T>(State state, Optional<T> value) {

  public enum State {
    KNOWN, ABSENT, UNKNOWN, NOT_APPLICABLE
  }

  public KnownValue {
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(value, "value");
    if ((state == State.KNOWN) != value.isPresent()) {
      throw new IllegalArgumentException("Only a known value may contain a value");
    }
  }

  public static <T> KnownValue<T> known(T value) {
    return new KnownValue<>(State.KNOWN, Optional.of(value));
  }

  public static <T> KnownValue<T> absent() {
    return new KnownValue<>(State.ABSENT, Optional.empty());
  }

  public static <T> KnownValue<T> unknown() {
    return new KnownValue<>(State.UNKNOWN, Optional.empty());
  }

  public static <T> KnownValue<T> notApplicable() {
    return new KnownValue<>(State.NOT_APPLICABLE, Optional.empty());
  }
}
