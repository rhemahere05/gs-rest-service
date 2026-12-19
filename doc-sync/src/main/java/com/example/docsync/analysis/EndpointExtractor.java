package com.example.docsync.analysis;

import com.example.docsync.diagnostic.Diagnostics;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.web.util.pattern.PathPatternParser;

public final class EndpointExtractor {

  private static final String WEB = "org.springframework.web.bind.annotation.";
  private static final String REST_CONTROLLER = WEB + "RestController";
  private static final String REQUEST_MAPPING = WEB + "RequestMapping";
  private static final Map<String, String> SHORTCUTS = Map.of(
      WEB + "GetMapping", "GET", WEB + "PostMapping", "POST",
      WEB + "PutMapping", "PUT", WEB + "PatchMapping", "PATCH",
      WEB + "DeleteMapping", "DELETE");
  private static final Set<String> METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE");
  private static final Set<String> ATTRIBUTES =
      Set.of("value", "path", "method", "consumes", "produces", "params", "headers", "version", "name");
  private static final Set<String> SAFE_ANNOTATIONS = Set.of(
      "java.lang.Deprecated", "java.lang.Override", "java.lang.SuppressWarnings",
      "org.springframework.boot.autoconfigure.SpringBootApplication");
  private static final Set<String> SAFE_RESPONSE_PARENTS = Set.of(
      "org.springframework.http.ProblemDetail", "org.springframework.http.HttpEntity",
      "org.springframework.http.ResponseEntity", "org.springframework.web.ErrorResponse",
      "org.springframework.web.ErrorResponseException");

  private record Mapping(List<String> paths, Set<String> methods, List<String> consumes,
      List<String> produces, boolean hasConsumes, boolean hasProduces) {
  }

  public List<DiscoveredEndpoint> extract(List<ParsedSource> sources, Diagnostics diagnostics) {
    List<DiscoveredEndpoint> result = new ArrayList<>();
    Map<String, DiscoveredEndpoint> identities = new HashMap<>();
    Map<String, ClassOrInterfaceDeclaration> sourceTypes = new HashMap<>();
    for (ParsedSource source : sources) {
      for (ClassOrInterfaceDeclaration type : source.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)) {
        try {
          String name = type.resolve().getQualifiedName();
          if (sourceTypes.putIfAbsent(name, type) != null) {
            diagnostics.error(AnnotationSupport.location(source.path(), type), "Duplicate source type: " + name);
          }
        } catch (UnsolvedSymbolException | UnsupportedOperationException | IllegalStateException exception) {
          diagnostics.error(AnnotationSupport.location(source.path(), type),
              "Cannot resolve source type " + type.getNameAsString() + ": " + exception.getMessage());
        }
      }
    }
    for (ParsedSource source : sources) {
      for (ClassOrInterfaceDeclaration type : source.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)) {
        extractType(source.path(), type, diagnostics, result, identities, sourceTypes);
      }
      for (RecordDeclaration type : source.compilationUnit().findAll(RecordDeclaration.class)) {
        extractType(source.path(), type, diagnostics, result, identities, sourceTypes);
      }
    }
    return diagnostics.hasErrors() ? List.of() : List.copyOf(result);
  }

  private void extractType(Path file, TypeDeclaration<?> type, Diagnostics diagnostics,
      List<DiscoveredEndpoint> result, Map<String, DiscoveredEndpoint> identities,
      Map<String, ClassOrInterfaceDeclaration> sourceTypes) {
    boolean controller = false;
    for (AnnotationExpr annotation : type.getAnnotations()) {
      Optional<String> name = AnnotationSupport.qualifiedName(annotation, file, diagnostics);
      if (name.isPresent() && name.orElseThrow().equals(REST_CONTROLLER)) {
        controller = true;
      }
    }
    if (!controller) {
      checkNonController(file, type, diagnostics, sourceTypes);
      return;
    }
    if (type instanceof ClassOrInterfaceDeclaration declaration
        && (declaration.isInterface() || !declaration.getExtendedTypes().isEmpty()
            || !declaration.getImplementedTypes().isEmpty())
        || type instanceof RecordDeclaration record && !record.getImplementedTypes().isEmpty()) {
      diagnostics.error(AnnotationSupport.location(file, type), "Controller inheritance and interfaces are unsupported");
      return;
    }
    List<AnnotationExpr> classMappings = mappings(file, type.getAnnotations(), diagnostics, true);
    if (classMappings.size() > 1) {
      diagnostics.error(AnnotationSupport.location(file, type), "Multiple class mapping annotations are unsupported");
      return;
    }
    Mapping base = classMappings.isEmpty() ? emptyMapping()
        : readMapping(file, classMappings.get(0), diagnostics);
    for (MethodDeclaration handler : type.getMethods()) {
      List<AnnotationExpr> methodMappings = mappings(file, handler.getAnnotations(), diagnostics, false);
      if (methodMappings.size() > 1) {
        diagnostics.error(AnnotationSupport.location(file, handler),
            "Multiple mapping annotations on one method are unsupported");
      } else if (methodMappings.size() == 1) {
        addMappings(file, type, handler, base, readMapping(file, methodMappings.get(0), diagnostics),
            diagnostics, result, identities);
      }
    }
  }

  private void checkNonController(Path file, TypeDeclaration<?> type, Diagnostics diagnostics,
      Map<String, ClassOrInterfaceDeclaration> sourceTypes) {
    List<ClassOrInterfaceType> parents = new ArrayList<>();
    if (type instanceof ClassOrInterfaceDeclaration declaration) {
      parents.addAll(declaration.getExtendedTypes());
      parents.addAll(declaration.getImplementedTypes());
    } else if (type instanceof RecordDeclaration record) {
      parents.addAll(record.getImplementedTypes());
    }
    if (inheritsPotentialController(parents, sourceTypes, new LinkedHashSet<>())) {
      diagnostics.error(AnnotationSupport.location(file, type),
          "Inherited or externally defined controller mappings are unsupported");
    }
    for (AnnotationExpr annotation : type.getAnnotations()) {
      Optional<String> name = AnnotationSupport.qualifiedName(annotation, file, diagnostics);
      if (name.isPresent() && !SAFE_ANNOTATIONS.contains(name.orElseThrow())) {
        diagnostics.error(AnnotationSupport.location(file, annotation),
            "Unsupported annotation on potential controller: " + name.orElseThrow());
      }
    }
    for (MethodDeclaration method : type.getMethods()) {
      for (AnnotationExpr annotation : method.getAnnotations()) {
        Optional<String> name = AnnotationSupport.qualifiedName(annotation, file, diagnostics);
        if (name.isPresent() && (name.orElseThrow().equals(REQUEST_MAPPING)
            || SHORTCUTS.containsKey(name.orElseThrow()))) {
          diagnostics.error(AnnotationSupport.location(file, annotation),
              "Mapping on a non-@RestController type is unsupported");
        }
      }
    }
  }

  private boolean inheritsPotentialController(ClassOrInterfaceDeclaration type,
      Map<String, ClassOrInterfaceDeclaration> sourceTypes, Set<String> visited) {
    List<ClassOrInterfaceType> parents = new ArrayList<>(type.getExtendedTypes());
    parents.addAll(type.getImplementedTypes());
    return inheritsPotentialController(parents, sourceTypes, visited);
  }

  private boolean inheritsPotentialController(List<ClassOrInterfaceType> parents,
      Map<String, ClassOrInterfaceDeclaration> sourceTypes, Set<String> visited) {
    for (ClassOrInterfaceType parent : parents) {
      try {
        String name = parent.resolve().asReferenceType().getQualifiedName();
        if (!visited.add(name) || name.startsWith("java.") || SAFE_RESPONSE_PARENTS.contains(name)) {
          continue;
        }
        ClassOrInterfaceDeclaration declaration = sourceTypes.get(name);
        if (declaration == null) {
          return true;
        }
        for (AnnotationExpr annotation : declaration.getAnnotations()) {
          String annotationName = annotation.resolve().getQualifiedName();
          if (annotationName.equals(REST_CONTROLLER)
              || annotationName.equals("org.springframework.stereotype.Controller")
              || annotationName.equals(REQUEST_MAPPING) || SHORTCUTS.containsKey(annotationName)) {
            return true;
          }
        }
        for (MethodDeclaration method : declaration.getMethods()) {
          for (AnnotationExpr annotation : method.getAnnotations()) {
            String annotationName = annotation.resolve().getQualifiedName();
            if (annotationName.equals(REQUEST_MAPPING) || SHORTCUTS.containsKey(annotationName)) {
              return true;
            }
          }
        }
        if (inheritsPotentialController(declaration, sourceTypes, visited)) {
          return true;
        }
      } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
        return true;
      }
    }
    return false;
  }

  private List<AnnotationExpr> mappings(Path file, Iterable<AnnotationExpr> annotations,
      Diagnostics diagnostics, boolean onClass) {
    List<AnnotationExpr> result = new ArrayList<>();
    for (AnnotationExpr annotation : annotations) {
      Optional<String> resolved = AnnotationSupport.qualifiedName(annotation, file, diagnostics);
      if (resolved.isEmpty()) {
        continue;
      }
      String name = resolved.orElseThrow();
      if (name.equals(REQUEST_MAPPING) || SHORTCUTS.containsKey(name)) {
        if (onClass && !name.equals(REQUEST_MAPPING)) {
          diagnostics.error(AnnotationSupport.location(file, annotation), "Shortcut mapping on a class is unsupported");
        }
        result.add(annotation);
      } else if (!name.equals(REST_CONTROLLER) && !name.equals(WEB + "ResponseStatus")
          && !SAFE_ANNOTATIONS.contains(name)) {
        diagnostics.error(AnnotationSupport.location(file, annotation),
            "Unsupported controller or handler annotation: " + name);
      }
    }
    return result;
  }

  private Mapping readMapping(Path file, AnnotationExpr annotation, Diagnostics diagnostics) {
    String annotationName = AnnotationSupport.qualifiedName(annotation, file, diagnostics).orElse("");
    Map<String, Expression> attributes = AnnotationSupport.attributes(annotation, file, diagnostics);
    attributes.forEach((name, value) -> {
      if (!ATTRIBUTES.contains(name)) {
        diagnostics.error(AnnotationSupport.location(file, value), "Unsupported mapping attribute: " + name);
      }
    });
    List<String> value = readStrings(file, attributes.get("value"), "value", diagnostics);
    List<String> path = readStrings(file, attributes.get("path"), "path", diagnostics);
    if (!value.isEmpty() && !path.isEmpty() && !value.equals(path)) {
      diagnostics.error(AnnotationSupport.location(file, annotation), "Conflicting mapping value/path aliases");
    }
    List<String> paths = path.isEmpty() ? value : path;
    if (paths.isEmpty()) {
      paths = List.of("");
    }
    for (String item : paths) {
      if (item.contains("${") || item.contains("#{")) {
        diagnostics.error(AnnotationSupport.location(file, annotation), "Runtime-dependent mapping path is unsupported: " + item);
      }
    }
    for (String condition : List.of("params", "headers", "version")) {
      if (attributes.containsKey(condition)
          && !readStrings(file, attributes.get(condition), condition, diagnostics).isEmpty()) {
        diagnostics.error(AnnotationSupport.location(file, attributes.get(condition)),
            "Unsupported mapping condition: " + condition);
      }
    }
    Set<String> methods = new LinkedHashSet<>();
    if (SHORTCUTS.containsKey(annotationName)) {
      methods.add(SHORTCUTS.get(annotationName));
    }
    if (attributes.containsKey("method")) {
      Expression expression = attributes.get("method");
      List<Expression> values = expression instanceof ArrayInitializerExpr array
          ? List.copyOf(array.getValues()) : List.of(expression);
      for (Expression item : values) {
        Optional<String> method = requestMethod(item);
        if (method.isEmpty() || !METHODS.contains(method.orElseThrow())) {
          diagnostics.error(AnnotationSupport.location(file, item), "Unsupported HTTP method expression: " + item);
        } else {
          methods.add(method.orElseThrow());
        }
      }
    }
    List<String> consumes = readStrings(file, attributes.get("consumes"), "consumes", diagnostics);
    List<String> produces = readStrings(file, attributes.get("produces"), "produces", diagnostics);
    return new Mapping(paths, Set.copyOf(methods), consumes, produces, !consumes.isEmpty(), !produces.isEmpty());
  }

  private Optional<String> requestMethod(Expression item) {
    try {
      if (item.isFieldAccessExpr()) {
        var field = item.asFieldAccessExpr().resolve();
        return field.getType().describe().equals(WEB + "RequestMethod")
            ? Optional.of(field.getName()) : Optional.empty();
      }
      if (item.isNameExpr()) {
        var name = item.asNameExpr().resolve();
        return name.getType().describe().equals(WEB + "RequestMethod")
            ? Optional.of(name.getName()) : Optional.empty();
      }
    } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
      return Optional.empty();
    }
    return Optional.empty();
  }

  private List<String> readStrings(Path file, Expression expression, String attribute, Diagnostics diagnostics) {
    if (expression == null) {
      return List.of();
    }
    Optional<List<String>> strings = AnnotationSupport.strings(expression);
    if (strings.isEmpty()) {
      diagnostics.error(AnnotationSupport.location(file, expression),
          "Unsupported non-literal mapping " + attribute + ": " + expression);
      return List.of();
    }
    return strings.orElseThrow();
  }

  private Mapping emptyMapping() {
    return new Mapping(List.of(""), Set.of(), List.of(), List.of(), false, false);
  }

  private void addMappings(Path file, TypeDeclaration<?> controller, MethodDeclaration handler,
      Mapping base, Mapping method, Diagnostics diagnostics, List<DiscoveredEndpoint> result,
      Map<String, DiscoveredEndpoint> identities) {
    Set<String> methods = new LinkedHashSet<>(base.methods());
    methods.addAll(method.methods());
    if (methods.isEmpty()) {
      diagnostics.error(AnnotationSupport.location(file, handler), "Unconstrained HTTP method mapping is unsupported");
      return;
    }
    List<String> consumes = method.hasConsumes() ? method.consumes() : base.consumes();
    List<String> produces = method.hasProduces() ? method.produces() : base.produces();
    for (String basePath : base.paths()) {
      for (String methodPath : method.paths()) {
        String path;
        try {
          PathPatternParser parser = PathPatternParser.defaultInstance;
          path = parser.parse(withLeadingSlash(basePath))
              .combine(parser.parse(withLeadingSlash(methodPath))).getPatternString();
          if (path.isEmpty()) {
            path = "/";
          }
        } catch (IllegalArgumentException exception) {
          diagnostics.error(AnnotationSupport.location(file, handler), "Unsupported path combination: " + exception.getMessage());
          continue;
        }
        for (String httpMethod : methods.stream().sorted().toList()) {
          DiscoveredEndpoint endpoint = new DiscoveredEndpoint(httpMethod, path, consumes, produces, file, controller, handler);
          String identity = httpMethod + " " + path;
          DiscoveredEndpoint previous = identities.putIfAbsent(identity, endpoint);
          if (previous != null && previous.handler() != handler) {
            diagnostics.error(AnnotationSupport.location(file, handler),
                "Multiple handlers for " + identity + " cannot be represented safely");
          } else if (previous == null) {
            result.add(endpoint);
          }
        }
      }
    }
  }

  private String withLeadingSlash(String path) {
    return path.isEmpty() || path.startsWith("/") ? path : "/" + path;
  }
}
