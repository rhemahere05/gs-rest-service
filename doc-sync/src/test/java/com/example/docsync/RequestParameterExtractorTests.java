package com.example.docsync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.docsync.analysis.DiscoveredEndpoint;
import com.example.docsync.analysis.RequestParameterExtractor;
import com.example.docsync.analysis.SourceAnalysis;
import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.KnownValue;
import com.example.docsync.model.RequestParameter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RequestParameterExtractorTests {
  @TempDir
  Path root;

  @Test
  void extractsBindingsDefaultsOptionalBodyAndImplicitParameters() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import java.util.Optional;
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @PostMapping("/x/{id}") String run(@RequestParam(defaultValue = "World") String name,
              @PathVariable("id") long id, @RequestHeader(name = "X-Mode", required = false) String header,
              @RequestBody(required = false) String body, @RequestParam("q") Optional<String> query,
              int page) { return ""; }
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    List<RequestParameter> parameters = new RequestParameterExtractor().extract(endpoint, diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(6, parameters.size());
    assertEquals(KnownValue.known("name"), parameters.get(0).name());
    assertEquals(RequestParameter.NameOrigin.SOURCE, parameters.get(0).nameOrigin());
    assertEquals(KnownValue.known("World"), parameters.get(0).defaultValue());
    assertEquals(KnownValue.known(false), parameters.get(0).required());
    assertEquals(RequestParameter.Location.PATH, parameters.get(1).location());
    assertEquals(KnownValue.known("id"), parameters.get(1).name());
    assertEquals(KnownValue.known("X-Mode"), parameters.get(2).name());
    assertEquals(KnownValue.known(false), parameters.get(2).required());
    assertEquals(RequestParameter.Location.BODY, parameters.get(3).location());
    assertEquals(KnownValue.State.NOT_APPLICABLE, parameters.get(3).name().state());
    assertEquals(KnownValue.State.NOT_APPLICABLE, parameters.get(3).defaultValue().state());
    assertEquals(KnownValue.known(false), parameters.get(4).required());
    assertEquals(KnownValue.known("page"), parameters.get(5).name());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("source-derived")));
  }

  @Test
  void unnamedMapBindsMultipleParameters() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import java.util.Map;
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping("/x") void run(@RequestParam Map<String, String> values) {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    List<RequestParameter> result = new RequestParameterExtractor().extract(endpoint, diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(KnownValue.State.NOT_APPLICABLE, result.get(0).name().state());
    assertEquals(RequestParameter.NameOrigin.NOT_APPLICABLE, result.get(0).nameOrigin());
    assertEquals(KnownValue.known(false), result.get(0).required());
  }

  @Test
  void unknownDefaultsWarnAndUnsupportedImplicitArgumentsFail() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping("/x") void run(@RequestParam(defaultValue = "${value}") String name, Object custom) {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    assertTrue(new RequestParameterExtractor().extract(endpoint, diagnostics).isEmpty());
    assertTrue(diagnostics.hasErrors());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("default")));
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("Unsupported unannotated")));
  }

  @Test
  void resolvesConstantsAndImplicitReferenceParameterIsOptional() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          static final String DEFAULT = "a" + "b";
          static final boolean REQUIRED = false;
          @GetMapping("/x") void run(@RequestParam(value = "", name = "q", defaultValue = DEFAULT,
              required = REQUIRED) String query, String other) {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    List<RequestParameter> result = new RequestParameterExtractor().extract(endpoint, diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(KnownValue.known("q"), result.get(0).name());
    assertEquals(KnownValue.known("ab"), result.get(0).defaultValue());
    assertEquals(KnownValue.known(false), result.get(0).required());
    assertEquals(KnownValue.known(false), result.get(1).required());
  }

  @Test
  void unnamedMapsAndUnknownDefaultsPreserveActualRequiredness() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import java.util.Map;
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping("/x/{id}") void run(@PathVariable Map<String, String> path,
              @RequestHeader Map<String, String> headers,
              @RequestParam(required = false, defaultValue = "${default}") String q) {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    List<RequestParameter> result = new RequestParameterExtractor().extract(endpoint, diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(KnownValue.State.NOT_APPLICABLE, result.get(0).name().state());
    assertEquals(KnownValue.known(false), result.get(0).required());
    assertEquals(KnownValue.State.NOT_APPLICABLE, result.get(1).name().state());
    assertEquals(KnownValue.known(false), result.get(1).required());
    assertEquals(KnownValue.State.UNKNOWN, result.get(2).defaultValue().state());
    assertEquals(KnownValue.known(false), result.get(2).required());
  }

  @Test
  void optionalRemainsOptionalWhenItsElementTypeCannotBeResolved() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import java.util.Optional;
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping("/x") void run(@RequestParam("q") Optional<MissingType> q) {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    List<RequestParameter> result = new RequestParameterExtractor().extract(endpoint, diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(KnownValue.State.UNKNOWN, result.get(0).type().state());
    assertEquals(KnownValue.known(false), result.get(0).required());
  }
}
