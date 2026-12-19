package com.example.docsync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.docsync.diagnostic.Diagnostic;
import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.ApiModel;
import com.example.docsync.model.Endpoint;
import com.example.docsync.model.KnownValue;
import com.example.docsync.model.ResponseDetails;
import com.example.docsync.model.SourceLocation;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ModelAndDiagnosticsTests {

  @Test
  void knownAbsentUnknownAndNotApplicableAreDistinct() {
    assertEquals(KnownValue.State.KNOWN, KnownValue.known(false).state());
    assertEquals(false, KnownValue.known(false).value().orElseThrow());
    assertEquals(KnownValue.State.ABSENT, KnownValue.absent().state());
    assertEquals(KnownValue.State.UNKNOWN, KnownValue.unknown().state());
    assertEquals(KnownValue.State.NOT_APPLICABLE, KnownValue.notApplicable().state());
    assertThrows(IllegalArgumentException.class,
        () -> new KnownValue<>(KnownValue.State.KNOWN, Optional.empty()));
    assertThrows(IllegalArgumentException.class,
        () -> new KnownValue<>(KnownValue.State.UNKNOWN, Optional.of("misleading")));
  }

  @Test
  void responseModelCopiesMutableLists() {
    List<String> media = new ArrayList<>(List.of("application/json"));
    ResponseDetails response = new ResponseDetails(KnownValue.known(200), KnownValue.known(media),
        KnownValue.known("Greeting"), KnownValue.absent(), KnownValue.unknown());
    media.add("text/plain");
    assertEquals(List.of("application/json"), response.mediaConditions().value().orElseThrow());
    assertThrows(UnsupportedOperationException.class,
        () -> response.mediaConditions().value().orElseThrow().add("text/plain"));
  }

  @Test
  void modelOrdersEndpointsIndependentlyOfInputOrder() {
    ResponseDetails response = new ResponseDetails(KnownValue.unknown(), KnownValue.unknown(),
        KnownValue.unknown(), KnownValue.unknown(), KnownValue.unknown());
    SourceLocation source = new SourceLocation(Path.of("Controller.java"), 1, 1);
    Endpoint second = new Endpoint("GET", "/z", List.of(), List.of(), response, source);
    Endpoint first = new Endpoint("POST", "/a", List.of(), List.of(), response, source);
    List<Endpoint> input = new ArrayList<>(List.of(second, first));
    ApiModel model = new ApiModel(input);
    input.clear();
    assertEquals(List.of(first, second), model.endpoints());
    assertThrows(UnsupportedOperationException.class, () -> model.endpoints().clear());
  }

  @Test
  void diagnosticsAreSortedLocatedAndDistinguishErrors() {
    Diagnostics diagnostics = new Diagnostics();
    SourceLocation later = new SourceLocation(Path.of("Controller.java"), 8, 3);
    SourceLocation earlier = new SourceLocation(Path.of("Controller.java"), 2, 1);
    diagnostics.warning(later, "Unknown response");
    assertFalse(diagnostics.hasErrors());
    diagnostics.error(earlier, "Unsupported mapping");

    List<Diagnostic> snapshot = diagnostics.snapshot();
    assertTrue(diagnostics.hasErrors());
    assertEquals(Diagnostic.Severity.ERROR, snapshot.get(0).severity());
    assertEquals(earlier, snapshot.get(0).location());
    assertEquals(Diagnostic.Severity.WARNING, snapshot.get(1).severity());
    assertThrows(UnsupportedOperationException.class, () -> snapshot.clear());
    assertThrows(IllegalArgumentException.class,
        () -> new SourceLocation(Path.of("Controller.java"), 2, 0));
  }
}
