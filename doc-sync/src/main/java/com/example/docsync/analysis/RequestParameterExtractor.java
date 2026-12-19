package com.example.docsync.analysis;

import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.KnownValue;
import com.example.docsync.model.RequestParameter;
import com.example.docsync.model.SourceLocation;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class RequestParameterExtractor {

  private static final String WEB = "org.springframework.web.bind.annotation.";
  private static final Map<String, RequestParameter.Location> LOCATIONS = Map.of(
      WEB + "RequestParam", RequestParameter.Location.REQUEST_PARAMETER,
      WEB + "PathVariable", RequestParameter.Location.PATH,
      WEB + "RequestHeader", RequestParameter.Location.HEADER,
      WEB + "RequestBody", RequestParameter.Location.BODY);
  private static final Set<String> SIMPLE_TYPES = Set.of(
      "java.lang.String", "java.lang.Boolean", "java.lang.Byte", "java.lang.Short",
      "java.lang.Integer", "java.lang.Long", "java.lang.Float", "java.lang.Double",
      "java.lang.Character", "java.math.BigDecimal", "java.math.BigInteger",
      "java.util.UUID", "java.net.URI", "java.net.URL");

  private final SourceAnalyzer analyzer = new SourceAnalyzer();

  public List<RequestParameter> extract(DiscoveredEndpoint endpoint, Diagnostics diagnostics) {
    List<RequestParameter> parameters = new ArrayList<>();
    for (Parameter parameter : endpoint.handler().getParameters()) {
      extractParameter(endpoint.source(), parameter, diagnostics).ifPresent(parameters::add);
    }
    return diagnostics.hasErrors() ? List.of() : List.copyOf(parameters);
  }

  private Optional<RequestParameter> extractParameter(Path file, Parameter parameter, Diagnostics diagnostics) {
    AnnotationExpr binding = null;
    RequestParameter.Location location = null;
    for (AnnotationExpr annotation : parameter.getAnnotations()) {
      Optional<String> name = AnnotationSupport.qualifiedName(annotation, file, diagnostics);
      if (name.isEmpty()) {
        continue;
      }
      RequestParameter.Location candidate = LOCATIONS.get(name.orElseThrow());
      if (candidate == null) {
        diagnostics.error(AnnotationSupport.location(file, annotation),
            "Unsupported handler parameter annotation: " + name.orElseThrow());
      } else if (binding != null) {
        diagnostics.error(AnnotationSupport.location(file, annotation), "Multiple parameter binding annotations are unsupported");
      } else {
        binding = annotation;
        location = candidate;
      }
    }

    KnownValue<String> type = analyzer.resolveType(parameter.getType(), file, diagnostics);
    boolean optional = type.value().map(value -> value.startsWith("java.util.Optional<"))
        .orElseGet(() -> hasExplicitOptionalType(parameter.getType()));
    if (binding == null) {
      if (!isSimple(parameter.getType())) {
        diagnostics.error(AnnotationSupport.location(file, parameter),
            "Unsupported unannotated handler parameter: " + parameter.getNameAsString());
        return Optional.empty();
      }
      location = RequestParameter.Location.REQUEST_PARAMETER;
    }
    SourceLocation source = AnnotationSupport.location(file, parameter);
    Map<String, Expression> attributes = binding == null ? Map.of()
        : AnnotationSupport.attributes(binding, file, diagnostics);
    Set<String> allowed = location == RequestParameter.Location.BODY
        ? Set.of("required")
        : location == RequestParameter.Location.PATH
            ? Set.of("value", "name", "required")
            : Set.of("value", "name", "required", "defaultValue");
    attributes.forEach((key, value) -> {
      if (!allowed.contains(key)) {
        diagnostics.error(AnnotationSupport.location(file, value), "Unsupported parameter attribute: " + key);
      }
    });

    KnownValue<String> name;
    RequestParameter.NameOrigin nameOrigin;
    boolean unnamedMap = false;
    if (location == RequestParameter.Location.BODY) {
      name = KnownValue.notApplicable();
      nameOrigin = RequestParameter.NameOrigin.NOT_APPLICABLE;
    } else {
      Optional<String> value = attributeString(attributes.get("value"), file, diagnostics);
      Optional<String> named = attributeString(attributes.get("name"), file, diagnostics);
      if (value.isPresent() && named.isPresent() && !value.orElseThrow().isEmpty()
          && !named.orElseThrow().isEmpty() && !value.orElseThrow().equals(named.orElseThrow())) {
        diagnostics.error(source, "Conflicting parameter value/name aliases");
      }
      boolean unresolvedName = attributes.containsKey("value") && value.isEmpty()
          || attributes.containsKey("name") && named.isEmpty();
      String explicit = named.filter(item -> !item.isEmpty()).orElseGet(() -> value.orElse(""));
      if (unresolvedName) {
        name = KnownValue.unknown();
        nameOrigin = RequestParameter.NameOrigin.UNKNOWN;
      } else if (!explicit.isEmpty()) {
        name = KnownValue.known(explicit);
        nameOrigin = RequestParameter.NameOrigin.EXPLICIT;
      } else if ((location == RequestParameter.Location.REQUEST_PARAMETER
          || location == RequestParameter.Location.HEADER || location == RequestParameter.Location.PATH)
          && isMap(type, location == RequestParameter.Location.HEADER)) {
        name = KnownValue.notApplicable();
        nameOrigin = RequestParameter.NameOrigin.NOT_APPLICABLE;
        unnamedMap = true;
      } else {
        name = KnownValue.known(parameter.getNameAsString());
        nameOrigin = RequestParameter.NameOrigin.SOURCE;
        diagnostics.warning(source, "Parameter name is source-derived; runtime parameter-name metadata is not verified");
      }
    }

    if (unnamedMap && attributes.containsKey("defaultValue")) {
      diagnostics.warning(source, "A default value is not applied to an unnamed parameter map");
    }
    KnownValue<String> defaultValue = location == RequestParameter.Location.BODY
        || location == RequestParameter.Location.PATH || unnamedMap ? KnownValue.notApplicable()
        : readDefault(attributes.get("defaultValue"), file, diagnostics);
    if (location == RequestParameter.Location.HEADER && isMap(type, true) && !unnamedMap) {
      diagnostics.error(source, "Named header maps are unsupported");
    }
    if (optional && type.value().map(value -> value.startsWith("java.util.Optional<java.util.Map<")
        || value.startsWith("java.util.Optional<org.springframework.util.MultiValueMap<")).orElse(false)) {
      diagnostics.error(source, "Optional map parameter binding is unsupported");
    }
    KnownValue<Boolean> required = required(attributes.get("required"), defaultValue,
        optional, binding == null || unnamedMap, parameter.getType(), source, diagnostics);
    if (type.state() == KnownValue.State.UNKNOWN && required.equals(KnownValue.known(true))) {
      diagnostics.warning(source, "Requiredness may depend on the unresolved parameter type");
      required = KnownValue.unknown();
    }
    return Optional.of(new RequestParameter(location, name, nameOrigin, type, required, defaultValue, source));
  }

  private Optional<String> attributeString(Expression expression, Path file, Diagnostics diagnostics) {
    if (expression == null) {
      return Optional.empty();
    }
    Optional<String> value = AnnotationSupport.string(expression);
    if (value.isEmpty() || value.orElseThrow().contains("${") || value.orElseThrow().contains("#{")) {
      diagnostics.warning(AnnotationSupport.location(file, expression), "Cannot determine parameter name: " + expression);
      return Optional.empty();
    }
    return value;
  }

  private KnownValue<String> readDefault(Expression expression, Path file, Diagnostics diagnostics) {
    if (expression == null) {
      return KnownValue.absent();
    }
    Optional<String> value = AnnotationSupport.string(expression);
    if (value.isEmpty() || value.orElseThrow().contains("${") || value.orElseThrow().contains("#{")) {
      diagnostics.warning(AnnotationSupport.location(file, expression), "Cannot determine parameter default: " + expression);
      return KnownValue.unknown();
    }
    return KnownValue.known(value.orElseThrow());
  }

  private KnownValue<Boolean> required(Expression expression, KnownValue<String> defaultValue,
      boolean optional, boolean implicitOrMap, Type parameterType, SourceLocation source, Diagnostics diagnostics) {
    if (optional || defaultValue.state() == KnownValue.State.KNOWN) {
      return KnownValue.known(false);
    }
    if (defaultValue.state() == KnownValue.State.UNKNOWN) {
      if (expression != null && AnnotationSupport.bool(expression).filter(value -> !value).isPresent()
          && !parameterType.isPrimitiveType()) {
        return KnownValue.known(false);
      }
      diagnostics.warning(source,
          "Requiredness depends on an unknown parameter default");
      return KnownValue.unknown();
    }
    if (expression == null) {
      if (implicitOrMap && parameterType.isPrimitiveType()
          && !parameterType.asPrimitiveType().getType().name().equals("BOOLEAN")) {
        diagnostics.warning(source, "An absent primitive parameter cannot be bound to null");
        return KnownValue.known(true);
      }
      return KnownValue.known(!implicitOrMap);
    }
    Optional<Boolean> value = AnnotationSupport.bool(expression);
    if (value.isEmpty()) {
      diagnostics.warning(AnnotationSupport.location(source.file(), expression),
          "Cannot determine parameter requiredness: " + expression);
      return KnownValue.unknown();
    }
    if (!value.orElseThrow() && parameterType.isPrimitiveType()
        && !parameterType.asPrimitiveType().getType().name().equals("BOOLEAN")) {
      diagnostics.warning(source, "An absent primitive parameter cannot be bound to null");
      return KnownValue.known(true);
    }
    return KnownValue.known(value.orElseThrow());
  }

  private boolean isMap(KnownValue<String> type, boolean header) {
    return type.value().map(value -> value.startsWith("java.util.Map<")
        || value.equals("java.util.Map") || value.startsWith("org.springframework.util.MultiValueMap<")
        || value.equals("org.springframework.util.MultiValueMap")
        || header && value.equals("org.springframework.http.HttpHeaders")).orElse(false);
  }

  private boolean hasExplicitOptionalType(Type type) {
    if (!type.isClassOrInterfaceType()) {
      return false;
    }
    String name = type.asClassOrInterfaceType().getNameWithScope();
    if (name.equals("java.util.Optional")) {
      return true;
    }
    return name.equals("Optional") && type.findCompilationUnit().stream()
        .flatMap(unit -> unit.getImports().stream())
        .anyMatch(item -> !item.isAsterisk() && !item.isStatic()
            && item.getNameAsString().equals("java.util.Optional"));
  }

  private boolean isSimple(Type type) {
    if (type.isArrayType()) {
      return isSimple(type.asArrayType().getComponentType());
    }
    if (type.isPrimitiveType()) {
      return true;
    }
    try {
      var resolved = type.resolve();
      if (type.isClassOrInterfaceType() && resolved.describe().startsWith("java.util.Optional<")) {
        return type.asClassOrInterfaceType().getTypeArguments()
            .filter(arguments -> arguments.size() == 1)
            .map(arguments -> isSimple(arguments.get(0))).orElse(false);
      }
      return SIMPLE_TYPES.contains(resolved.describe())
          || resolved.isReferenceType() && resolved.asReferenceType().getTypeDeclaration()
              .map(declaration -> declaration.isEnum()).orElse(false);
    } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
      return false;
    }
  }
}
