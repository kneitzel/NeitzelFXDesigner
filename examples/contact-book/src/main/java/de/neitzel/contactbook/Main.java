package de.neitzel.contactbook;

import javafx.application.Application;

/** Plain launcher that starts the contact book with the system's JavaFX application lifecycle. */
public final class Main {

    /** Prevents instantiation of the static main helpers. */
    private Main() {
    }

    /**
     * Starts the contact-book JavaFX application with the supplied arguments.
     *
     * @param args arguments passed by the launcher
     */
    public static void main(String[] args) {
        Application.launch(ContactBookApp.class, args);
    }
}