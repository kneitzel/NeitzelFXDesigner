package de.neitzel.contactbook.storage;

import de.neitzel.contactbook.model.ContactBook;

import java.io.IOException;
import java.util.Optional;

/** Storage contract used both by persisted documents and isolated preview sessions. */
interface ContactBookBackend {

    /**
     * Reads the contact document from this backend.
     *
     * @return matching contact book, when available
     * @throws IOException if reading or writing the required data fails
     */
    Optional<ContactBook> load() throws IOException;

    /**
     * Writes the current draft through its document owner.
     *
     * @param book contact book displayed or persisted
     * @throws IOException if reading or writing the required data fails
     */
    void save(ContactBook book) throws IOException;

    /**
     * Identifies the active persistence backend to the user.
     *
     * @return user-facing explanation of the selected item
     */
    String description();
}