package de.neitzel.contactbook.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Application model containing the contact list and current selection. */
public class ContactBook {

    /** Creates an instance of {@code ContactBook}. */
    public ContactBook() {}

    /** Ordered contacts in the current document. */
    private List<Contact> contacts = new ArrayList<>();
    /** Contact displayed in the detail editor. */
    private Contact selectedContact;

    /**
     * Returns ordered contacts in the current document.
     *
     * @return ordered contacts in the current document
     */
    public List<Contact> getContacts() {
        return contacts;
    }

    /**
     * Updates the contacts.
     *
     * @param contacts ordered contacts in the current document
     */
    public void setContacts(List<Contact> contacts) {
        this.contacts = Objects.requireNonNull(contacts, "contacts");
    }

    /**
     * Returns contact displayed in the detail editor.
     *
     * @return contact displayed in the detail editor
     */
    public Contact getSelectedContact() {
        return selectedContact;
    }

    /**
     * Updates the selected contact.
     *
     * @param selectedContact contact displayed in the detail editor
     */
    public void setSelectedContact(Contact selectedContact) {
        this.selectedContact = selectedContact;
    }
}