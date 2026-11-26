package de.neitzel.contactbook.storage;

import de.neitzel.contactbook.model.ContactBook;

import java.io.IOException;
import java.util.Optional;

interface ContactBookBackend {

    Optional<ContactBook> load() throws IOException;

    void save(ContactBook book) throws IOException;

    String description();
}