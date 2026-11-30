package de.neitzel.contactbook.storage;

import de.neitzel.contactbook.model.ContactBook;
import jakarta.inject.Singleton;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/** Selects the persistence backend used by the contact-book view. */
@Singleton
public final class ContactBookStorage {

    /** Creates an instance of {@code ContactBookStorage}. */
    public ContactBookStorage() {}

    /** Backend used by contact book storage. */
    private ContactBookBackend backend = new JsonContactBookStore(defaultFile());

    /**
     * Loads the contact list from the selected backend.
     *
     * @return matching contact book, when available
     * @throws IOException if reading or writing the required data fails
     */
    public Optional<ContactBook> load() throws IOException {
        return backend.load();
    }

    /**
     * Writes the current draft through its document owner.
     *
     * @param book contact book displayed or persisted
     * @throws IOException if reading or writing the required data fails
     */
    public void save(ContactBook book) throws IOException {
        backend.save(book);
    }

    /**
     * Reports the active persistence destination to the controller.
     *
     * @return user-facing explanation of the selected item
     */
    public String description() {
        return backend.description();
    }

    /**
     * Selects the filesystem backend for the specified contact document.
     *
     * @param file file read or updated by the operation
     */
    public void useFile(Path file) {
        backend = new JsonContactBookStore(file);
    }

    /** Selects the in-memory backend for a designer preview. */
    public void useSnapshot() {
        backend = new SnapshotContactBookStore();
    }

    /**
     * Resolves the default contact-book document on the local machine.
     *
     * @return default path for the contact-book document
     */
    public static Path defaultFile() {
        return Path.of(System.getProperty("user.home"), ".contact-book", "contacts.json");
    }
}