package com.example.docsync.analysis;

import com.example.docsync.diagnostic.Diagnostics;
import com.example.docsync.model.SourceLocation;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.resolution.declarations.ResolvedValueDeclaration;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.HashSet;
import java.util.Set;
import org.springframework.http.MediaType;

final class AnnotationSupport {

  private AnnotationSupport() {
  }

  static SourceLocation location(Path file, Node node) {
    return node.getBegin().map(position -> new SourceLocation(file, position.line, position.column))
        .orElseGet(() -> SourceLocation.file(file));
  }

  static Optional<String> qualifiedName(AnnotationExpr annotation, Path file, Diagnostics diagnostics) {
    try {
      return Optional.of(annotation.resolve().getQualifiedName());
    } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
      diagnostics.error(location(file, annotation),
          "Cannot resolve annotation " + annotation.getNameAsString() + ": " + exception.getMessage());
      return Optional.empty();
    }
  }

  static Map<String, Expression> attributes(AnnotationExpr annotation, Path file, Diagnostics diagnostics) {
    Map<String, Expression> result = new LinkedHashMap<>();
    if (annotation instanceof SingleMemberAnnotationExpr single) {
      result.put("value", single.getMemberValue());
    } else if (annotation instanceof NormalAnnotationExpr normal) {
      normal.getPairs().forEach(pair -> {
        if (result.putIfAbsent(pair.getNameAsString(), pair.getValue()) != null) {
          diagnostics.error(location(file, pair), "Duplicate annotation attribute: " + pair.getNameAsString());
        }
      });
    }
    return result;
  }

  static Optional<List<String>> strings(Expression expression) {
    if (expression instanceof ArrayInitializerExpr array) {
      List<String> values = new ArrayList<>();
      for (Expression item : array.getValues()) {
        Optional<String> value = string(item);
        if (value.isEmpty()) {
          return Optional.empty();
        }
        values.add(value.orElseThrow());
      }
      return Optional.of(List.copyOf(values));
    }
    return string(expression).map(List::of);
  }

  static Optional<String> string(Expression expression) {
    return string(expression, new HashSet<>());
  }

  private static Optional<String> string(Expression expression, Set<Node> visited) {
    if (expression.isStringLiteralExpr()) {
      return Optional.of(expression.asStringLiteralExpr().asString());
    }
    if (expression.isTextBlockLiteralExpr()) {
      return Optional.of(expression.asTextBlockLiteralExpr().asString());
    }
    if (expression.isEnclosedExpr()) {
      return string(expression.asEnclosedExpr().getInner(), visited);
    }
    if (expression.isBinaryExpr()
        && expression.asBinaryExpr().getOperator() == com.github.javaparser.ast.expr.BinaryExpr.Operator.PLUS) {
      Optional<String> left = string(expression.asBinaryExpr().getLeft(), new HashSet<>(visited));
      Optional<String> right = string(expression.asBinaryExpr().getRight(), new HashSet<>(visited));
      return left.isPresent() && right.isPresent()
          ? Optional.of(left.orElseThrow() + right.orElseThrow()) : Optional.empty();
    }
    Optional<ResolvedValueDeclaration> resolved = resolveValue(expression);
    if (resolved.isPresent()) {
      ResolvedValueDeclaration declaration = resolved.orElseThrow();
      if (declaration.isField()
          && declaration.asField().declaringType().getQualifiedName().equals("org.springframework.http.MediaType")) {
        return springMediaConstant(declaration.getName());
      }
      return initializer(declaration, visited).flatMap(initializer -> string(initializer, visited));
    }
    return Optional.empty();
  }

  static Optional<Boolean> bool(Expression expression) {
    return bool(expression, new HashSet<>());
  }

  private static Optional<Boolean> bool(Expression expression, Set<Node> visited) {
    if (expression.isBooleanLiteralExpr()) {
      return Optional.of(expression.asBooleanLiteralExpr().getValue());
    }
    if (expression.isEnclosedExpr()) {
      return bool(expression.asEnclosedExpr().getInner(), visited);
    }
    return resolveValue(expression).flatMap(declaration -> initializer(declaration, visited))
        .flatMap(initializer -> bool(initializer, visited));
  }

  private static Optional<ResolvedValueDeclaration> resolveValue(Expression expression) {
    try {
      if (expression.isNameExpr()) {
        return Optional.of(expression.asNameExpr().resolve());
      }
      if (expression.isFieldAccessExpr()) {
        return Optional.of(expression.asFieldAccessExpr().resolve());
      }
    } catch (UnsolvedSymbolException | UnsupportedOperationException exception) {
      return Optional.empty();
    }
    return Optional.empty();
  }

  private static Optional<Expression> initializer(ResolvedValueDeclaration declaration, Set<Node> visited) {
    Optional<Node> ast = declaration.toAst();
    if (ast.isEmpty()) {
      return Optional.empty();
    }
    Node node = ast.orElseThrow();
    Optional<VariableDeclarator> variable = Optional.empty();
    if (node instanceof FieldDeclaration field && field.isFinal()) {
      variable = field.getVariables().stream()
          .filter(item -> item.getNameAsString().equals(declaration.getName())).findFirst();
    } else if (node instanceof VariableDeclarationExpr local && local.isFinal()) {
      variable = local.getVariables().stream()
          .filter(item -> item.getNameAsString().equals(declaration.getName())).findFirst();
    } else if (node instanceof VariableDeclarator item) {
      Node parent = item.getParentNode().orElse(null);
      if (parent instanceof FieldDeclaration field && field.isFinal()
          || parent instanceof VariableDeclarationExpr local && local.isFinal()) {
        variable = Optional.of(item);
      }
    }
    return variable.filter(visited::add).flatMap(VariableDeclarator::getInitializer);
  }

  private static Optional<String> springMediaConstant(String name) {
    return switch (name) {
      case "APPLICATION_JSON_VALUE" -> Optional.of(MediaType.APPLICATION_JSON_VALUE);
      case "APPLICATION_XML_VALUE" -> Optional.of(MediaType.APPLICATION_XML_VALUE);
      case "TEXT_PLAIN_VALUE" -> Optional.of(MediaType.TEXT_PLAIN_VALUE);
      case "TEXT_EVENT_STREAM_VALUE" -> Optional.of(MediaType.TEXT_EVENT_STREAM_VALUE);
      case "APPLICATION_FORM_URLENCODED_VALUE" -> Optional.of(MediaType.APPLICATION_FORM_URLENCODED_VALUE);
      case "MULTIPART_FORM_DATA_VALUE" -> Optional.of(MediaType.MULTIPART_FORM_DATA_VALUE);
      case "APPLICATION_OCTET_STREAM_VALUE" -> Optional.of(MediaType.APPLICATION_OCTET_STREAM_VALUE);
      default -> Optional.empty();
    };
  }
}
