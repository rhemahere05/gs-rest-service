package com.example.docsync.sync;

import com.example.docsync.render.MarkdownRenderer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

final class ManagedReference {

  @FunctionalInterface
  interface AtomicMove {
    void move(Path temporary, Path target) throws IOException;
  }

  private static final byte[] MARKER = MarkdownRenderer.GENERATED_MARKER.getBytes(StandardCharsets.UTF_8);
  private final Path root;
  private final Path directory;
  private final Path target;
  private final AtomicMove move;

  ManagedReference(Path root, AtomicMove move) throws IOException {
    for (Path part : root) {
      if (part.toString().equals("..")) {
        throw new IOException("Repository root must not contain parent traversal: " + root);
      }
    }
    this.root = root.toAbsolutePath().normalize();
    this.directory = this.root.resolve("docs");
    this.target = directory.resolve("api.md");
    this.move = move;
  }

  static void atomicMove(Path temporary, Path target) throws IOException {
    Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
  }

  Optional<byte[]> read() throws IOException {
    checkAncestors(root);
    BasicFileAttributes directoryAttributes = attributes(directory);
    if (directoryAttributes == null) {
      return Optional.empty();
    }
    requireDirectory(directory, directoryAttributes);
    BasicFileAttributes targetAttributes = attributes(target);
    if (targetAttributes == null) {
      return Optional.empty();
    }
    if (targetAttributes.isSymbolicLink() || targetAttributes.isOther() || !targetAttributes.isRegularFile()) {
      throw new IOException("Unsafe managed reference (link, reparse point, or non-regular file): " + target);
    }
    try (InputStream input = Channels.newInputStream(
        Files.newByteChannel(target, Set.of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)))) {
      return Optional.of(input.readAllBytes());
    }
  }

  void write(byte[] content) throws IOException {
    checkAncestors(root);
    if (attributes(directory) == null) {
      try {
        Files.createDirectory(directory);
      } catch (FileAlreadyExistsException exception) {
        // Check the newly appeared entry below before using it.
      }
    }
    Optional<byte[]> original = read();
    if (original.isPresent() && !hasMarker(original.orElseThrow())) {
      throw new IOException("Refusing to overwrite unmarked managed reference: " + target);
    }
    if (original.isPresent() && Arrays.equals(original.orElseThrow(), content)) {
      return;
    }
    Path temporary = Files.createTempFile(directory, ".api-md-", ".tmp");
    boolean moved = false;
    try {
      Files.write(temporary, content, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING,
          LinkOption.NOFOLLOW_LINKS);
      BasicFileAttributes temporaryAttributes = attributes(temporary);
      if (temporaryAttributes == null || temporaryAttributes.isSymbolicLink()
          || temporaryAttributes.isOther() || !temporaryAttributes.isRegularFile()) {
        throw new IOException("Unsafe temporary documentation file: " + temporary);
      }
      Optional<byte[]> current = read();
      if (!sameBytes(original, current)) {
        throw new IOException("Managed reference changed during generation; retry: " + target);
      }
      try {
        move.move(temporary, target);
        moved = true;
      } catch (AtomicMoveNotSupportedException exception) {
        throw new IOException("Atomic replacement is not supported for " + target
            + "; previous documentation was not replaced", exception);
      }
    } finally {
      if (!moved) {
        Files.deleteIfExists(temporary);
      }
    }
  }

  static boolean hasMarker(byte[] content) {
    return content.length >= MARKER.length && Arrays.equals(MARKER, Arrays.copyOf(content, MARKER.length));
  }

  private static boolean sameBytes(Optional<byte[]> first, Optional<byte[]> second) {
    return first.isEmpty() ? second.isEmpty()
        : second.isPresent() && Arrays.equals(first.orElseThrow(), second.orElseThrow());
  }

  private static void checkAncestors(Path path) throws IOException {
    Path current = path.getRoot();
    if (current == null) {
      throw new IOException("Repository root must be absolute: " + path);
    }
    requireDirectory(current, Files.readAttributes(current, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS));
    for (Path part : path) {
      current = current.resolve(part);
      BasicFileAttributes attributes = attributes(current);
      if (attributes == null) {
        throw new IOException("Repository directory does not exist: " + current);
      }
      requireDirectory(current, attributes);
    }
  }

  private static void requireDirectory(Path path, BasicFileAttributes attributes) throws IOException {
    if (attributes.isSymbolicLink() || attributes.isOther() || !attributes.isDirectory()) {
      throw new IOException("Unsafe managed path (link, reparse point, or non-directory): " + path);
    }
  }

  private static BasicFileAttributes attributes(Path path) throws IOException {
    try {
      return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    } catch (NoSuchFileException exception) {
      return null;
    }
  }
}
