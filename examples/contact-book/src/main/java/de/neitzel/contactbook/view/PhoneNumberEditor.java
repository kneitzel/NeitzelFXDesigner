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

@Singleton
public class PhoneNumberEditor extends VBox implements HasViewModel, AutoCloseable {

    private static final Pattern CANONICAL_NUMBER = Pattern.compile("\\+(\\d{1,3}) ([0-9]+)");
    private static final Pattern NATIONAL_NUMBER = Pattern.compile("[0-9\\s/().-]+");

    private final ObjectProperty<Object> model = new SimpleObjectProperty<>(this, "model");

    @FXML
    private ComboBox<PhoneCountry> countryChoice;

    @FXML
    private TextField nationalNumberField;

    @FXML
    private Label validationLabel;

    @FXML
    private Button removePhoneNumberButton;

    private PhoneNumber phoneNumber;
    private Property<Object> valueAttribute;
    private ChangeListener<Object> valueListener;
    private boolean updatingControls;

    public PhoneNumberEditor() {
    }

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
    public void removePhoneNumber() {
        Contact owner = phoneNumber.owner();
        if (owner != null) {
            owner.removePhoneNumber(phoneNumber);
        }
    }

    @Override
    public void close() {
        if (valueAttribute != null && valueListener != null) {
            valueAttribute.removeListener(valueListener);
        }
    }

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

    private void updateRemoveButton() {
        boolean canRemove = phoneNumber != null && phoneNumber.owner() != null;
        removePhoneNumberButton.setVisible(canRemove);
        removePhoneNumberButton.setManaged(canRemove);
    }

    private record Validation(String nationalNumber, String error) {
    }
}