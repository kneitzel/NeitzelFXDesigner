package de.neitzel.contactbook.view;

import de.neitzel.contactbook.model.Address;
import de.neitzel.contactbook.model.Contact;
import jakarta.inject.Singleton;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;

/** FXML component for editing a postal address belonging to a contact. */
@Singleton
public class AddressEditor extends VBox {

    /** Application model exposed to the view. */
    private final ObjectProperty<Object> boundModel = new SimpleObjectProperty<>(this, "model");

    /** Button used to control remove address button. */
    @FXML
    private Button removeAddressButton;

    /** Postal address selected for editing. */
    private Address address;

    /** Creates an empty address editor. */
    public AddressEditor() {
    }

    /** Completes setup after the FXML loader has injected the controls. */
    @FXML
    public void initialize() {
        removeAddressButton.setVisible(false);
        removeAddressButton.setManaged(false);
        boundModel.addListener((observable, oldModel, newModel) -> {
            address = (Address) newModel;
            updateRemoveButton();
        });
    }

    /**
     * Exposes the observable model property for JavaFX bindings.
     *
     * @return observable model reference used by JavaFX bindings
     */
    public ObjectProperty<Object> modelProperty() {
        return boundModel;
    }

    /**
     * Returns model attached to this component.
     *
     * @return model attached to this component
     */
    public Object getModel() {
        return boundModel.get();
    }

    /**
     * Updates the model.
     *
     * @param model application model exposed to the view
     */
    public void setModel(Object model) {
        boundModel.set(model);
    }

    /** Removes the address from its owning contact. */
    @FXML
    public void removeAddress() {
        Contact owner = address == null ? null : address.owner();
        if (owner != null) {
            owner.removeAddress(address);
        }
    }

    /** Updates the remove action to match the address's current ownership. */
    private void updateRemoveButton() {
        boolean canRemove = address != null && address.owner() != null;
        removeAddressButton.setVisible(canRemove);
        removeAddressButton.setManaged(canRemove);
    }
}