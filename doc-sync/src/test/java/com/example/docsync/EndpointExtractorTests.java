package com.example.docsync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.docsync.analysis.DiscoveredEndpoint;
import com.example.docsync.analysis.SourceAnalysis;
import com.example.docsync.diagnostic.Diagnostics;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EndpointExtractorTests {
  @TempDir
  Path root;

  @Test
  void discoversMethodsPathsArraysAliasesAndMediaOverrides() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController
        @RequestMapping(path = {"/a", "/b"}, produces = "application/json", consumes = "text/plain")
        class Controller {
          @GetMapping(value = {"/one", "two"}) String get() { return ""; }
          @PostMapping(path = "/post", produces = "text/plain") String post() { return ""; }
          @PutMapping("/put") String put() { return ""; }
          @PatchMapping("/patch") String patch() { return ""; }
          @DeleteMapping("/delete") String delete() { return ""; }
          @RequestMapping(path = "/custom", method = {RequestMethod.GET, RequestMethod.PUT})
          String custom() { return ""; }
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    List<DiscoveredEndpoint> endpoints = ExtractorFixtures.endpoints(source, diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(16, endpoints.size());
    Set<String> identities = endpoints.stream().map(endpoint -> endpoint.method() + " " + endpoint.path())
        .collect(Collectors.toSet());
    assertTrue(identities.containsAll(Set.of("GET /a/one", "GET /b/two", "POST /a/post",
        "PUT /b/put", "PATCH /a/patch", "DELETE /b/delete", "GET /a/custom", "PUT /b/custom")));
    assertEquals(List.of("text/plain"), endpoints.stream().filter(endpoint -> endpoint.method().equals("POST"))
        .findFirst().orElseThrow().produces());
    assertEquals(List.of("text/plain"), endpoints.get(0).consumes());
  }

  @Test
  void combinesClassAndMethodHttpConditionsUsingSpringUnion() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController @RequestMapping(path = "/base", method = RequestMethod.GET)
        class Controller {
          @PostMapping("item") void item() {}
          @RequestMapping("inherited") void inherited() {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    Set<String> identities = ExtractorFixtures.endpoints(source, diagnostics).stream()
        .map(endpoint -> endpoint.method() + " " + endpoint.path()).collect(Collectors.toSet());
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(Set.of("GET /base/item", "POST /base/item", "GET /base/inherited"), identities);
  }

  @Test
  void rejectsUnsupportedConditionsAndDynamicPaths() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping(path = "${prefix}/resource", params = "mode=full") void get() {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    assertTrue(ExtractorFixtures.endpoints(source, diagnostics).isEmpty());
    assertTrue(diagnostics.hasErrors());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("Runtime-dependent")));
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("condition")));
    assertTrue(diagnostics.snapshot().stream().allMatch(item -> item.location().line() > 0));
  }

  @Test
  void rejectsDuplicateHandlersAndUnconstrainedMappings() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController class Controller {
          @GetMapping("/same") void one() {}
          @GetMapping("/same") void two() {}
          @RequestMapping("/anything") void any() {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    assertTrue(ExtractorFixtures.endpoints(source, diagnostics).isEmpty());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("Multiple handlers")));
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("Unconstrained")));
  }

  @Test
  void rejectsCustomComposedControllersInsteadOfOmittingThem() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController @interface Api {}
        @Api class Controller { @GetMapping("/x") void x() {} }
        """);
    Diagnostics diagnostics = new Diagnostics();
    assertTrue(ExtractorFixtures.endpoints(source, diagnostics).isEmpty());
    assertTrue(diagnostics.hasErrors());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("potential controller")));
  }

  @Test
  void resolvesSourceConstantsAndEmptyMediaOverrides() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        import org.springframework.http.MediaType;
        @RestController @RequestMapping(value = {}, path = Controller.BASE, produces = MediaType.APPLICATION_JSON_VALUE)
        class Controller {
          static final String BASE = "/base";
          @GetMapping(path = "/item", produces = {}) void get() {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    List<DiscoveredEndpoint> endpoints = ExtractorFixtures.endpoints(source, diagnostics);
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals("/base/item", endpoints.get(0).path());
    assertEquals(List.of("application/json"), endpoints.get(0).produces());
  }

  @Test
  void reportsInheritedControllerMappings() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController class Base { @GetMapping("/base") void get() {} }
        class Child extends Base {}
        """);
    Diagnostics diagnostics = new Diagnostics();
    assertTrue(ExtractorFixtures.endpoints(source, diagnostics).isEmpty());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item -> item.message().contains("Inherited")));
  }

  @Test
  void discoversRecordControllersWithClassAndMethodMappings() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController @RequestMapping("/records")
        record Controller() {
          @GetMapping("/{id}") String get(@PathVariable("id") long id) { return ""; }
          @PostMapping("/new") String create() { return ""; }
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    Set<String> identities = ExtractorFixtures.endpoints(source, diagnostics).stream()
        .map(endpoint -> endpoint.method() + " " + endpoint.path()).collect(Collectors.toSet());
    assertFalse(diagnostics.hasErrors(), () -> diagnostics.snapshot().toString());
    assertEquals(Set.of("GET /records/{id}", "POST /records/new"), identities);
  }

  @Test
  void recordControllersWithInterfacesFailRatherThanDisappearing() throws IOException {
    SourceAnalysis source = ExtractorFixtures.parse(root, "Controller.java", """
        import org.springframework.web.bind.annotation.*;
        @RestController record Controller() implements Runnable {
          @GetMapping("/x") public void run() {}
        }
        """);
    Diagnostics diagnostics = new Diagnostics();
    assertTrue(ExtractorFixtures.endpoints(source, diagnostics).isEmpty());
    assertTrue(diagnostics.snapshot().stream().anyMatch(item ->
        item.message().contains("Controller inheritance and interfaces") && item.location().line() > 0));
  }
}
