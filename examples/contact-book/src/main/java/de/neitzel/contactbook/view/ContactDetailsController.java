package de.neitzel.contactbook.view;

import de.neitzel.contactbook.model.Address;
import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.fx.view.HasViewModel;
import de.neitzel.fx.view.ViewModel;
import de.neitzel.fx.view.ViewModelClass;
import jakarta.inject.Singleton;
import javafx.fxml.FXML;

@Singleton
@ViewModelClass(ContactDetailsViewModel.class)
public class ContactDetailsController implements HasViewModel {

    private ContactDetailsViewModel viewModel;

    @Override
    public void setViewModel(ViewModel viewModel) {
        this.viewModel = (ContactDetailsViewModel) viewModel;
    }

    @FXML
    public void addPhoneNumber() {
        viewModel.contact().addPhoneNumber(new PhoneNumber());
    }

    @FXML
    public void addAddress() {
        viewModel.contact().addAddress(new Address());
    }
}