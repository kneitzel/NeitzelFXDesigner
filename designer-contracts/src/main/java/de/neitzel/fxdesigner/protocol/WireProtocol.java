package de.neitzel.fxdesigner.protocol;

import java.util.*;

/** Draft wire 1.0 types. Product, metadata and preview versions are independent. */
public final class WireProtocol {
  private WireProtocol() {}

  public static final int MAX_TEXT = 4096,
      MAX_METADATA = 1024 * 1024,
      MAX_IMAGE = 16 * 1024 * 1024,
      MAX_FRAME = MAX_IMAGE + MAX_METADATA,
      MAX_DOCUMENTS = 128,
      MAX_PENDING = 128;

  public record Version(int major, int minor) {
    public Version {
      if (major < 0 || minor < 0) throw new IllegalArgumentException("Negative version");
    }
  }

  public sealed interface Message permits Hello, Welcome, Packet {}

  public record Hello(
      String session,
      long workerPid,
      String token,
      Version wire,
      Version metadata,
      Version preview,
      Set<String> capabilities,
      Set<String> required)
      implements Message {
    public Hello {
      Objects.requireNonNull(session);
      Objects.requireNonNull(token);
      Objects.requireNonNull(wire);
      Objects.requireNonNull(metadata);
      Objects.requireNonNull(preview);
      capabilities = Set.copyOf(capabilities);
      required = Set.copyOf(required);
    }

    @Override
    public String toString() {
      return "Hello[session=" + session + ", workerPid=" + workerPid + ", credentials=<redacted>]";
    }
  }

  public record Welcome(String session, Version wire, Set<Operation> operations)
      implements Message {
    public Welcome {
      Objects.requireNonNull(session);
      Objects.requireNonNull(wire);
      operations = Set.copyOf(operations);
    }
  }

  public enum Kind {
    REQUEST,
    RESULT,
    ERROR,
    CANCEL
  }

  public enum ErrorCode {
    INVALID_REQUEST,
    LOAD_FAILED,
    TIMEOUT,
    CANCELLED,
    INTERNAL_ERROR
  }

  public enum Operation {
    DISCOVER,
    RENDER,
    MEASURE,
    OCCURRENCES,
    INTERACTIVE,
    BINDINGS
  }

  public record Identity(
      String session,
      String request,
      String context,
      String snapshot,
      Map<String, Long> revisions,
      int width,
      int height) {
    public Identity {
      for (String s : List.of(session, request, context, snapshot))
        if (s.isBlank() || s.length() > MAX_TEXT)
          throw new IllegalArgumentException("Invalid correlation identity");
      revisions = Map.copyOf(revisions);
      if (revisions.size() > MAX_DOCUMENTS || revisions.values().stream().anyMatch(r -> r < 0))
        throw new IllegalArgumentException("Invalid revisions");
      if (width < 0
          || height < 0
          || width > 8192
          || height > 8192
          || (long) width * height * 4 > MAX_IMAGE)
        throw new IllegalArgumentException("Invalid image dimensions");
    }
  }

  /**
   * RENDER RESULT payloads are raw RGBA8; other payloads are opaque UTF-8 metadata owned by later
   * adapters.
   */
  public record Packet(Kind kind, Operation operation, Identity identity, byte[] payload)
      implements Message {
    public Packet {
      Objects.requireNonNull(kind);
      Objects.requireNonNull(operation);
      Objects.requireNonNull(identity);
      Objects.requireNonNull(payload);
      boolean render = operation != Operation.DISCOVER && operation != Operation.BINDINGS;
      if (render
          && (identity.width() == 0 || identity.height() == 0 || identity.revisions().isEmpty()))
        throw new IllegalArgumentException("Rendering needs dimensions and document revisions");
      if (operation == Operation.BINDINGS
          && (identity.width() != 0 || identity.height() != 0 || identity.revisions().isEmpty()))
        throw new IllegalArgumentException(
            "Binding discovery needs document revisions and no dimensions");
      if (operation == Operation.DISCOVER
          && (identity.width() != 0 || identity.height() != 0 || !identity.revisions().isEmpty()))
        throw new IllegalArgumentException("Discovery does not carry render identity");
      boolean image = operation == Operation.RENDER && kind == Kind.RESULT;
      if (image
          ? payload.length != (long) identity.width() * identity.height() * 4
          : payload.length > MAX_METADATA)
        throw new IllegalArgumentException("Invalid payload size");
      if (kind == Kind.CANCEL && payload.length != 0)
        throw new IllegalArgumentException("Cancellation payload must be empty");
      if (!image) {
        try {
          String text =
              java.nio.charset.StandardCharsets.UTF_8
                  .newDecoder()
                  .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                  .decode(java.nio.ByteBuffer.wrap(payload))
                  .toString();
          if (kind == Kind.ERROR) {
            int split = text.indexOf('\n');
            if (split < 1) throw new IllegalArgumentException("Error needs code and detail");
            ErrorCode.valueOf(text.substring(0, split));
          }
        } catch (java.nio.charset.CharacterCodingException e) {
          throw new IllegalArgumentException("Invalid UTF-8 payload", e);
        }
      }
      payload = payload.clone();
    }

    @Override
    public byte[] payload() {
      return payload.clone();
    }
  }
}
