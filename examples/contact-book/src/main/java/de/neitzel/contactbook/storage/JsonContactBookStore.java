package de.neitzel.contactbook.storage;

import de.neitzel.contactbook.model.ContactBook;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Optional;

/** Filesystem backend that reads and publishes UTF-8 JSON contact documents. */
public final class JsonContactBookStore implements ContactBookBackend {

    /** File read or updated by the operation. */
    private final Path file;
    /** Converts between stored contact records and the editable model. */
    private final ContactBookJsonCodec codec = new ContactBookJsonCodec();
    /** Operation publishing a completed file at its final path. */
    private final AtomicFileMover fileMover;

    /**
     * Creates JSON contact book store from file.
     *
     * @param file file read or updated by the operation
     */
    public JsonContactBookStore(Path file) {
        this(file, (source, target) -> Files.move(source, target,
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING));
    }

    /**
     * Initializes JSON contact book store with file and file mover.
     *
     * @param file file read or updated by the operation
     * @param fileMover operation publishing a completed file at its final path
     */
    JsonContactBookStore(Path file, AtomicFileMover fileMover) {
        this.file = Objects.requireNonNull(file, "file").toAbsolutePath();
        if (this.file.getFileName() == null) {
            throw new IllegalArgumentException("Der Speicherpfad muss eine Datei bezeichnen.");
        }
        this.fileMover = Objects.requireNonNull(fileMover, "fileMover");
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ContactBook> load() throws IOException {
        if (Files.notExists(file)) {
            return Optional.empty();
        }
        return Optional.of(codec.decode(Files.readString(file, StandardCharsets.UTF_8)));
    }

    /** {@inheritDoc} */
    @Override
    public void save(ContactBook book) throws IOException {
        String json = codec.encode(book);
        Files.createDirectories(file.getParent());
        String prefix = file.getFileName() + ".";
        if (prefix.length() < 3) {
            prefix = "contact";
        }
        Path temporaryFile = Files.createTempFile(file.getParent(), prefix, ".tmp");
        try {
            Files.writeString(temporaryFile, json, StandardCharsets.UTF_8);
            fileMover.move(temporaryFile, file);
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    /** {@inheritDoc} */
    @Override
    public String description() {
        return file.toString();
    }
}

/** Publishes a prepared contact-book file at its final destination. */
@FunctionalInterface
interface AtomicFileMover {

    /**
     * Publishes the prepared document by moving it to the final path.
     *
     * @param source input source for the operation
     * @param target destination of the operation
     * @throws IOException if reading or writing the required data fails
     */
    void move(Path source, Path target) throws IOException;
}