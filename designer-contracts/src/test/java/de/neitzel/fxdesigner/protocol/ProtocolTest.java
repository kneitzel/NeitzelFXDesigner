package de.neitzel.fxdesigner.protocol;

import static de.neitzel.fxdesigner.protocol.WireProtocol.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.*;
import java.net.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Verifies protocol behavior. */
class ProtocolTest {

  /** Creates the ProtocolTest fixture. */
  ProtocolTest() {}

  /** Token used by protocol test. */
  private static final String TOKEN = "a".repeat(64);
  /** Caps retained for protocol test. */
  private static final Set<String> CAPS = Set.of("discover-v1", "render-rgba-v1");
  /** Now used by protocol test. */
  private static final Instant NOW = Instant.parse("2026-11-12T00:00:00Z");

  /**
   * Creates the worker greeting used by the handshake checks.
   *
   * @return worker greeting containing its identity, versions and capabilities
   */
  private Hello hello() {
    return new Hello(
        "session",
        42,
        TOKEN,
        new Version(1, 0),
        new Version(1, 0),
        new Version(1, 0),
        CAPS,
        Set.of());
  }

  /**
   * Creates a host session with the test token and capabilities.
   *
   * @return session associated with this operation
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private ProtocolSession session() throws Exception {
    var s = new ProtocolSession("session", 42, TOKEN, CAPS, Set.of());
    s.authenticate(InetAddress.getLoopbackAddress(), hello());
    return s;
  }

  /**
   * Creates a render request with the fixture's session identity.
   *
   * @param s instance of {@code ProtocolSession} used for render
   * @return resulting packet
   * @throws Exception if the fixture cannot be prepared or executed
   */
  private Packet render(ProtocolSession s) throws Exception {
    return s.request(
        Operation.RENDER,
        "desktop",
        "sha256-build",
        Map.of("View.fxml", 3L),
        2,
        2,
        new byte[0],
        NOW,
        Duration.ofSeconds(5));
  }

  /**
   * Builds a reply correlated with the fixture request.
   *
   * @param request request being handled
   * @return reply to the pending operation
   */
  private Packet response(Packet request) {
    return new Packet(
        Kind.RESULT,
        request.operation(),
        request.identity(),
        request.operation() == Operation.RENDER ? new byte[16] : "{}".getBytes());
  }

  /**
   * Verifies that fixed wire fixture matches documented network byte order.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void fixedWireFixtureMatchesDocumentedNetworkByteOrder() throws Exception {
    byte[] fixture;
    try (var in = getClass().getResourceAsStream("/protocol/discovery-request.hex")) {
      fixture =
          HexFormat.of()
              .parseHex(
                  new String(in.readAllBytes(), java.nio.charset.StandardCharsets.US_ASCII)
                      .strip());
    }
    var packet = (Packet) FrameCodec.read(new ByteArrayInputStream(fixture));
    assertEquals(new Identity("s", "1", "c", "b", Map.of(), 0, 0), packet.identity());
    assertEquals(Kind.REQUEST, packet.kind());
    assertEquals(Operation.DISCOVER, packet.operation());
    assertArrayEquals("{}".getBytes(), packet.payload());
    var out = new ByteArrayOutputStream();
    FrameCodec.write(out, packet);
    assertArrayEquals(fixture, out.toByteArray());
  }

  /**
   * Verifies that welcome is explicit and contains no credentials.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void welcomeIsExplicitAndContainsNoCredentials() throws Exception {
    var welcome = session().welcome();
    var out = new ByteArrayOutputStream();
    FrameCodec.write(out, welcome);
    assertEquals(welcome, FrameCodec.read(new ByteArrayInputStream(out.toByteArray())));
    assertEquals(Set.of(Operation.DISCOVER, Operation.RENDER), welcome.operations());
    assertFalse(welcome.toString().contains(TOKEN));
  }

  /**
   * Verifies that exact payload limits are usable.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void exactPayloadLimitsAreUsable() throws Exception {
    var image =
        new Packet(
            Kind.RESULT,
            Operation.RENDER,
            new Identity("s", "r", "c", "b", Map.of("View.fxml", 0L), 2048, 2048),
            new byte[MAX_IMAGE]);
    var out = new ByteArrayOutputStream();
    FrameCodec.write(out, image);
    assertEquals(
        MAX_IMAGE,
        ((Packet) FrameCodec.read(new ByteArrayInputStream(out.toByteArray()))).payload().length);
    assertDoesNotThrow(
        () ->
            new Packet(
                Kind.RESULT,
                Operation.DISCOVER,
                new Identity("s", "r", "c", "b", Map.of(), 0, 0),
                new byte[MAX_METADATA]));
  }

  /**
   * Verifies that handshake and image round trip through fragmented frames.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void handshakeAndImageRoundTripThroughFragmentedFrames() throws Exception {
    var out = new ByteArrayOutputStream();
    FrameCodec.write(out, hello());
    var request = render(session());
    FrameCodec.write(out, response(request));
    var fragmented =
        new FilterInputStream(new ByteArrayInputStream(out.toByteArray())) {
          @Override
          public int read(byte[] b, int off, int len) throws IOException {
            return super.read(b, off, Math.min(1, len));
          }
        };
    assertEquals(hello(), FrameCodec.read(fragmented));
    var decoded = (Packet) FrameCodec.read(fragmented);
    assertEquals(request.identity(), decoded.identity());
    assertArrayEquals(new byte[16], decoded.payload());
    assertThrows(EOFException.class, () -> FrameCodec.read(fragmented));
  }

  /**
   * Verifies that length is rejected before reading or allocating payload.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void lengthIsRejectedBeforeReadingOrAllocatingPayload() throws Exception {
    for (int length : new int[] {-1, 0, 4, MAX_FRAME + 1, Integer.MAX_VALUE}) {
      byte[] prefix = java.nio.ByteBuffer.allocate(4).putInt(length).array();
      var in =
          new ByteArrayInputStream(prefix) {
            @Override
            public synchronized byte[] readNBytes(int len) {
              fail("Must reject length before payload allocation");
              return null;
            }
          };
      assertThrows(IOException.class, () -> FrameCodec.read(in));
    }
    var out = new ByteArrayOutputStream();
    FrameCodec.write(out, hello());
    byte[] bytes = out.toByteArray();
    assertThrows(
        EOFException.class,
        () -> FrameCodec.read(new ByteArrayInputStream(Arrays.copyOf(bytes, bytes.length - 1))));
    bytes[4] = 0;
    assertThrows(IOException.class, () -> FrameCodec.read(new ByteArrayInputStream(bytes)));
  }

  /**
   * Verifies that strict field validation rejects bad dimensions encoding and trailing bytes.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void strictFieldValidationRejectsBadDimensionsEncodingAndTrailingBytes() throws Exception {
    assertThrows(
        IllegalArgumentException.class,
        () -> new Identity("s", "r", "c", "b", Map.of("v", 1L), 8192, 8192));
    var request = render(session());
    assertThrows(
        IllegalArgumentException.class,
        () -> new Packet(Kind.RESULT, Operation.RENDER, request.identity(), new byte[15]));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new Packet(
                Kind.REQUEST, Operation.RENDER, request.identity(), new byte[MAX_METADATA + 1]));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new Packet(
                Kind.ERROR, Operation.RENDER, request.identity(), "unstructured error".getBytes()));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new Packet(
                Kind.REQUEST, Operation.RENDER, request.identity(), new byte[] {(byte) 0xff}));
    var out = new ByteArrayOutputStream();
    FrameCodec.write(out, hello());
    byte[] original = out.toByteArray(), extra = Arrays.copyOf(original, original.length + 1);
    java.nio.ByteBuffer.wrap(extra).putInt(original.length - 3);
    assertThrows(IOException.class, () -> FrameCodec.read(new ByteArrayInputStream(extra)));
  }

  /**
   * Verifies that authentication requires loopback token session and expected worker and cannot retry.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void authenticationRequiresLoopbackTokenSessionAndExpectedWorkerAndCannotRetry()
      throws Exception {
    var unauthenticated = new ProtocolSession("session", 42, TOKEN, CAPS, Set.of());
    assertThrows(IllegalStateException.class, () -> render(unauthenticated));
    for (int test = 0; test < 4; test++) {
      var s = new ProtocolSession("session", 42, TOKEN, CAPS, Set.of());
      var h = hello();
      var bad =
          new Hello(
              test == 1 ? "other" : h.session(),
              test == 2 ? 43 : 42,
              test == 0 ? "b".repeat(64) : TOKEN,
              h.wire(),
              h.metadata(),
              h.preview(),
              CAPS,
              Set.of());
      InetAddress address =
          test == 3
              ? InetAddress.getByAddress(new byte[] {(byte) 192, 0, 2, 1})
              : InetAddress.getLoopbackAddress();
      assertThrows(IllegalArgumentException.class, () -> s.authenticate(address, bad));
      assertThrows(
          IllegalStateException.class,
          () -> s.authenticate(InetAddress.getLoopbackAddress(), hello()));
    }
    assertFalse(hello().toString().contains(TOKEN));
    assertNotEquals(ProtocolSession.newToken(), ProtocolSession.newToken());
  }

  /**
   * Verifies that versions and capabilities gate discovery and rendering independently.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void versionsAndCapabilitiesGateDiscoveryAndRenderingIndependently() throws Exception {
    var h = hello();
    var s = new ProtocolSession("session", 42, TOKEN, CAPS, Set.of());
    assertEquals(
        Set.of(Operation.DISCOVER),
        s.authenticate(
            InetAddress.getLoopbackAddress(),
            new Hello(
                h.session(),
                42,
                TOKEN,
                h.wire(),
                h.metadata(),
                new Version(2, 0),
                CAPS,
                Set.of())));
    assertThrows(IllegalStateException.class, () -> render(s));
    var rendering = new ProtocolSession("session", 42, TOKEN, CAPS, Set.of());
    assertEquals(
        Set.of(Operation.RENDER),
        rendering.authenticate(
            InetAddress.getLoopbackAddress(),
            new Hello(
                h.session(), 42, TOKEN, h.wire(), new Version(2, 0), h.preview(), CAPS, Set.of())));
    var major = new ProtocolSession("session", 42, TOKEN, CAPS, Set.of());
    assertThrows(
        IllegalArgumentException.class,
        () ->
            major.authenticate(
                InetAddress.getLoopbackAddress(),
                new Hello(
                    h.session(),
                    42,
                    TOKEN,
                    new Version(2, 0),
                    h.metadata(),
                    h.preview(),
                    CAPS,
                    Set.of())));
    var required = new ProtocolSession("session", 42, TOKEN, CAPS, Set.of());
    assertThrows(
        IllegalArgumentException.class,
        () ->
            required.authenticate(
                InetAddress.getLoopbackAddress(),
                new Hello(
                    h.session(),
                    42,
                    TOKEN,
                    h.wire(),
                    h.metadata(),
                    h.preview(),
                    CAPS,
                    Set.of("unknown-required"))));
    var optional = new ProtocolSession("session", 42, TOKEN, CAPS, Set.of());
    var extras = new HashSet<>(CAPS);
    extras.add("unknown-optional");
    assertEquals(
        2,
        optional
            .authenticate(
                InetAddress.getLoopbackAddress(),
                new Hello(
                    h.session(),
                    42,
                    TOKEN,
                    new Version(1, 99),
                    h.metadata(),
                    h.preview(),
                    extras,
                    Set.of()))
            .size());
  }

  /**
   * Verifies that required rendering cannot negotiate an incompatible preview family.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void requiredRenderingCannotNegotiateAnIncompatiblePreviewFamily() throws Exception {
    var h = hello();
    var s = new ProtocolSession("session", 42, TOKEN, CAPS, Set.of("render-rgba-v1"));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            s.authenticate(
                InetAddress.getLoopbackAddress(),
                new Hello(
                    h.session(),
                    42,
                    TOKEN,
                    h.wire(),
                    h.metadata(),
                    new Version(2, 0),
                    CAPS,
                    Set.of())));
  }

  /**
   * Verifies that results must match every identity and are accepted only once.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void resultsMustMatchEveryIdentityAndAreAcceptedOnlyOnce() throws Exception {
    var s = session();
    var request = render(s);
    var id = request.identity();
    for (int t = 0; t < 6; t++) {
      var wrong =
          new Identity(
              t == 0 ? "wrong" : id.session(),
              t == 1 ? "wrong" : id.request(),
              t == 2 ? "wrong" : id.context(),
              t == 3 ? "wrong" : id.snapshot(),
              t == 4 ? Map.of("View.fxml", 4L) : id.revisions(),
              t == 5 ? 1 : 2,
              2);
      assertFalse(
          s.accept(
              new Packet(Kind.RESULT, Operation.RENDER, wrong, new byte[t == 5 ? 8 : 16]), NOW));
    }
    assertTrue(s.accept(response(request), NOW));
    assertFalse(s.accept(response(request), NOW));
  }

  /**
   * Verifies that cancel timeout error and disconnect retire requests.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void cancelTimeoutErrorAndDisconnectRetireRequests() throws Exception {
    var s = session();
    var cancelled = render(s);
    assertEquals(Kind.CANCEL, s.cancel(cancelled.identity().request()).orElseThrow().kind());
    assertFalse(s.accept(response(cancelled), NOW));
    var timeout = render(s);
    assertEquals(1, s.expire(NOW.plusSeconds(5)).size());
    assertFalse(s.accept(response(timeout), NOW.plusSeconds(5)));
    var failed = render(s);
    assertTrue(
        s.accept(
            new Packet(
                Kind.ERROR,
                Operation.RENDER,
                failed.identity(),
                "LOAD_FAILED\nComponent construction failed".getBytes()),
            NOW));
    assertFalse(s.accept(response(failed), NOW));
    s.close();
    assertThrows(IllegalStateException.class, () -> render(s));
  }

  /**
   * Verifies that pending requests and timeouts are bounded.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void pendingRequestsAndTimeoutsAreBounded() throws Exception {
    var s = session();
    assertThrows(
        IllegalArgumentException.class,
        () ->
            s.request(
                Operation.DISCOVER, "c", "b", Map.of(), 0, 0, new byte[0], NOW, Duration.ZERO));
    for (int i = 0; i < MAX_PENDING; i++)
      s.request(
          Operation.DISCOVER, "c", "b", Map.of(), 0, 0, new byte[0], NOW, Duration.ofSeconds(1));
    assertThrows(
        IllegalStateException.class,
        () ->
            s.request(
                Operation.DISCOVER,
                "c",
                "b",
                Map.of(),
                0,
                0,
                new byte[0],
                NOW,
                Duration.ofSeconds(1)));
    assertEquals(MAX_PENDING, s.expire(NOW.plusSeconds(1)).size());
  }
}
