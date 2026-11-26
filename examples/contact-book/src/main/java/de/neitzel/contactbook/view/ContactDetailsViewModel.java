package de.neitzel.contactbook.view;

import de.neitzel.contactbook.model.Contact;
import de.neitzel.fx.view.ViewModel;

public class ContactDetailsViewModel extends ViewModel {

    private final Contact contact;

    public ContactDetailsViewModel(Object model) {
        super(model);
        contact = (Contact) model;
    }

    public Contact contact() {
        return contact;
    }
}