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

/** Converts contact data between the editable model and its JSON storage representation. */
final class ContactBookJsonCodec {

    /** Creates an instance of {@code ContactBookJsonCodec}. */
    ContactBookJsonCodec() {}

    /** Mapper used by contact book JSON codec. */
    private final ObjectMapper mapper = new ObjectMapper(JsonFactory.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build())
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(SerializationFeature.INDENT_OUTPUT);

    /**
     * Encodes the contact data for persistent storage.
     *
     * @param book contact book displayed or persisted
     * @return formatted text
     * @throws IOException if reading or writing the required data fails
     */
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

    /**
     * Deserializes contact records and restores ownership links.
     *
     * @param json JSON input to parse or validate
     * @return decoded contact book
     * @throws IOException if reading or writing the required data fails
     */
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

    /**
     * Rejects an absent field in a serialized contact document.
     *
     * @param value value supplied to the operation
     * @param field field addressed by the declaration
     * @return features the peer must provide
     * @throws IOException if reading or writing the required data fails
     */
    private static String required(String value, String field) throws IOException {
        if (value == null) {
            throw new IOException("Im JSON fehlt das Feld „" + field + "“.");
        }
        return value;
    }
}

/**
 * Persistent representation of the contact-book document.
 *
 * @param contacts ordered contacts in the current document
 */
record ContactBookDocument(List<ContactDocument> contacts) {
}

/**
 * Persistent representation of one contact and its associated entries.
 *
 * @param name name used for lookup or display
 * @param phoneNumbers ordered phone entries belonging to the contact
 * @param addresses ordered postal addresses belonging to the contact
 */
record ContactDocument(String name, List<String> phoneNumbers, List<AddressDocument> addresses) {
}

/**
 * Persistent JSON representation of a contact's postal address.
 *
 * @param street street name as entered in the address editor
 * @param houseNumber house number stored separately from the street
 * @param postalCode postal code retained as text
 * @param city city or locality in the postal address
 * @param country country associated with the address or phone entry
 * @param additionalInfo additional free-form address details
 */
record AddressDocument(String street, String houseNumber, String postalCode, String city,
                       String country, String additionalInfo) {
}