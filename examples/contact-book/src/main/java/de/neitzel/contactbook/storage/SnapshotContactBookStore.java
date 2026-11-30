package de.neitzel.contactbook.storage;

import de.neitzel.contactbook.model.ContactBook;

import java.io.IOException;
import java.util.Optional;

/** In-memory storage backend for an isolated contact-book preview. */
final class SnapshotContactBookStore implements ContactBookBackend {

    /** Creates an instance of {@code SnapshotContactBookStore}. */
    SnapshotContactBookStore() {}

    /** Converts between stored contact records and the editable model. */
    private final ContactBookJsonCodec codec = new ContactBookJsonCodec();
    /** Captured state used by this operation. */
    private String snapshot;

    /** {@inheritDoc} */
    @Override
    public Optional<ContactBook> load() throws IOException {
        return snapshot == null ? Optional.empty() : Optional.of(codec.decode(snapshot));
    }

    /** {@inheritDoc} */
    @Override
    public void save(ContactBook book) throws IOException {
        snapshot = codec.encode(book);
    }

    /** {@inheritDoc} */
    @Override
    public String description() {
        return "nur in dieser Vorschau-Session";
    }
}