package de.neitzel.contactbook.view;

import de.neitzel.contactbook.model.Contact;
import de.neitzel.fx.view.ViewModel;

/** View model exposing the selected contact to the detail editor. */
public class ContactDetailsViewModel extends ViewModel {

    /** Contact being edited. */
    private final Contact contact;

    /**
     * Creates contact details view model from model.
     *
     * @param model application model exposed to the view
     */
    public ContactDetailsViewModel(Object model) {
        super(model);
        contact = (Contact) model;
    }

    /**
     * Returns contact being edited.
     *
     * @return contact being edited
     */
    public Contact contact() {
        return contact;
    }
}