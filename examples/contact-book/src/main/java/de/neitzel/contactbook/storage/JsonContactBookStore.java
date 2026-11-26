package de.neitzel.contactbook.storage;

import de.neitzel.contactbook.model.ContactBook;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Optional;

public final class JsonContactBookStore implements ContactBookBackend {

    private final Path file;
    private final ContactBookJsonCodec codec = new ContactBookJsonCodec();
    private final AtomicFileMover fileMover;

    public JsonContactBookStore(Path file) {
        this(file, (source, target) -> Files.move(source, target,
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING));
    }

    JsonContactBookStore(Path file, AtomicFileMover fileMover) {
        this.file = Objects.requireNonNull(file, "file").toAbsolutePath();
        if (this.file.getFileName() == null) {
            throw new IllegalArgumentException("Der Speicherpfad muss eine Datei bezeichnen.");
        }
        this.fileMover = Objects.requireNonNull(fileMover, "fileMover");
    }

    @Override
    public Optional<ContactBook> load() throws IOException {
        if (Files.notExists(file)) {
            return Optional.empty();
        }
        return Optional.of(codec.decode(Files.readString(file, StandardCharsets.UTF_8)));
    }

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

    @Override
    public String description() {
        return file.toString();
    }
}

@FunctionalInterface
interface AtomicFileMover {

    void move(Path source, Path target) throws IOException;
}