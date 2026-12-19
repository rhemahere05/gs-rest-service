package com.example.docsync;

import com.example.docsync.diagnostic.Diagnostic;
import com.example.docsync.model.SourceLocation;
import com.example.docsync.sync.DocumentationResult;
import com.example.docsync.sync.DocumentationSynchronizer;
import com.example.docsync.sync.DocumentationValidator;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

public final class DocSync implements Runnable {
  private final Object session;

  public DocSync(Object session) {
    this.session = Objects.requireNonNull(session, "session");
  }

  @Override
  public void run() {
    Object project = Objects.requireNonNull(invoke(session, "getCurrentProject"), "Maven project");
    Object active = invoke(project, "getActiveProfiles");
    if (!(active instanceof List<?> profiles)) {
      throw new IllegalStateException("Cannot obtain active Maven profiles");
    }
    boolean generate = profiles.stream().anyMatch(profile -> "doc-generate".equals(invoke(profile, "getId")));
    boolean check = profiles.stream().anyMatch(profile -> "doc-check".equals(invoke(profile, "getId")));
    if (generate == check) {
      throw new IllegalArgumentException("Activate exactly one of doc-generate and doc-check");
    }
    Object base = invoke(project, "getBasedir");
    if (!(base instanceof File basedir)) {
      throw new IllegalStateException("Cannot obtain Maven project directory");
    }
    Path root = basedir.toPath().toAbsolutePath().normalize().getParent();
    if (root == null) {
      throw new IllegalArgumentException("Maven project directory must have a repository parent");
    }
    DocumentationResult result = generate
        ? new DocumentationSynchronizer().generate(root)
        : new DocumentationValidator().validate(root);
    for (Diagnostic diagnostic : result.diagnostics()) {
      SourceLocation location = diagnostic.location();
      String position = location.line() == 0 ? "" : ":" + location.line() + ":" + location.column();
      System.err.println(diagnostic.severity() + " " + location.file() + position + ": " + diagnostic.message());
    }
    if (!result.successful()) {
      throw new IllegalStateException("Documentation " + (generate ? "generation" : "validation") + " failed");
    }
    System.out.println("Documentation " + (generate ? "generated" : "validated") + ": "
        + root.resolve("docs").resolve("api.md"));
  }

  private static Object invoke(Object target, String method) {
    // Maven's session lives in the plugin class loader, not the tool's class loader.
    try {
      return target.getClass().getMethod(method).invoke(target);
    } catch (ReflectiveOperationException exception) {
      throw new IllegalStateException("Cannot read Maven context: " + method, exception);
    }
  }
}
