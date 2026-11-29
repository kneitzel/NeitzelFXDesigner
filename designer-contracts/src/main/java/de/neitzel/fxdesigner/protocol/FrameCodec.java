package de.neitzel.fxdesigner.protocol;

import static de.neitzel.fxdesigner.protocol.WireProtocol.*;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;

/**
 * Network byte order length-prefix, fixed magic, strict bounded fields. No object deserialization.
 */
public final class FrameCodec {
  /** Wire signature checked before any frame fields are decoded. */
  private static final int MAGIC = 0x4e465831;

  /** Prevents instantiation of the static frame codec helpers. */
  private FrameCodec() {}

  /**
   * Writes a length-prefixed protocol frame in network byte order.
   *
   * @param stream stream used to transfer the encoded content
   * @param message message delivered to the caller
   * @throws IOException if reading or writing the required data fails
   */
  public static void write(OutputStream stream, Message message) throws IOException {
    var bytes = new ByteArrayOutputStream();
    var out = new DataOutputStream(bytes);
    out.writeInt(MAGIC);
    if (message instanceof Hello h) {
      out.writeByte(0);
      text(out, h.session());
      out.writeLong(h.workerPid());
      text(out, h.token());
      version(out, h.wire());
      version(out, h.metadata());
      version(out, h.preview());
      strings(out, h.capabilities());
      strings(out, h.required());
    } else if (message instanceof Welcome w) {
      out.writeByte(2);
      text(out, w.session());
      version(out, w.wire());
      var names = new HashSet<String>();
      w.operations().forEach(o -> names.add(o.name()));
      strings(out, names);
    } else if (message instanceof Packet p) {
      out.writeByte(1);
      out.writeByte(p.kind().ordinal());
      out.writeByte(p.operation().ordinal());
      var i = p.identity();
      text(out, i.session());
      text(out, i.request());
      text(out, i.context());
      text(out, i.snapshot());
      out.writeInt(i.revisions().size());
      for (var e : new TreeMap<>(i.revisions()).entrySet()) {
        text(out, e.getKey());
        out.writeLong(e.getValue());
      }
      out.writeInt(i.width());
      out.writeInt(i.height());
      byte[] data = p.payload();
      out.writeInt(data.length);
      out.write(data);
    }
    if (bytes.size() > MAX_FRAME) throw new IOException("Frame exceeds limit");
    var target = new DataOutputStream(stream);
    target.writeInt(bytes.size());
    bytes.writeTo(target);
    target.flush();
  }

  /**
   * EOF/truncation is a transport failure. Length is checked before allocating the frame.
   *
   * @param stream stream used to transfer the encoded content
   * @return decoded message
   * @throws IOException if reading or writing the required data fails
   */
  public static Message read(InputStream stream) throws IOException {
    var source = new DataInputStream(stream);
    int size = source.readInt();
    if (size < 5 || size > MAX_FRAME) throw new IOException("Invalid frame length");
    byte[] data = source.readNBytes(size);
    if (data.length != size) throw new EOFException("Truncated frame");
    var in = new DataInputStream(new ByteArrayInputStream(data));
    try {
      if (in.readInt() != MAGIC) throw new IOException("Invalid protocol magic");
      Message message;
      int type = in.readUnsignedByte();
      if (type == 0)
        message =
            new Hello(
                text(in),
                in.readLong(),
                text(in),
                version(in),
                version(in),
                version(in),
                strings(in),
                strings(in));
      else if (type == 1) {
        int k = in.readUnsignedByte(), o = in.readUnsignedByte();
        if (k >= Kind.values().length || o >= Operation.values().length)
          throw new IOException("Unknown message kind/operation");
        String session = text(in), request = text(in), context = text(in), snapshot = text(in);
        int count = count(in, MAX_DOCUMENTS);
        var revisions = new LinkedHashMap<String, Long>();
        for (int n = 0; n < count; n++) {
          String key = text(in);
          if (revisions.put(key, in.readLong()) != null)
            throw new IOException("Duplicate document revision");
        }
        var identity =
            new Identity(
                session, request, context, snapshot, revisions, in.readInt(), in.readInt());
        int length =
            count(
                in,
                o == Operation.RENDER.ordinal() && k == Kind.RESULT.ordinal()
                    ? MAX_IMAGE
                    : MAX_METADATA);
        if (o == Operation.RENDER.ordinal()
            && k == Kind.RESULT.ordinal()
            && length != (long) identity.width() * identity.height() * 4)
          throw new IOException("Image dimensions do not match payload");
        if (length > in.available()) throw new EOFException("Truncated payload");
        message =
            new Packet(Kind.values()[k], Operation.values()[o], identity, in.readNBytes(length));
      } else if (type == 2) {
        String session = text(in);
        var wire = version(in);
        var operations = EnumSet.noneOf(Operation.class);
        for (String operation : strings(in)) operations.add(Operation.valueOf(operation));
        message = new Welcome(session, wire, operations);
      } else throw new IOException("Unknown frame type");
      if (in.available() != 0) throw new IOException("Trailing frame content");
      return message;
    } catch (IllegalArgumentException e) {
      throw new IOException("Invalid protocol fields", e);
    }
  }

  /**
   * Reads a bounded count before allocating or iterating over frame content.
   *
   * @param in input from which fields are read
   * @param maximum largest accepted count or value
   * @return number of entries to process
   * @throws IOException if reading or writing the required data fails
   */
  private static int count(DataInputStream in, int maximum) throws IOException {
    int n = in.readInt();
    if (n < 0 || n > maximum) throw new IOException("Field exceeds limit");
    return n;
  }

  /**
   * Transfers a length-delimited UTF-8 string in the wire format.
   *
   * @param out destination for encoded data
   * @param value value supplied to the operation
   * @throws IOException if reading or writing the required data fails
   */
  private static void text(DataOutputStream out, String value) throws IOException {
    if (value.length() > MAX_TEXT) throw new IOException("Text exceeds limit");
    byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
    if (bytes.length > MAX_TEXT) throw new IOException("Text exceeds limit");
    out.writeInt(bytes.length);
    out.write(bytes);
  }

  /**
   * Transfers a length-delimited UTF-8 string in the wire format.
   *
   * @param in input from which fields are read
   * @return text to read or replace
   * @throws IOException if reading or writing the required data fails
   */
  private static String text(DataInputStream in) throws IOException {
    int n = count(in, MAX_TEXT);
    byte[] b = in.readNBytes(n);
    if (b.length != n) throw new EOFException("Truncated text");
    try {
      return StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(b))
          .toString();
    } catch (CharacterCodingException e) {
      throw new IOException("Invalid UTF-8", e);
    }
  }

  /**
   * Transfers the major and minor version components of the wire contract.
   *
   * @param out destination for encoded data
   * @param v instance of {@code Version} used for version
   * @throws IOException if reading or writing the required data fails
   */
  private static void version(DataOutputStream out, Version v) throws IOException {
    out.writeInt(v.major());
    out.writeInt(v.minor());
  }

  /**
   * Transfers the major and minor version components of the wire contract.
   *
   * @param in input from which fields are read
   * @return version of the metadata or protocol being read
   * @throws IOException if reading or writing the required data fails
   */
  private static Version version(DataInputStream in) throws IOException {
    return new Version(in.readInt(), in.readInt());
  }

  /**
   * Transfers a bounded sequence of strings as a count followed by its elements.
   *
   * @param out destination for encoded data
   * @param values values forming the operation's input
   * @throws IOException if reading or writing the required data fails
   */
  private static void strings(DataOutputStream out, Set<String> values) throws IOException {
    if (values.size() > 128) throw new IOException("Too many capabilities");
    out.writeInt(values.size());
    for (String v : new TreeSet<>(values)) text(out, v);
  }

  /**
   * Transfers a bounded sequence of strings as a count followed by its elements.
   *
   * @param in input from which fields are read
   * @return matching text entries for frame codec
   * @throws IOException if reading or writing the required data fails
   */
  private static Set<String> strings(DataInputStream in) throws IOException {
    int count = count(in, 128);
    var s = new HashSet<String>();
    for (int n = 0; n < count; n++)
      if (!s.add(text(in))) throw new IOException("Duplicate capability");
    return s;
  }
}
