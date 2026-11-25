package de.neitzel.contactbook;

import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.ContactBook;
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

@Config(basePackage = "de.neitzel.contactbook")
public class ContactBookApp extends Application {

    public static ContactBook sample() {
        ContactBook book = new ContactBook();
        Contact ada = new Contact("Ada Lovelace");
        book.setContacts(new ArrayList<>(List.of(ada, new Contact("Grace Hopper"))));
        book.setSelectedContact(ada);
        return book;
    }

    @Override
    public void start(Stage stage) {
        ApplicationContext services = new ApplicationContext(ContactBookApp.class);
        ViewModelContext models = new ViewModelContext();
        LoadedView view = ViewLoader.load(
                ContactBookController.class.getResource("ContactBook.fxml"), sample(), services, models);
        stage.setTitle("Kontaktverwaltung · NeitzelLib FX");
        stage.setMinWidth(680);
        stage.setMinHeight(420);
        stage.setScene(new Scene(view.getRoot()));
        stage.setOnCloseRequest(event -> models.close());
        stage.show();
    }
}