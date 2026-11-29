package de.neitzel.fxdesigner.protocol;

import static de.neitzel.fxdesigner.protocol.WireProtocol.*;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;

/**
 * Host-side authentication/negotiation and bounded request correlation, independent of sockets/UI.
 */
public final class ProtocolSession implements AutoCloseable {
  /** Allowed state values for protocol session. */
  private enum State {
    /** The worker has not completed the handshake. */
    NEW,
    /** The session or result can be used by the caller. */
    READY,
    /** The session has been terminated. */
    CLOSED
  }

  /** State associated with the current operation. */
  private State state = State.NEW;
  /** Session associated with this operation. */
  /** Secret shared with the launched worker for session authentication. */
  private final String session, token;
  /** Operating-system process ID of the target worker. */
  private final long workerPid;
  /** Features the implementation can provide. */
  /** Features the peer must provide. */
  private final Set<String> supported, required;
  /** Protocol operations admitted by negotiation. */
  private Set<Operation> operations = Set.of();

  /**
   * Pending for protocol session carrying request and deadline.
   *
   * @param request request being handled
   * @param deadline instant after which the operation times out
   */
  private record Pending(Packet request, Instant deadline) {}

  /** Work admitted for the next dispatch while another request is in progress. */
  private final Map<String, Pending> pending = new HashMap<>();
  /** Monotonic sequence used to distinguish requests. */
  private long sequence;

  /**
   * Initializes protocol session with session, worker PID and token.
   *
   * @param session session associated with this operation
   * @param workerPid operating-system process ID of the target worker
   * @param token secret shared with the launched worker for session authentication
   * @param supported features the implementation can provide
   * @param required features the peer must provide
   */
  public ProtocolSession(
      String session, long workerPid, String token, Set<String> supported, Set<String> required) {
    if (session == null
        || session.isBlank()
        || workerPid < 1
        || token == null
        || !token.matches("[0-9a-f]{64}"))
      throw new IllegalArgumentException("Invalid launch identity");
    this.session = session;
    this.workerPid = workerPid;
    this.token = token;
    this.supported = Set.copyOf(supported);
    this.required = Set.copyOf(required);
  }

  /**
   * Creates a fresh secret for authenticating an individual worker process.
   *
   * @return fresh token for authenticating the worker handshake
   */
  public static String newToken() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  /**
   * Validates the worker handshake and selects mutually supported protocol capabilities.
   *
   * @param peer remote endpoint participating in protocol negotiation
   * @param hello worker greeting containing its identity, versions and capabilities
   * @return operations admitted for this session
   */
  public synchronized Set<Operation> authenticate(InetAddress peer, Hello hello) {
    if (state != State.NEW) throw new IllegalStateException("Handshake already consumed");
    state = State.CLOSED;
    if (!peer.isLoopbackAddress()
        || !session.equals(hello.session())
        || workerPid != hello.workerPid()
        || !MessageDigest.isEqual(
            token.getBytes(StandardCharsets.US_ASCII),
            hello.token().getBytes(StandardCharsets.UTF_8)))
      throw new IllegalArgumentException("Worker authentication failed");
    if (hello.wire().major() != 1)
      throw new IllegalArgumentException("Unsupported wire major version");
    if (!supported.containsAll(hello.required()) || !hello.capabilities().containsAll(required))
      throw new IllegalArgumentException("Required capability unavailable");
    var usable = EnumSet.noneOf(Operation.class);
    if (hello.metadata().major() == 1
        && supported.contains("discover-v1")
        && hello.capabilities().contains("discover-v1")) usable.add(Operation.DISCOVER);
    if (hello.preview().major() == 1
        && supported.contains("render-rgba-v1")
        && hello.capabilities().contains("render-rgba-v1")) usable.add(Operation.RENDER);
    if (hello.preview().major() == 1
        && supported.contains("layout-v1")
        && hello.capabilities().contains("layout-v1")) {
      usable.add(Operation.MEASURE);
      usable.add(Operation.OCCURRENCES);
    }
    if (hello.preview().major() == 1
        && supported.contains("interactive-v1")
        && hello.capabilities().contains("interactive-v1")) usable.add(Operation.INTERACTIVE);
    if (hello.metadata().major() == 1
        && supported.contains("bindings-v5")
        && hello.capabilities().contains("bindings-v5")) usable.add(Operation.BINDINGS);
    var requiredByEither = new HashSet<>(required);
    requiredByEither.addAll(hello.required());
    if ((requiredByEither.contains("discover-v1") && !usable.contains(Operation.DISCOVER))
        || (requiredByEither.contains("render-rgba-v1") && !usable.contains(Operation.RENDER)))
      throw new IllegalArgumentException("Required capability version incompatible");
    if ((requiredByEither.contains("layout-v1") && !usable.contains(Operation.MEASURE))
        || (requiredByEither.contains("interactive-v1") && !usable.contains(Operation.INTERACTIVE)))
      throw new IllegalArgumentException("Required capability version incompatible");
    if (requiredByEither.contains("bindings-v5") && !usable.contains(Operation.BINDINGS))
      throw new IllegalArgumentException("Required capability version incompatible");
    operations = Set.copyOf(usable);
    state = State.READY;
    return operations;
  }

  /**
   * Builds the host handshake response with the negotiated operations.
   *
   * @return negotiated session settings sent to the worker
   */
  public synchronized Welcome welcome() {
    ready();
    return new Welcome(session, new Version(1, 0), operations);
  }

  /**
   * Registers an outgoing request so that a later reply can be correlated with its deadline.
   *
   * @param operation requested protocol operation
   * @param context designer configuration context
   * @param snapshot captured state used by this operation
   * @param revisions document revisions represented by the inputs
   * @param width horizontal extent in logical pixels
   * @param height vertical extent in logical pixels
   * @param payload encoded application data carried in the packet
   * @param now instant
   * @param timeout maximum duration allowed for completion
   * @return request being handled
   */
  public synchronized Packet request(
      Operation operation,
      String context,
      String snapshot,
      Map<String, Long> revisions,
      int width,
      int height,
      byte[] payload,
      Instant now,
      Duration timeout) {
    ready();
    if (!operations.contains(operation))
      throw new IllegalStateException("Operation not negotiated");
    if (timeout.isNegative() || timeout.isZero() || timeout.compareTo(Duration.ofMinutes(5)) > 0)
      throw new IllegalArgumentException("Invalid request timeout");
    expire(now);
    if (pending.size() >= MAX_PENDING) throw new IllegalStateException("Too many pending requests");
    var packet =
        new Packet(
            Kind.REQUEST,
            operation,
            new Identity(
                session, Long.toString(++sequence), context, snapshot, revisions, width, height),
            payload);
    pending.put(packet.identity().request(), new Pending(packet, now.plus(timeout)));
    return packet;
  }

  /**
   * False means stale/unrelated/mismatched; such results must not mutate the UI.
   *
   * @param result worker response to correlate with a pending request and operation
   * @param now instant
   * @return true when the response matches an unexpired request and consumes it
   */
  public synchronized boolean accept(Packet result, Instant now) {
    ready();
    expire(now);
    if (result.kind() != Kind.RESULT && result.kind() != Kind.ERROR) return false;
    var p = pending.get(result.identity().request());
    if (p == null
        || p.request.operation() != result.operation()
        || !p.request.identity().equals(result.identity())) return false;
    pending.remove(result.identity().request());
    return true;
  }

  /**
   * Cancels a pending request by its correlation identity.
   *
   * @param request request being handled
   * @return matching packet, when available
   */
  public synchronized Optional<Packet> cancel(String request) {
    ready();
    var p = pending.remove(request);
    return p == null
        ? Optional.empty()
        : Optional.of(
            new Packet(Kind.CANCEL, p.request.operation(), p.request.identity(), new byte[0]));
  }

  /**
   * On any render input/size/snapshot change the caller cancels the superseded request before
   * issuing another.
   * @param now instant
   * @return matching packet entries for protocol session
   */
  public synchronized List<Packet> expire(Instant now) {
    var cancelled = new ArrayList<Packet>();
    var iterator = pending.values().iterator();
    while (iterator.hasNext()) {
      var p = iterator.next();
      if (!now.isBefore(p.deadline)) {
        cancelled.add(
            new Packet(Kind.CANCEL, p.request.operation(), p.request.identity(), new byte[0]));
        iterator.remove();
      }
    }
    return List.copyOf(cancelled);
  }

  /** Checks whether the peer has completed session negotiation. */
  private void ready() {
    if (state != State.READY)
      throw new IllegalStateException("Session not authenticated or closed");
  }

  /** Ends negotiation and discards outstanding correlations. */
  public synchronized void close() {
    state = State.CLOSED;
    pending.clear();
  }
}
