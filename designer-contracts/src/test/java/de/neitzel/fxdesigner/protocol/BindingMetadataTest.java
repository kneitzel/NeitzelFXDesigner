package de.neitzel.fxdesigner.protocol;

import static de.neitzel.fxdesigner.protocol.WireProtocol.*;
import static org.junit.jupiter.api.Assertions.*;

import java.net.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Verifies binding metadata behavior. */
class BindingMetadataTest {

  /** Creates the BindingMetadataTest fixture. */
  BindingMetadataTest() {}

  /**
   * Verifies that metadata round trip and identity are bounded.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void metadataRoundTripAndIdentityAreBounded() throws Exception {
    var m =
        new BindingMetadata(
            "Person",
            "name",
            "both",
            List.of(new BindingMetadata.Attribute("name", "java.lang.String", "VALUE", "")),
            List.of(
                new BindingMetadata.Target(
                    "input", "text", "java.lang.String", "COMPATIBLE", "Types match")),
            List.of(),
            List.of(new BindingMetadata.Converter("app.C", "UNVERIFIED", "No metadata")),
            List.of(new BindingMetadata.Problem("input", "text", "ERROR", "Missing path")),
            "app.Controller",
            "app.ViewModel",
            List.of(
                new BindingMetadata.Computed(
                    "#caption", "java.lang.String", "COMPATIBLE", "Declared type")),
            List.of(new BindingMetadata.RepeatOption("visits", "Address", "COMPATIBLE", "Element")),
            List.of(new BindingMetadata.RepeatOption("app.Card", "Address", "COMPATIBLE", "Model")),
            List.of(new BindingMetadata.RepeatOption("rows", "VBox", "COMPATIBLE", "Pane")),
            List.of(new BindingMetadata.RepeatOption("visits", "Address", "COMPATIBLE", "Bean")),
            List.of(new BindingMetadata.RepeatOption("Row", "Address", "COMPATIBLE", "Row")),
            List.of(new BindingMetadata.RepeatOption("street", "String", "COMPATIBLE", "Column")));
    assertEquals(
        m, BindingMetadata.decode(PreviewMessages.decode(PreviewMessages.encode(m.encode()))));
    var id = new Identity("s", "r", "c", "b", Map.of("file", 1L), 0, 0);
    assertDoesNotThrow(
        () -> new Packet(Kind.RESULT, Operation.BINDINGS, id, PreviewMessages.encode(m.encode())));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new Packet(
                Kind.REQUEST,
                Operation.BINDINGS,
                new Identity("s", "r", "c", "b", Map.of(), 0, 0),
                new byte[0]));
    var invalid = new HashMap<>(m.encode());
    invalid.put("ta", "99999");
    assertThrows(IllegalArgumentException.class, () -> BindingMetadata.decode(invalid));
  }

  /**
   * Verifies that negotiation requires metadata version.
   *
   * @throws Exception if the fixture cannot be prepared or executed
   */
  @Test
  void negotiationRequiresMetadataVersion() throws Exception {
    String token = ProtocolSession.newToken();
    var session = new ProtocolSession("s", 1, token, Set.of("bindings-v5"), Set.of("bindings-v5"));
    assertTrue(
        session
            .authenticate(
                InetAddress.getLoopbackAddress(),
                new Hello(
                    "s",
                    1,
                    token,
                    new Version(1, 0),
                    new Version(1, 0),
                    new Version(1, 0),
                    Set.of("bindings-v5"),
                    Set.of()))
            .contains(Operation.BINDINGS));
    var oldWorker =
        new ProtocolSession("s", 1, token, Set.of("bindings-v5"), Set.of("bindings-v5"));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            oldWorker.authenticate(
                InetAddress.getLoopbackAddress(),
                new Hello(
                    "s",
                    1,
                    token,
                    new Version(1, 0),
                    new Version(1, 0),
                    new Version(1, 0),
                    Set.of("bindings-v4"),
                    Set.of())));
    var incompatible =
        new ProtocolSession("s", 1, token, Set.of("bindings-v5"), Set.of("bindings-v5"));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            incompatible.authenticate(
                InetAddress.getLoopbackAddress(),
                new Hello(
                    "s",
                    1,
                    token,
                    new Version(1, 0),
                    new Version(2, 0),
                    new Version(1, 0),
                    Set.of("bindings-v5"),
                    Set.of())));
  }
}
