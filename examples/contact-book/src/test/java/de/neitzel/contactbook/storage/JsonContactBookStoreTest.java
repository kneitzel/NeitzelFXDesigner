package de.neitzel.contactbook.storage;

import de.neitzel.contactbook.model.Address;
import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.model.PhoneNumber;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies JSON contact book store behavior. */
class JsonContactBookStoreTest {

    /** Creates the JsonContactBookStoreTest fixture. */
    JsonContactBookStoreTest() {}

    /** Filesystem directory used by this operation. */
    @TempDir
    Path directory;

    /**
     * Verifies that saves and loads UTF-8 contact data without UI state.
     *
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void savesAndLoadsUtf8ContactDataWithoutUiState() throws Exception {
        Path file = directory.resolve("contacts.json");
        ContactBook source = new ContactBook();
        Contact ada = new Contact("Ada Lovelace – München");
        PhoneNumber firstNumber = new PhoneNumber("+49 301234567");
        firstNumber.rememberDraft("DE", "bad draft", "Ungültige Eingabe");
        ada.addPhoneNumber(firstNumber);
        ada.addPhoneNumber(new PhoneNumber("+43 12345678"));
        ada.addAddress(new Address("Musterstraße", "4B", "00123", "München", "Deutschland", "Hinterhaus"));
        ada.addAddress(new Address("Nebenweg", "2", "00456", "Wien", "Österreich", ""));
        Contact grace = new Contact("Grace Hopper");
        source.setContacts(List.of(ada, grace));
        source.setSelectedContact(ada);

        JsonContactBookStore store = new JsonContactBookStore(file);
        store.save(source);
        String json = Files.readString(file, StandardCharsets.UTF_8);
        ContactBook loaded = store.load().orElseThrow();

        assertTrue(json.contains("München"));
        assertTrue(json.contains("00123"));
        assertTrue(json.contains("\"phoneNumbers\""));
        assertTrue(json.contains("\"+49 301234567\""));
        assertTrue(json.contains("\"+43 12345678\""));
        assertFalse(json.contains("selectedContact"));
        assertFalse(json.contains("validationError"));
        assertFalse(json.contains("owner"));
        assertEquals(List.of("Ada Lovelace – München", "Grace Hopper"),
                loaded.getContacts().stream().map(Contact::getName).toList());
        assertEquals(List.of("+49 301234567", "+43 12345678"),
                loaded.getContacts().getFirst().getPhoneNumbers().stream().map(PhoneNumber::getValue).toList());
        assertEquals(List.of("00123", "00456"),
                loaded.getContacts().getFirst().getAddresses().stream().map(Address::getPostalCode).toList());
        assertTrue(loaded.getContacts().getLast().getPhoneNumbers().isEmpty());
        assertTrue(loaded.getContacts().getLast().getAddresses().isEmpty());
        assertNull(loaded.getSelectedContact());
        assertEquals(loaded.getContacts().getFirst(),
                loaded.getContacts().getFirst().getPhoneNumbers().getFirst().owner());
    }

    /**
     * Verifies that missing file is an empty result.
     *
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void missingFileIsAnEmptyResult() throws Exception {
        assertTrue(new JsonContactBookStore(directory.resolve("missing.json")).load().isEmpty());
    }

    /**
     * Verifies that JSON contact book store rejects malformed unknown and non canonical phone data.
     *
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void rejectsMalformedUnknownAndNonCanonicalPhoneData() throws Exception {
        JsonContactBookStore store = new JsonContactBookStore(directory.resolve("contacts.json"));
        for (String json : List.of(
                "{not-json}",
                "{\"contacts\":[],\"selectedContact\":null}",
                "{\"contacts\":[{\"name\":\"A\",\"phoneNumbers\":[\"+99 12345678\"],\"addresses\":[]}]}",
                "{\"contacts\":[{\"name\":\"A\",\"phoneNumbers\":[\"+49 0123456\"],\"addresses\":[]}]}",
                "{\"contacts\":[],\"contacts\":[]}")) {
            Files.writeString(directory.resolve("contacts.json"), json, StandardCharsets.UTF_8);
            assertThrows(IOException.class, store::load, json);
        }
    }

    /**
     * Verifies that failed atomic replacement keeps the previous file intact.
     *
     * @throws Exception if the fixture cannot be prepared or executed
     */
    @Test
    void failedAtomicReplacementKeepsThePreviousFileIntact() throws Exception {
        Path file = directory.resolve("contacts.json");
        JsonContactBookStore workingStore = new JsonContactBookStore(file);
        workingStore.save(bookWithContact("Gespeicherter Stand"));
        byte[] previousContents = Files.readAllBytes(file);
        JsonContactBookStore failingStore = new JsonContactBookStore(file,
                (source, target) -> { throw new AtomicMoveNotSupportedException(source.toString(), target.toString(),
                        "Test failure"); });

        assertThrows(AtomicMoveNotSupportedException.class,
                () -> failingStore.save(bookWithContact("Neuer Stand")));

        assertTrue(java.util.Arrays.equals(previousContents, Files.readAllBytes(file)));
        assertEquals("Gespeicherter Stand", workingStore.load().orElseThrow().getContacts().getFirst().getName());
        try (var files = Files.list(directory)) {
            assertEquals(List.of(file), files.toList());
        }
    }

    /**
     * Builds a contact document with one contact for persistence checks.
     *
     * @param name name used for lookup or display
     * @return a contact document with one contact for persistence checks
     */
    private static ContactBook bookWithContact(String name) {
        ContactBook book = new ContactBook();
        book.setContacts(List.of(new Contact(name)));
        return book;
    }
}