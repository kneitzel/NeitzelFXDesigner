package de.neitzel.contactbook.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ContactBook {

    private List<Contact> contacts = new ArrayList<>();
    private Contact selectedContact;

    public List<Contact> getContacts() {
        return contacts;
    }

    public void setContacts(List<Contact> contacts) {
        this.contacts = Objects.requireNonNull(contacts, "contacts");
    }

    public Contact getSelectedContact() {
        return selectedContact;
    }

    public void setSelectedContact(Contact selectedContact) {
        this.selectedContact = selectedContact;
    }
}