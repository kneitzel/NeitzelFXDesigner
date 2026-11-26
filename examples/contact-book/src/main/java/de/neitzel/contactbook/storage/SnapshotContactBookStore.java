package de.neitzel.contactbook.storage;

import de.neitzel.contactbook.model.ContactBook;

import java.io.IOException;
import java.util.Optional;

final class SnapshotContactBookStore implements ContactBookBackend {

    private final ContactBookJsonCodec codec = new ContactBookJsonCodec();
    private String snapshot;

    @Override
    public Optional<ContactBook> load() throws IOException {
        return snapshot == null ? Optional.empty() : Optional.of(codec.decode(snapshot));
    }

    @Override
    public void save(ContactBook book) throws IOException {
        snapshot = codec.encode(book);
    }

    @Override
    public String description() {
        return "nur in dieser Vorschau-Session";
    }
}