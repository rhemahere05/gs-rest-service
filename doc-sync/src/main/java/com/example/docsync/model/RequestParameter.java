package com.example.docsync.model;

import java.util.Objects;

public record RequestParameter(
    Location location,
    KnownValue<String> name,
    NameOrigin nameOrigin,
    KnownValue<String> type,
    KnownValue<Boolean> required,
    KnownValue<String> defaultValue,
    SourceLocation source) {

  public enum Location {
    REQUEST_PARAMETER, PATH, HEADER, BODY
  }

  public enum NameOrigin {
    EXPLICIT, SOURCE, UNKNOWN, NOT_APPLICABLE
  }

  public RequestParameter {
    Objects.requireNonNull(location, "location");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(nameOrigin, "nameOrigin");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(required, "required");
    Objects.requireNonNull(defaultValue, "defaultValue");
    Objects.requireNonNull(source, "source");
  }
}
