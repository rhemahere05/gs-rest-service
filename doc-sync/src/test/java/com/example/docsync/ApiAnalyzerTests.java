package com.example.docsync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.docsync.analysis.ApiAnalysis;
import com.example.docsync.analysis.ApiAnalyzer;
import com.example.docsync.diagnostic.Diagnostic;
import com.example.docsync.model.Endpoint;
import com.example.docsync.model.KnownValue;
import com.example.docsync.model.RequestParameter;
import com.example.docsync.model.ResponseField;
import com.example.docsync.render.MarkdownRenderer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApiAnalyzerTests {
  @TempDir
  Path root;

  @Test
  void analyzesActualGreetingWithoutStartingApplication() {
    Path actual = Path.of("..", "complete", "src", "main", "java").toAbsolutePath().normalize();
    ApiAnalysis result = new ApiAnalyzer().analyze(actual);
    assertFalse(result.hasErrors(), () -> result.diagnostics().toString());
    Endpoint endpoint = result.model().orElseThrow().endpoints().stream()
        .filter(item -> item.method().equals("GET") && item.path().equals("/greeting"))
        .findFirst().orElseThrow();
    assertEquals("GET", endpoint.method());
    assertEquals("/greeting", endpoint.path());
    assertEquals(1, endpoint.parameters().size());
    RequestParameter parameter = endpoint.parameters().get(0);
    assertEquals(RequestParameter.Location.REQUEST_PARAMETER, parameter.location());
    assertEquals(KnownValue.known("name"), parameter.name());
    assertEquals(KnownValue.known("java.lang.String"), parameter.type());
    assertEquals(KnownValue.known(false), parameter.required());
    assertEquals(KnownValue.known("World"), parameter.defaultValue());
    assertEquals(KnownValue.known("com.example.restservice.Greeting"), endpoint.response().type());
    Map<String, KnownValue<String>> fields = endpoint.response().declaredFields().value().orElseThrow().stream()
        .collect(Collectors.toMap(ResponseField::name, ResponseField::type));
    assertEquals(Map.of("id", KnownValue.known("long"), "content", KnownValue.known("java.lang.String")), fields);
    assertTrue(result.diagnostics().stream().anyMatch(item -> item.severity() == Diagnostic.Severity.WARNING
        && item.message().contains("source-derived")));
    String markdown = new String(new MarkdownRenderer().render(result.model().orElseThrow()), StandardCharsets.UTF_8);
    assertTrue(markdown.contains("## GET /greeting"));
    assertTrue(markdown.contains("| request parameter (query or form) | name | source-derived | "
        + "java\\.lang\\.String | false | World |"));
    assertTrue(markdown.contains("| id | long |"));
    assertTrue(markdown.contains("| content | java\\.lang\\.String |"));
    assertTrue(markdown.contains("com\\.example\\.restservice\\.Greeting"));
  }

  @Test
  void combinesMappingsParametersAndMediaConditions() throws IOException {
    Files.writeString(root.resolve("Controller.java"), """
        import org.springframework.web.bind.annotation.*;
        record Reply(String value) {}
        @RestController @RequestMapping("/api")
        class Controller {
          @PostMapping(value={"/a", "/b"}, consumes="application/json", produces="text/plain")
          Reply run(@RequestHeader(name="X-Mode") String mode, @RequestBody Reply body) { return body; }
        }
        """);
    ApiAnalysis result = new ApiAnalyzer().analyze(root);
    assertFalse(result.hasErrors(), () -> result.diagnostics().toString());
    assertEquals(2, result.model().orElseThrow().endpoints().size());
    for (Endpoint endpoint : result.model().orElseThrow().endpoints()) {
      assertEquals("POST", endpoint.method());
      assertEquals(List.of("Consumes: application/json"), endpoint.conditions());
      assertEquals(KnownValue.known(List.of("text/plain")), endpoint.response().mediaConditions());
      assertEquals(2, endpoint.parameters().size());
    }
    assertEquals(List.of("/api/a", "/api/b"), result.model().orElseThrow().endpoints().stream()
        .map(Endpoint::path).toList());
  }

  @Test
  void unsupportedMappingDoesNotExposePartialModel() throws IOException {
    Files.writeString(root.resolve("Controller.java"), """
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping("/good") String good() { return ""; }
          @GetMapping(value="/bad", params="x") String bad() { return ""; }
        }
        """);
    ApiAnalysis result = new ApiAnalyzer().analyze(root);
    assertTrue(result.hasErrors());
    assertTrue(result.model().isEmpty());
    assertTrue(result.diagnostics().stream().anyMatch(item -> item.severity() == Diagnostic.Severity.ERROR
        && item.message().contains("params") && item.location().line() > 0));
  }

  @Test
  void unsupportedParameterPreventsSuccessfulAnalysis() throws IOException {
    Files.writeString(root.resolve("Controller.java"), """
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping("/x") String run(Object unsupported) { return ""; }
        }
        """);
    ApiAnalysis result = new ApiAnalyzer().analyze(root);
    assertTrue(result.hasErrors());
    assertTrue(result.model().isEmpty());
    assertTrue(result.diagnostics().stream().anyMatch(item -> item.message().contains("Unsupported unannotated")));
  }

  @Test
  void uncertainDetailsWarnButPreserveSuccessfulModel() throws IOException {
    Files.writeString(root.resolve("Controller.java"), """
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping("/x") MissingExternal run() { return null; }
        }
        """);
    ApiAnalysis result = new ApiAnalyzer().analyze(root);
    assertFalse(result.hasErrors(), () -> result.diagnostics().toString());
    assertEquals(KnownValue.State.UNKNOWN,
        result.model().orElseThrow().endpoints().get(0).response().type().state());
    assertTrue(result.diagnostics().stream().anyMatch(item -> item.severity() == Diagnostic.Severity.WARNING
        && item.message().contains("Cannot resolve type")));
  }

  @Test
  void parserErrorsPropagateWithoutModel() {
    ApiAnalysis result = new ApiAnalyzer().analyze(root.resolve("missing"));
    assertTrue(result.hasErrors());
    assertTrue(result.model().isEmpty());
    assertTrue(result.diagnostics().stream().anyMatch(item -> item.location().file().endsWith("missing")));
  }
}
