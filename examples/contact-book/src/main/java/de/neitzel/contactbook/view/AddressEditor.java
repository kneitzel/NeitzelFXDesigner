package de.neitzel.contactbook.view;

import de.neitzel.contactbook.model.Address;
import de.neitzel.contactbook.model.Contact;
import jakarta.inject.Singleton;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;

@Singleton
public class AddressEditor extends VBox {

    private final ObjectProperty<Object> model = new SimpleObjectProperty<>(this, "model");

    @FXML
    private Button removeAddressButton;

    private Address address;

    public AddressEditor() {
    }

    @FXML
    public void initialize() {
        removeAddressButton.setVisible(false);
        removeAddressButton.setManaged(false);
        model.addListener((observable, oldModel, newModel) -> {
            address = (Address) newModel;
            updateRemoveButton();
        });
    }

    public ObjectProperty<Object> modelProperty() {
        return model;
    }

    public Object getModel() {
        return model.get();
    }

    public void setModel(Object model) {
        this.model.set(model);
    }

    @FXML
    public void removeAddress() {
        Contact owner = address == null ? null : address.owner();
        if (owner != null) {
            owner.removeAddress(address);
        }
    }

    private void updateRemoveButton() {
        boolean canRemove = address != null && address.owner() != null;
        removeAddressButton.setVisible(canRemove);
        removeAddressButton.setManaged(canRemove);
    }
}