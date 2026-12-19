package de.neitzel.contactbook;

import us.hebi.graalvm.reachability.annotations.ReachableFxResources;

/** Registers the JavaFX controls and properties used in the contact-book FXML resources. */
@ReachableFxResources(value = "/de/neitzel/contactbook/view/*.fxml", condition = Object.class)
final class ContactBookFxml {
    /** Compile-time metadata anchor. */
    private ContactBookFxml() {}
}
