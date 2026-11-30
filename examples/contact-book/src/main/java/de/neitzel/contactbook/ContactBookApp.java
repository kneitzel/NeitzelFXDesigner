package de.neitzel.contactbook;

import de.neitzel.contactbook.model.Address;
import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.ContactBook;
import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.contactbook.view.ContactBookController;
import de.neitzel.fx.view.LoadedView;
import de.neitzel.fx.view.ViewLoader;
import de.neitzel.fx.view.ViewModelContext;
import de.neitzel.injection.ApplicationContext;
import de.neitzel.injection.annotation.Config;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.List;

/** JavaFX application that loads the contact list and its editors through NeitzelLib. */
@Config(basePackage = "de.neitzel.contactbook")
public class ContactBookApp extends Application {

    /** Creates an instance of {@code ContactBookApp}. */
    public ContactBookApp() {}

    /**
     * Supplies the example contacts for the application.
     *
     * @return the example contacts for the application
     */
    public static ContactBook sample() {
        ContactBook book = new ContactBook();
        Contact ada = new Contact("Ada Lovelace");
        ada.addPhoneNumber(new PhoneNumber("+49 301234567"));
        ada.addPhoneNumber(new PhoneNumber("+43 12345678"));
        ada.addAddress(new Address("12 Analytical Engine Way", "4B", "00123", "London",
                "Vereinigtes Königreich", "Hinterhaus"));
        ada.addAddress(new Address("Musterstraße", "22", "01234", "Dresden", "Deutschland", ""));
        Contact grace = new Contact("Grace Hopper");
        grace.addPhoneNumber(new PhoneNumber("+41 446681818"));
        grace.addAddress(new Address("1600 Amphitheatre Parkway", "1", "94043", "Mountain View", "USA", ""));
        book.setContacts(new ArrayList<>(List.of(ada, grace)));
        book.setSelectedContact(ada);
        return book;
    }

    /** {@inheritDoc} */
    @Override
    public void start(Stage stage) {
        ApplicationContext services = new ApplicationContext(ContactBookApp.class);
        ViewModelContext models = new ViewModelContext();
        LoadedView view = ViewLoader.loadWithDependencies(
                ContactBookController.class.getResource("ContactBook.fxml"), new ContactBook(), ContactBookViews.dependencies(services), models);
        stage.setTitle("Kontaktverwaltung · NeitzelLib FX");
        stage.setMinWidth(680);
        stage.setMinHeight(420);
        stage.setScene(new Scene(view.getRoot()));
        stage.setOnCloseRequest(event -> models.close());
        stage.show();
    }
}