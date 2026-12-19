package com.example.docsync.analysis;

import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.KnownValue;
import com.example.docsync.model.ResponseDetails;
import com.example.docsync.model.ResponseField;
import com.example.docsync.model.SourceLocation;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.types.ResolvedType;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;

public final class ResponseExtractor {

  private static final String RESPONSE_STATUS = "org.springframework.web.bind.annotation.ResponseStatus";
  private static final String RESPONSE_ENTITY = "org.springframework.http.ResponseEntity";
  private static final Set<String> DYNAMIC_STATUS_TYPES = Set.of(
      RESPONSE_ENTITY, "org.springframework.http.HttpEntity",
      "org.springframework.http.ProblemDetail", "org.springframework.web.ErrorResponse");
  private final SourceAnalyzer analyzer = new SourceAnalyzer();

  public ResponseDetails extract(DiscoveredEndpoint endpoint, List<ParsedSource> sources, Diagnostics diagnostics) {
    Path file = endpoint.source();
    Type declaredType = endpoint.handler().getType();
    SourceLocation location = AnnotationSupport.location(file, endpoint.handler());
    KnownValue<String> type = analyzer.resolveType(declaredType, file, diagnostics);
    boolean wrapper = type.value().map(value -> value.startsWith(RESPONSE_ENTITY + "<")
        || value.equals(RESPONSE_ENTITY)).orElse(false);
    boolean unknownGenericBehavior = type.value().map(value -> value.contains("<")
        && !value.startsWith("java.util.List<") && !value.startsWith("java.util.Set<")
        && !value.startsWith("java.util.Collection<") && !value.startsWith("java.util.Map<")).orElse(false);
    KnownValue<Integer> status;
    if (wrapper || type.state() == KnownValue.State.UNKNOWN || unknownGenericBehavior
        || dynamicStatus(declaredType)) {
      status = unknownStatus(location, diagnostics);
    } else {
      status = status(endpoint, diagnostics);
    }

    Type bodyType = declaredType;
    if (wrapper) {
      Optional<Type> argument = declaredType.isClassOrInterfaceType()
          ? declaredType.asClassOrInterfaceType().getTypeArguments()
              .filter(arguments -> arguments.size() == 1).map(arguments -> arguments.get(0))
          : Optional.empty();
      if (argument.isEmpty()) {
        diagnostics.warning(location, "Cannot determine ResponseEntity body type");
        return new ResponseDetails(status, media(endpoint, diagnostics), type,
            KnownValue.unknown(), KnownValue.unknown());
      }
      bodyType = argument.orElseThrow();
    }

    if (hasErrorReason(endpoint, diagnostics)) {
      return new ResponseDetails(status, media(endpoint, diagnostics), type,
          KnownValue.unknown(), KnownValue.unknown());
    }
    if (bodyType.isVoidType() || bodyType.asString().equals("Void")
        || bodyType.asString().equals("java.lang.Void")) {
      return new ResponseDetails(status, endpoint.produces().isEmpty()
          ? KnownValue.notApplicable() : KnownValue.known(endpoint.produces()),
          type, KnownValue.notApplicable(), KnownValue.notApplicable());
    }
    KnownValue<List<ResponseField>> fields = fields(bodyType, file, sources, diagnostics);
    diagnostics.warning(location, "Serialized response properties cannot be established from source alone");
    return new ResponseDetails(status, media(endpoint, diagnostics), type, fields, KnownValue.unknown());
  }

  private boolean dynamicStatus(Type declaredType) {
    if (declaredType.isVoidType() || declaredType.isPrimitiveType() || declaredType.isArrayType()) {
      return false;
    }
    try {
      ResolvedType resolved = declaredType.resolve();
      if (!resolved.isReferenceType()) {
        return true;
      }
      var reference = resolved.asReferenceType();
      String name = reference.getQualifiedName();
      if (name.equals("java.lang.Object") || DYNAMIC_STATUS_TYPES.contains(name)) {
        return true;
      }
      return reference.getAllAncestors().stream()
          .anyMatch(ancestor -> DYNAMIC_STATUS_TYPES.contains(ancestor.getQualifiedName()));
    } catch (UnsolvedSymbolException | UnsupportedOperationException | IllegalStateException exception) {
      return true;
    }
  }

  private KnownValue<Integer> unknownStatus(SourceLocation location, Diagnostics diagnostics) {
    diagnostics.warning(location, "Response status may depend on a runtime or unresolved response type");
    return KnownValue.unknown();
  }

  private KnownValue<List<String>> media(DiscoveredEndpoint endpoint, Diagnostics diagnostics) {
    if (!endpoint.produces().isEmpty()) {
      return KnownValue.known(endpoint.produces());
    }
    diagnostics.warning(AnnotationSupport.location(endpoint.source(), endpoint.handler()),
        "Response media type is not declared and may depend on runtime negotiation");
    return KnownValue.unknown();
  }

  private KnownValue<Integer> status(DiscoveredEndpoint endpoint, Diagnostics diagnostics) {
    AnnotationExpr found = responseStatus(endpoint, diagnostics);
    if (found == null) {
      return KnownValue.known(200);
    }
    Map<String, Expression> attributes = AnnotationSupport.attributes(found, endpoint.source(), diagnostics);
    Expression value = attributes.get("value");
    Expression code = attributes.get("code");
    Optional<Integer> fromValue = value == null ? Optional.empty() : statusValue(value);
    Optional<Integer> fromCode = code == null ? Optional.empty() : statusValue(code);
    if (value != null && fromValue.isEmpty() || code != null && fromCode.isEmpty()
        || fromValue.isPresent() && fromCode.isPresent() && !fromValue.equals(fromCode)) {
      diagnostics.warning(AnnotationSupport.location(endpoint.source(), found), "Cannot determine response status");
      return KnownValue.unknown();
    }
    return KnownValue.known(fromCode.orElseGet(() -> fromValue.orElse(HttpStatus.INTERNAL_SERVER_ERROR.value())));
  }

  private AnnotationExpr responseStatus(DiscoveredEndpoint endpoint, Diagnostics diagnostics) {
    AnnotationExpr found = null;
    for (AnnotationExpr annotation : endpoint.controller().getAnnotations()) {
      if (AnnotationSupport.qualifiedName(annotation, endpoint.source(), diagnostics)
          .filter(RESPONSE_STATUS::equals).isPresent()) {
        found = annotation;
      }
    }
    for (AnnotationExpr annotation : endpoint.handler().getAnnotations()) {
      if (AnnotationSupport.qualifiedName(annotation, endpoint.source(), diagnostics)
          .filter(RESPONSE_STATUS::equals).isPresent()) {
        found = annotation;
      }
    }
    return found;
  }

  private boolean hasErrorReason(DiscoveredEndpoint endpoint, Diagnostics diagnostics) {
    AnnotationExpr found = responseStatus(endpoint, diagnostics);
    if (found == null) {
      return false;
    }
    Map<String, Expression> attributes = AnnotationSupport.attributes(found, endpoint.source(), diagnostics);
    if (attributes.containsKey("reason")) {
      Optional<String> reason = AnnotationSupport.string(attributes.get("reason"));
      if (reason.isEmpty() || !reason.orElseThrow().isEmpty()) {
        diagnostics.warning(AnnotationSupport.location(endpoint.source(), found),
            "ResponseStatus reason may cause an error response instead of the declared body");
        return true;
      }
    }
    return false;
  }

  private Optional<Integer> statusValue(Expression expression) {
    try {
      String name;
      String type;
      if (expression.isFieldAccessExpr()) {
        var value = expression.asFieldAccessExpr().resolve();
        name = value.getName();
        type = value.getType().describe();
      } else if (expression.isNameExpr()) {
        var value = expression.asNameExpr().resolve();
        name = value.getName();
        type = value.getType().describe();
      } else {
        return Optional.empty();
      }
      if (!type.equals("org.springframework.http.HttpStatus")) {
        return Optional.empty();
      }
      return Optional.of(HttpStatus.valueOf(name).value());
    } catch (UnsolvedSymbolException | UnsupportedOperationException | IllegalArgumentException exception) {
      return Optional.empty();
    }
  }

  private KnownValue<List<ResponseField>> fields(Type bodyType, Path handlerFile,
      List<ParsedSource> sources, Diagnostics diagnostics) {
    KnownValue<String> resolved = analyzer.resolveType(bodyType, handlerFile, diagnostics);
    if (resolved.state() != KnownValue.State.KNOWN) {
      return KnownValue.unknown();
    }
    String qualifiedType = resolved.value().orElseThrow();
    if (bodyType.isPrimitiveType() || qualifiedType.startsWith("java.lang.")) {
      return KnownValue.notApplicable();
    }
    if (qualifiedType.contains("<") || bodyType.isArrayType()) {
      diagnostics.warning(AnnotationSupport.location(handlerFile, bodyType),
          "Generic or array response schema is not determined");
      return KnownValue.unknown();
    }
    for (ParsedSource source : sources) {
      for (TypeDeclaration<?> declaration : source.compilationUnit().findAll(TypeDeclaration.class)) {
        Optional<String> candidate = qualifiedName(declaration);
        if (candidate.isPresent() && candidate.orElseThrow().equals(qualifiedType)) {
          if (declaration instanceof RecordDeclaration record) {
            List<ResponseField> result = new ArrayList<>();
            for (Parameter component : record.getParameters()) {
              result.add(new ResponseField(component.getNameAsString(),
                  analyzer.resolveType(component.getType(), source.path(), diagnostics),
                  AnnotationSupport.location(source.path(), component)));
            }
            return KnownValue.known(result);
          }
          if (declaration instanceof ClassOrInterfaceDeclaration type && !type.isInterface()) {
            if (!type.getExtendedTypes().isEmpty()) {
              diagnostics.warning(AnnotationSupport.location(source.path(), type),
                  "Inherited response fields are not determined");
              return KnownValue.unknown();
            }
            List<ResponseField> result = new ArrayList<>();
            for (FieldDeclaration field : type.getFields()) {
              if (!field.isStatic()) {
                for (VariableDeclarator variable : field.getVariables()) {
                  result.add(new ResponseField(variable.getNameAsString(),
                      analyzer.resolveType(variable.getType(), source.path(), diagnostics),
                      AnnotationSupport.location(source.path(), variable)));
                }
              }
            }
            return KnownValue.known(result);
          }
        }
      }
    }
    diagnostics.warning(AnnotationSupport.location(handlerFile, bodyType),
        "Response model fields are not available in analyzed source: " + qualifiedType);
    return KnownValue.unknown();
  }

  private Optional<String> qualifiedName(TypeDeclaration<?> declaration) {
    try {
      return Optional.of(declaration.resolve().getQualifiedName());
    } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
      return Optional.empty();
    }
  }
}
