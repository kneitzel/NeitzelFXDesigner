package de.neitzel.contactbook.view;

import de.neitzel.contactbook.model.Contact;
import de.neitzel.contactbook.model.PhoneCountry;
import de.neitzel.contactbook.model.PhoneNumber;
import de.neitzel.fx.view.HasViewModel;
import de.neitzel.fx.view.ViewModel;
import jakarta.inject.Singleton;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.Property;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** FXML component that splits an international phone number into country and national input. */
@Singleton
public class PhoneNumberEditor extends VBox implements HasViewModel, AutoCloseable {

    /** Canonical number used by phone number editor. */
    private static final Pattern CANONICAL_NUMBER = Pattern.compile("\\+(\\d{1,3}) ([0-9]+)");
    /** National number used by phone number editor. */
    private static final Pattern NATIONAL_NUMBER = Pattern.compile("[0-9\\s/().-]+");

    /** Application model exposed to the view. */
    private final ObjectProperty<Object> boundModel = new SimpleObjectProperty<>(this, "model");

    /** Combo box used to edit country choice. */
    @FXML
    private ComboBox<PhoneCountry> countryChoice;

    /** Text field used to edit national number field. */
    @FXML
    private TextField nationalNumberField;

    /** Label used to display validation label. */
    @FXML
    private Label validationLabel;

    /** Button used to control remove phone number button. */
    @FXML
    private Button removePhoneNumberButton;

    /** Phone number used by phone number editor. */
    private PhoneNumber phoneNumber;
    /** Value attribute used by phone number editor. */
    private Property<Object> valueAttribute;
    /** Value listener used by phone number editor. */
    private ChangeListener<Object> valueListener;
    /** Whether updating controls applies. */
    private boolean updatingControls;

    /** Creates an empty phone number editor. */
    public PhoneNumberEditor() {
    }

    /** Completes setup after the FXML loader has injected the controls. */
    @FXML
    public void initialize() {
        countryChoice.getItems().setAll(PhoneCountry.countries());
        StringConverter<PhoneCountry> labels = new StringConverter<>() {
            @Override
            public String toString(PhoneCountry country) {
                return country == null ? "" : country.label();
            }

            @Override
            public PhoneCountry fromString(String value) {
                return countryChoice.getItems().stream()
                        .filter(country -> country.label().equals(value))
                        .findFirst().orElse(null);
            }
        };
        countryChoice.setConverter(labels);
        countryChoice.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(PhoneCountry country, boolean empty) {
                super.updateItem(country, empty);
                setText(empty || country == null ? null : country.label());
            }
        });
        countryChoice.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(PhoneCountry country, boolean empty) {
                super.updateItem(country, empty);
                setText(empty || country == null ? null : country.label());
            }
        });
        countryChoice.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (!updatingControls && newValue != null) {
                validateAndStore();
            }
        });
        nationalNumberField.textProperty().addListener((observable, oldValue, newValue) -> {
            if (!updatingControls) {
                validateAndStore();
            }
        });
        removePhoneNumberButton.setVisible(false);
        removePhoneNumberButton.setManaged(false);
    }

    /** {@inheritDoc} */
    @Override
    public void setViewModel(ViewModel viewModel) {
        phoneNumber = (PhoneNumber) getModel();
        @SuppressWarnings("unchecked")
        Property<Object> value = (Property<Object>) viewModel.property("value");
        valueAttribute = value;
        valueListener = (observable, oldValue, newValue) -> showValue((String) newValue);
        valueAttribute.addListener(valueListener);
        updateRemoveButton();

        if (!phoneNumber.validationError().isBlank() || phoneNumber.getValue().isBlank()) {
            showDraft();
        } else {
            showValue(phoneNumber.getValue());
        }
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

    /** Removes the current phone entry from its owning contact. */
    @FXML
    public void removePhoneNumber() {
        Contact owner = phoneNumber.owner();
        if (owner != null) {
            owner.removePhoneNumber(phoneNumber);
        }
    }

    /** {@inheritDoc} */
    @Override
    public void close() {
        if (valueAttribute != null && valueListener != null) {
            valueAttribute.removeListener(valueListener);
        }
    }

    /** Restores the in-progress number and country selection in the controls. */
    private void showDraft() {
        PhoneCountry country = PhoneCountry.byIsoCode(phoneNumber.draftCountryCode())
                .orElse(PhoneCountry.countries().getFirst());
        updatingControls = true;
        try {
            countryChoice.setValue(country);
            nationalNumberField.setText(phoneNumber.draftNumber());
            validationLabel.setText(phoneNumber.validationError());
        } finally {
            updatingControls = false;
        }
        if (phoneNumber.validationError().isBlank()) {
            validateAndStore();
        }
    }

    /**
     * Displays the stored phone value using the country and number controls.
     *
     * @param value value supplied to the operation
     */
    private void showValue(String value) {
        Matcher matcher = value == null ? null : CANONICAL_NUMBER.matcher(value);
        if (matcher == null || !matcher.matches()) {
            String error = "Die gespeicherte Nummer hat kein gültiges Format.";
            phoneNumber.rememberDraft(phoneNumber.draftCountryCode(), phoneNumber.draftNumber(), error);
            validationLabel.setText(error);
            return;
        }
        PhoneCountry country = PhoneCountry.byCallingCode(matcher.group(1)).orElse(null);
        if (country == null) {
            String error = "Diese Ländervorwahl ist in der Beispielauswahl nicht enthalten.";
            phoneNumber.rememberDraft(phoneNumber.draftCountryCode(), matcher.group(2), error);
            validationLabel.setText(error);
            return;
        }
        String national = matcher.group(2);
        String error = canonicalNumberError(country, national);
        if (error != null) {
            setControls(country, national, error);
            phoneNumber.rememberDraft(country.isoCode(), national, error);
            return;
        }
        setControls(country, national, "");
        phoneNumber.rememberDraft(country.isoCode(), national, "");
    }

    /** Retains invalid draft text or stores a validated canonical number. */
    private void validateAndStore() {
        PhoneCountry country = countryChoice.getValue();
        if (country == null) {
            return;
        }
        Validation validation = validate(country, nationalNumberField.getText());
        String error = validation.error() == null ? "" : validation.error();
        phoneNumber.rememberDraft(country.isoCode(), nationalNumberField.getText(), error);
        validationLabel.setText(error);
        if (error.isEmpty()) {
            valueAttribute.setValue("+" + country.callingCode() + " " + validation.nationalNumber());
        }
    }

    /**
     * Checks the selected country and the entered national number.
     *
     * @param country country associated with the address or phone entry
     * @param input data presented for parsing or validation
     * @return validation produced by the phone number editor operation
     */
    private static Validation validate(PhoneCountry country, String input) {
        if (input == null || input.isBlank()) {
            return new Validation(null, "Bitte gib eine Telefonnummer ein.");
        }
        if (!NATIONAL_NUMBER.matcher(input).matches()) {
            return new Validation(null, "Verwende nur Ziffern, Leerzeichen, /, Klammern oder Bindestriche.");
        }
        String digits = input.replaceAll("[^0-9]", "");
        if (country.trunkPrefix() && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        if (digits.length() < country.minNationalDigits()) {
            return new Validation(null, "Die Telefonnummer ist zu kurz.");
        }
        if (digits.length() > country.maxNationalDigits()) {
            return new Validation(null, "Die Telefonnummer ist zu lang.");
        }
        return new Validation(digits, null);
    }

    /**
     * Explains why a number cannot be stored in canonical form.
     *
     * @param country country associated with the address or phone entry
     * @param nationalNumber national portion without the international dialing prefix
     * @return text produced for phone number editor
     */
    private static String canonicalNumberError(PhoneCountry country, String nationalNumber) {
        if (country.supportsCanonicalNationalNumber(nationalNumber)) {
            return null;
        }
        if (country.trunkPrefix() && nationalNumber.startsWith("0")) {
            return "Die gespeicherte Nummer darf keine nationale Amtsnull enthalten.";
        }
        if (nationalNumber.length() < country.minNationalDigits()) {
            return "Die gespeicherte Telefonnummer ist zu kurz.";
        }
        if (nationalNumber.length() > country.maxNationalDigits()) {
            return "Die gespeicherte Telefonnummer ist zu lang.";
        }
        return null;
    }

    /**
     * Updates the controls.
     *
     * @param country country associated with the address or phone entry
     * @param national national phone number as entered by the user
     * @param error cause or diagnostic describing the failure
     */
    private void setControls(PhoneCountry country, String national, String error) {
        updatingControls = true;
        try {
            countryChoice.setValue(country);
            nationalNumberField.setText(national);
            validationLabel.setText(error);
        } finally {
            updatingControls = false;
        }
    }

    /** Updates the remove action according to entry ownership. */
    private void updateRemoveButton() {
        boolean canRemove = phoneNumber != null && phoneNumber.owner() != null;
        removePhoneNumberButton.setVisible(canRemove);
        removePhoneNumberButton.setManaged(canRemove);
    }

    /**
     * Validation for phone number editor carrying national number and error.
     *
     * @param nationalNumber national portion without the international dialing prefix
     * @param error cause or diagnostic describing the failure
     */
    private record Validation(String nationalNumber, String error) {
    }
}