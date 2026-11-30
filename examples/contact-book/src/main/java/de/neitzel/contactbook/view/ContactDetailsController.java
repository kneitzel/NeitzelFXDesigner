package de.neitzel.contactbook.view;

import de.neitzel.contactbook.model.Address;
import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.fx.view.HasViewModel;
import de.neitzel.fx.view.ViewModel;
import de.neitzel.fx.view.ViewModelClass;
import jakarta.inject.Singleton;
import javafx.fxml.FXML;

/** Coordinates editing of the selected contact and its owned entries. */
@Singleton
@ViewModelClass(ContactDetailsViewModel.class)
public class ContactDetailsController implements HasViewModel {

    /** Creates an instance of {@code ContactDetailsController}. */
    public ContactDetailsController() {}

    /** View model supplying observable attributes and commands. */
    private ContactDetailsViewModel viewModel;

    /** {@inheritDoc} */
    @Override
    public void setViewModel(ViewModel viewModel) {
        this.viewModel = (ContactDetailsViewModel) viewModel;
    }

    /** Adds an empty phone entry to the contact being edited. */
    @FXML
    public void addPhoneNumber() {
        viewModel.contact().addPhoneNumber(new PhoneNumber());
    }

    /** Adds an empty postal address to the contact being edited. */
    @FXML
    public void addAddress() {
        viewModel.contact().addAddress(new Address());
    }
}