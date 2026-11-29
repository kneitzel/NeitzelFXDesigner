package de.neitzel.fxdesigner.protocol;

import java.util.*;

/** Draft wire 1.0 types. Product, metadata and preview versions are independent. */
public final class WireProtocol {
  /** Prevents instantiation of the static wire protocol helpers. */
  private WireProtocol() {}

  /** Maximum encoded size of a protocol text field. */
  /** Upper bound for encoded metadata. */
  /** Maximum admitted image payload size. */
  /** Largest wire frame accepted before allocating its payload. */
  /** Maximum number of documents accepted in one request. */
  /** Maximum outstanding requests admitted for one session. */
  public static final int MAX_TEXT = 4096,
      MAX_METADATA = 1024 * 1024,
      MAX_IMAGE = 16 * 1024 * 1024,
      MAX_FRAME = MAX_IMAGE + MAX_METADATA,
      MAX_DOCUMENTS = 128,
      MAX_PENDING = 128;

  /**
   * Version for wire protocol carrying major and minor.
   *
   * @param major incompatible protocol version component
   * @param minor compatible protocol version component
   */
  public record Version(int major, int minor) {
    /**
     * Creates version from major and minor.
     *
     * @param major incompatible protocol version component
     * @param minor compatible protocol version component
     */
    public Version {
      if (major < 0 || minor < 0) throw new IllegalArgumentException("Negative version");
    }
  }

  /** Message contract for wire protocol. */
  public sealed interface Message permits Hello, Welcome, Packet {}

  /**
   * Hello for wire protocol carrying session, worker PID and token.
   *
   * @param session session associated with this operation
   * @param workerPid operating-system process ID of the target worker
   * @param token secret shared with the launched worker for session authentication
   * @param wire negotiated wire protocol version
   * @param metadata metadata obtained without constructing application objects
   * @param preview application preview configuration or session associated with the request
   * @param capabilities features advertised for negotiation
   * @param required features the peer must provide
   */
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
    /**
     * Creates hello from session, worker PID and token.
     *
     * @param session session associated with this operation
     * @param workerPid operating-system process ID of the target worker
     * @param token secret shared with the launched worker for session authentication
     * @param wire negotiated wire protocol version
     * @param metadata metadata obtained without constructing application objects
     * @param preview application preview configuration or session associated with the request
     * @param capabilities features advertised for negotiation
     * @param required features the peer must provide
     */
    public Hello {
      Objects.requireNonNull(session);
      Objects.requireNonNull(token);
      Objects.requireNonNull(wire);
      Objects.requireNonNull(metadata);
      Objects.requireNonNull(preview);
      capabilities = Set.copyOf(capabilities);
      required = Set.copyOf(required);
    }

    /** {@inheritDoc} */
    @Override
    public String toString() {
      return "Hello[session=" + session + ", workerPid=" + workerPid + ", credentials=<redacted>]";
    }
  }

  /**
   * Welcome for wire protocol carrying session, wire and operations.
   *
   * @param session session associated with this operation
   * @param wire negotiated wire protocol version
   * @param operations protocol operations admitted by negotiation
   */
  public record Welcome(String session, Version wire, Set<Operation> operations)
      implements Message {
    /**
     * Creates welcome from session, wire and operations.
     *
     * @param session session associated with this operation
     * @param wire negotiated wire protocol version
     * @param operations protocol operations admitted by negotiation
     */
    public Welcome {
      Objects.requireNonNull(session);
      Objects.requireNonNull(wire);
      operations = Set.copyOf(operations);
    }
  }

  /** Allowed kind values for wire protocol. */
  public enum Kind {
    /** An operation sent to the worker. */
    REQUEST,
    /** Successful completion of the correlated operation. */
    RESULT,
    /** Failure of the correlated operation. */
    ERROR,
    /** A request to cancel an outstanding operation. */
    CANCEL
  }

  /** Allowed error code values for wire protocol. */
  public enum ErrorCode {
    /** The received request fails protocol validation. */
    INVALID_REQUEST,
    /** The application view or its dependencies could not be loaded. */
    LOAD_FAILED,
    /** The operation exceeded its deadline. */
    TIMEOUT,
    /** The operation was cancelled before completion. */
    CANCELLED,
    /** An unexpected failure occurred in the worker. */
    INTERNAL_ERROR
  }

  /** Allowed operation values for wire protocol. */
  public enum Operation {
    /** Lists the preview examples available to the host. */
    DISCOVER,
    /** Requests pixels for a target-rendered preview. */
    RENDER,
    /** Requests the dimensions of a rendered occurrence. */
    MEASURE,
    /** Requests the rendered node identities in a snapshot. */
    OCCURRENCES,
    /** Requests an interactive target window. */
    INTERACTIVE,
    /** Requests binding discovery or validation metadata. */
    BINDINGS
  }

  /**
   * Identity for wire protocol carrying session, request and context.
   *
   * @param session session associated with this operation
   * @param request request being handled
   * @param context designer configuration context
   * @param snapshot captured state used by this operation
   * @param revisions document revisions represented by the inputs
   * @param width horizontal extent in logical pixels
   * @param height vertical extent in logical pixels
   */
  public record Identity(
      String session,
      String request,
      String context,
      String snapshot,
      Map<String, Long> revisions,
      int width,
      int height) {
    /**
     * Creates identity from session, request and context.
     *
     * @param session session associated with this operation
     * @param request request being handled
     * @param context designer configuration context
     * @param snapshot captured state used by this operation
     * @param revisions document revisions represented by the inputs
     * @param width horizontal extent in logical pixels
     * @param height vertical extent in logical pixels
     */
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
   * @param kind category used to interpret the remaining data
   * @param operation requested protocol operation
   * @param identity identity used to correlate the requested operation
   * @param payload encoded application data carried in the packet
   */
  public record Packet(Kind kind, Operation operation, Identity identity, byte[] payload)
      implements Message {
    /**
     * Creates packet from kind, operation and identity.
     *
     * @param kind category used to interpret the remaining data
     * @param operation requested protocol operation
     * @param identity identity used to correlate the requested operation
     * @param payload encoded application data carried in the packet
     */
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

    /**
     * Returns a defensive copy of the encoded packet payload.
     *
     * @return copy of the payload bytes
     */
    @Override
    public byte[] payload() {
      return payload.clone();
    }
  }
}
