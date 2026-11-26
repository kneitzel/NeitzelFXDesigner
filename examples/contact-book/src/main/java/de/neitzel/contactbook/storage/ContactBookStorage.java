package de.neitzel.contactbook.storage;

import de.neitzel.contactbook.model.ContactBook;
import jakarta.inject.Singleton;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

@Singleton
public final class ContactBookStorage {

    private ContactBookBackend backend = new JsonContactBookStore(defaultFile());

    public Optional<ContactBook> load() throws IOException {
        return backend.load();
    }

    public void save(ContactBook book) throws IOException {
        backend.save(book);
    }

    public String description() {
        return backend.description();
    }

    public void useFile(Path file) {
        backend = new JsonContactBookStore(file);
    }

    public void useSnapshot() {
        backend = new SnapshotContactBookStore();
    }

    public static Path defaultFile() {
        return Path.of(System.getProperty("user.home"), ".contact-book", "contacts.json");
    }
}