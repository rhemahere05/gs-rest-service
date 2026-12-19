package com.example.docsync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.docsync.analysis.DiscoveredEndpoint;
import com.example.docsync.analysis.ResponseExtractor;
import com.example.docsync.analysis.SourceAnalysis;
import com.example.docsync.analysis.SourceAnalyzer;
import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.KnownValue;
import com.example.docsync.model.ResponseDetails;
import com.example.docsync.model.ResponseField;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ResponseExtractorTests {
  @TempDir
  Path root;

  @Test
  void extractsRecordFieldsExplicitStatusAndMedia() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        import org.springframework.http.HttpStatus;
        record Greeting(long id, String content) {}
        @RestController class Controller {
          @GetMapping(value = "/greeting", produces = "application/json")
          @ResponseStatus(HttpStatus.CREATED)
          Greeting greeting() { return new Greeting(1, "Hello"); }
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    ResponseDetails response = new ResponseExtractor().extract(endpoint, source.sources(), diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(KnownValue.known(201), response.status());
    assertEquals(KnownValue.known(List.of("application/json")), response.mediaConditions());
    List<ResponseField> fields = response.declaredFields().value().orElseThrow();
    assertEquals(List.of("id", "content"), fields.stream().map(ResponseField::name).toList());
    assertEquals(List.of("long", "java.lang.String"),
        fields.stream().map(field -> field.type().value().orElseThrow()).toList());
    assertEquals(KnownValue.State.UNKNOWN, response.serializedProperties().state());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("Serialized")));
  }

  @Test
  void reportsDynamicStatusAndExternalResponseUnknown() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.http.ResponseEntity;
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping("/x") ResponseEntity<MissingExternal> run() { return null; }
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    ResponseDetails response = new ResponseExtractor().extract(endpoint, source.sources(), diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(KnownValue.State.UNKNOWN, response.status().state());
    assertEquals(KnownValue.State.UNKNOWN, response.mediaConditions().state());
    assertEquals(KnownValue.State.UNKNOWN, response.declaredFields().state());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("runtime")));
  }

  @Test
  void readsCurrentGreetingRecordFromActualSource() {
    Path actual = Path.of("..", "complete", "src", "main", "java").toAbsolutePath().normalize();
    SourceAnalysis source = new SourceAnalyzer().analyze(actual);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).stream()
        .filter(item -> item.method().equals("GET") && item.path().equals("/greeting"))
        .findFirst().orElseThrow();
    ResponseDetails response = new ResponseExtractor().extract(endpoint, source.sources(), diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals("GET", endpoint.method());
    assertEquals("/greeting", endpoint.path());
    assertEquals(List.of("id", "content"), response.declaredFields().value().orElseThrow().stream()
        .map(ResponseField::name).toList());
  }

  @Test
  void responseEntityRetainsRecordFieldsButStatusIsUnknown() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.http.ResponseEntity;
        import org.springframework.web.bind.annotation.*;
        record Greeting(long id) {}
        @RestController class Controller {
          @GetMapping("/x") ResponseEntity<Greeting> run() { return null; }
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    ResponseDetails response = new ResponseExtractor().extract(endpoint, source.sources(), diagnostics);
    assertEquals(KnownValue.State.UNKNOWN, response.status().state());
    assertEquals("id", response.declaredFields().value().orElseThrow().get(0).name());
  }

  @Test
  void responseStatusReasonDoesNotClaimDeclaredBodyFields() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.http.HttpStatus;
        import org.springframework.web.bind.annotation.*;
        record Greeting(long id) {}
        @RestController class Controller {
          @GetMapping("/x") @ResponseStatus(value = HttpStatus.BAD_REQUEST, reason = "bad")
          Greeting run() { return null; }
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    ResponseDetails response = new ResponseExtractor().extract(endpoint, source.sources(), diagnostics);
    assertEquals(KnownValue.known(400), response.status());
    assertEquals(KnownValue.State.UNKNOWN, response.declaredFields().state());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("reason")));
  }

  @Test
  void methodResponseStatusOverridesControllerStatus() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.http.HttpStatus;
        import org.springframework.web.bind.annotation.*;
        @RestController @ResponseStatus(HttpStatus.ACCEPTED)
        class Controller {
          @GetMapping("/default") void first() {}
          @PostMapping("/override") @ResponseStatus(code = HttpStatus.CREATED) void second() {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    List<DiscoveredEndpoint> endpoints = ExtractorFixtures.endpoints(source, diagnostics);
    ResponseExtractor extractor = new ResponseExtractor();
    assertEquals(KnownValue.known(202), extractor.extract(endpoints.get(0), source.sources(), diagnostics).status());
    assertEquals(KnownValue.known(201), extractor.extract(endpoints.get(1), source.sources(), diagnostics).status());
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
  }

  @Test
  void knownCollectionCanRetainExplicitStatusWithoutInventingSchema() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import java.util.List;
        import org.springframework.http.HttpStatus;
        import org.springframework.web.bind.annotation.*;
        record Greeting(long id) {}
        @RestController class Controller {
          @GetMapping("/x") @ResponseStatus(HttpStatus.CREATED)
          List<Greeting> run() { return null; }
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    DiscoveredEndpoint endpoint = ExtractorFixtures.endpoints(source, diagnostics).get(0);
    ResponseDetails response = new ResponseExtractor().extract(endpoint, source.sources(), diagnostics);
    assertEquals(KnownValue.known(201), response.status());
    assertEquals(KnownValue.State.UNKNOWN, response.declaredFields().state());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("Generic")));
  }

  @Test
  void dynamicStatusTypesAndSubtypesAreUnknownWithWarnings() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.http.*;
        import org.springframework.web.ErrorResponse;
        import org.springframework.web.ErrorResponseException;
        import org.springframework.web.bind.annotation.*;
        class CustomProblem extends ProblemDetail {}
        class CustomError extends ErrorResponseException {
          CustomError() { super(HttpStatus.BAD_REQUEST); }
        }
        @RestController class Controller {
          @GetMapping("/problem") ProblemDetail problem() { return ProblemDetail.forStatus(404); }
          @GetMapping("/error") ErrorResponse error() { return null; }
          @GetMapping("/subtype") ErrorResponseException subtype() { return null; }
          @GetMapping("/custom-problem") CustomProblem customProblem() { return null; }
          @GetMapping("/custom-error") CustomError customError() { return null; }
          @GetMapping("/object") Object object() { return ResponseEntity.notFound().build(); }
          @GetMapping("/entity") HttpEntity<String> entity() { return ResponseEntity.notFound().build(); }
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    List<DiscoveredEndpoint> endpoints = ExtractorFixtures.endpoints(source, diagnostics);
    assertEquals(7, endpoints.size());
    for (DiscoveredEndpoint endpoint : endpoints) {
      Diagnostics responseDiagnostics = new Diagnostics();
      ResponseDetails response = new ResponseExtractor().extract(endpoint, source.sources(), responseDiagnostics);
      assertEquals(KnownValue.State.UNKNOWN, response.status().state(), endpoint.path());
      assertTrue(responseDiagnostics.snapshot().stream()
          .anyMatch(item -> item.message().contains("Response status")), endpoint.path());
    }
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
  }
}
