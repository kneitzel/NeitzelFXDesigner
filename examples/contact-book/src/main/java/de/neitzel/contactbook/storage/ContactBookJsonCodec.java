package de.neitzel.contactbook.storage;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import de.neitzel.contactbook.model.Address;
import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.model.PhoneNumber;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class ContactBookJsonCodec {

    private final ObjectMapper mapper = new ObjectMapper(JsonFactory.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build())
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(SerializationFeature.INDENT_OUTPUT);

    String encode(ContactBook book) throws IOException {
        Objects.requireNonNull(book, "book");
        List<ContactDocument> contacts = new ArrayList<>();
        for (Contact contact : book.getContacts()) {
            if (contact == null) {
                throw new IOException("Das Kontaktbuch enthält einen leeren Kontakteintrag.");
            }
            List<String> phoneNumbers = new ArrayList<>();
            for (PhoneNumber phoneNumber : contact.getPhoneNumbers()) {
                if (phoneNumber == null || !PhoneNumber.isCanonical(phoneNumber.getValue())) {
                    throw new IOException("Das Kontaktbuch enthält eine ungültige Telefonnummer.");
                }
                phoneNumbers.add(phoneNumber.getValue());
            }
            List<AddressDocument> addresses = new ArrayList<>();
            for (Address address : contact.getAddresses()) {
                if (address == null) {
                    throw new IOException("Das Kontaktbuch enthält einen leeren Adresseintrag.");
                }
                addresses.add(new AddressDocument(
                        required(address.getStreet(), "Straße"),
                        required(address.getHouseNumber(), "Hausnummer"),
                        required(address.getPostalCode(), "Postleitzahl"),
                        required(address.getCity(), "Ort"),
                        required(address.getCountry(), "Land"),
                        required(address.getAdditionalInfo(), "Adresszusatz")));
            }
            contacts.add(new ContactDocument(
                    required(contact.getName(), "Kontaktname"), phoneNumbers, addresses));
        }
        return mapper.writeValueAsString(new ContactBookDocument(contacts));
    }

    ContactBook decode(String json) throws IOException {
        ContactBookDocument document = mapper.readValue(json, ContactBookDocument.class);
        if (document == null || document.contacts() == null) {
            throw new IOException("Im JSON fehlt die Kontaktliste.");
        }

        List<Contact> contacts = new ArrayList<>();
        for (ContactDocument contactDocument : document.contacts()) {
            if (contactDocument == null) {
                throw new IOException("Das JSON enthält einen leeren Kontakteintrag.");
            }
            String name = required(contactDocument.name(), "Kontaktname");
            if (contactDocument.phoneNumbers() == null || contactDocument.addresses() == null) {
                throw new IOException("Für jeden Kontakt müssen Telefonnummern und Adressen Listen sein.");
            }
            Contact contact = new Contact(name);
            for (String value : contactDocument.phoneNumbers()) {
                if (!PhoneNumber.isCanonical(value)) {
                    throw new IOException("Ungültige Telefonnummer oder unbekannte Ländervorwahl: " + value);
                }
                contact.addPhoneNumber(new PhoneNumber(value));
            }
            for (AddressDocument addressDocument : contactDocument.addresses()) {
                if (addressDocument == null) {
                    throw new IOException("Das JSON enthält einen leeren Adresseintrag.");
                }
                contact.addAddress(new Address(
                        required(addressDocument.street(), "Straße"),
                        required(addressDocument.houseNumber(), "Hausnummer"),
                        required(addressDocument.postalCode(), "Postleitzahl"),
                        required(addressDocument.city(), "Ort"),
                        required(addressDocument.country(), "Land"),
                        required(addressDocument.additionalInfo(), "Adresszusatz")));
            }
            contacts.add(contact);
        }

        ContactBook book = new ContactBook();
        book.setContacts(contacts);
        return book;
    }

    private static String required(String value, String field) throws IOException {
        if (value == null) {
            throw new IOException("Im JSON fehlt das Feld „" + field + "“.");
        }
        return value;
    }
}

record ContactBookDocument(List<ContactDocument> contacts) {
}

record ContactDocument(String name, List<String> phoneNumbers, List<AddressDocument> addresses) {
}

record AddressDocument(String street, String houseNumber, String postalCode, String city,
                       String country, String additionalInfo) {
}