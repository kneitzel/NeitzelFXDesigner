package de.neitzel.fxdesigner.protocol;

import static de.neitzel.fxdesigner.protocol.WireProtocol.*;
import static org.junit.jupiter.api.Assertions.*;

import java.net.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Verifies layout protocol behavior. */
class LayoutProtocolTest {

  /** Creates the LayoutProtocolTest fixture. */
  LayoutProtocolTest() {}

  /**
   * Verifies that negotiated metadata carries render identity but not pixel length.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void negotiatedMetadataCarriesRenderIdentityButNotPixelLength() throws Exception {
    var token = ProtocolSession.newToken();
    try (var session =
        new ProtocolSession("s", 42, token, Set.of("layout-v1"), Set.of("layout-v1"))) {
      var operations =
          session.authenticate(
              InetAddress.getLoopbackAddress(),
              new Hello(
                  "s",
                  42,
                  token,
                  new Version(1, 0),
                  new Version(1, 0),
                  new Version(1, 0),
                  Set.of("layout-v1"),
                  Set.of()));
      assertEquals(Set.of(Operation.MEASURE, Operation.OCCURRENCES), operations);
      var metrics =
          new LayoutMetrics(
              "occurrence-1", 0, 100, Double.MAX_VALUE, 0, 40, Double.MAX_VALUE, 12, "HORIZONTAL");
      var packet =
          new Packet(
              Kind.RESULT,
              Operation.MEASURE,
              new Identity("s", "r", "c", "b", Map.of("file", 3L), 100, 50),
              PreviewMessages.encode(metrics.encode()));
      var out = new java.io.ByteArrayOutputStream();
      FrameCodec.write(out, packet);
      var decoded = (Packet) FrameCodec.read(new java.io.ByteArrayInputStream(out.toByteArray()));
      assertEquals(metrics, LayoutMetrics.decode(PreviewMessages.decode(decoded.payload())));
    }
  }

  /** Verifies that invalid measurements and missing capabilities fail. */
  @Test
  void invalidMeasurementsAndMissingCapabilitiesFail() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new LayoutMetrics("a", 0, Double.NaN, 1, 0, 1, 1, 0, "NONE"));
    assertThrows(
        IllegalArgumentException.class, () -> new LayoutMetrics("a", 0, 1, 1, 0, 1, 1, -1, "NONE"));
    var token = ProtocolSession.newToken();
    try (var session =
        new ProtocolSession("s", 42, token, Set.of("layout-v1"), Set.of("layout-v1"))) {
      assertThrows(
          IllegalArgumentException.class,
          () ->
              session.authenticate(
                  InetAddress.getLoopbackAddress(),
                  new Hello(
                      "s",
                      42,
                      token,
                      new Version(1, 0),
                      new Version(1, 0),
                      new Version(2, 0),
                      Set.of("layout-v1"),
                      Set.of())));
    }
  }
}
