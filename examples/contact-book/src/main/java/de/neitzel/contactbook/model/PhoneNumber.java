package de.neitzel.contactbook.model;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Editable phone entry retaining draft input and validation feedback. */
public class PhoneNumber {

    /** Canonical number used by phone number. */
    private static final Pattern CANONICAL_NUMBER = Pattern.compile("\\+(\\d{1,3}) ([0-9]+)");

    /** Value supplied to the operation. */
    @Getter
    private String value = "";
    /** Country code retained while editing the phone number. */
    private transient String draftCountryCode = "DE";
    /** Uncommitted national number from the phone editor. */
    private transient String draftNumber = "";
    /** Validation feedback for the current input. */
    private transient String validationError = "";
    /** Object responsible for the associated state. */
    private transient Contact owner;
    /** Validation listeners retained for phone number. */
    private transient List<Runnable> validationListeners = new ArrayList<>();

    /** Creates an empty phone number for editing or deserialization. */
    public PhoneNumber() {
    }

    /**
     * Creates phone number from value.
     *
     * @param value value supplied to the operation
     */
    public PhoneNumber(String value) {
        setValue(value);
    }


    /**
     * Updates the value. An absent value is stored as an empty string.
     *
     * @param value new value value
     */
    public void setValue(String value) {
        this.value = value == null ? "" : value;
    }

    /**
     * Checks that the international number has a supported calling code and valid national form.
     *
     * @param value value supplied to the operation
     * @return whether the value is a supported canonical international number
     */
    public static boolean isCanonical(String value) {
        Matcher matcher = value == null ? null : CANONICAL_NUMBER.matcher(value);
        if (matcher == null || !matcher.matches()) {
            return false;
        }
        return PhoneCountry.byCallingCode(matcher.group(1))
                .map(country -> country.supportsCanonicalNationalNumber(matcher.group(2)))
                .orElse(false);
    }

    /**
     * Reads the country selection retained during phone editing.
     *
     * @return country code retained while editing the phone number
     */
    public String draftCountryCode() {
        return draftCountryCode;
    }

    /**
     * Reads the editable phone text before canonicalization.
     *
     * @return uncommitted national number from the phone editor
     */
    public String draftNumber() {
        return draftNumber;
    }

    /**
     * Reads validation feedback for the current phone input.
     *
     * @return validation feedback for the current input
     */
    public String validationError() {
        return validationError;
    }

    /**
     * Retains the editor's country choice and text while validation is pending.
     *
     * @param countryCode country selection used to interpret the phone number
     * @param number phone entry or numeric value to validate
     * @param error cause or diagnostic describing the failure
     */
    public void rememberDraft(String countryCode, String number, String error) {
        draftCountryCode = countryCode;
        draftNumber = number;
        String oldError = validationError;
        validationError = error;
        if (!oldError.equals(error)) {
            for (Runnable listener : List.copyOf(validationListeners)) {
                listener.run();
            }
        }
    }

    /**
     * Returns object responsible for the associated state.
     *
     * @return object responsible for the associated state
     */
    public Contact owner() {
        return owner;
    }

    /**
     * Updates the owner associated with this phone number.
     *
     * @param owner object responsible for the associated state
     */
    public void owner(Contact owner) {
        this.owner = owner;
    }

    /**
     * Registers a callback for changes to the phone validation state.
     *
     * @param listener callback notified when the observed state changes
     */
    public void addValidationListener(Runnable listener) {
        validationListeners.add(listener);
    }

    /**
     * Unregisters the callback from phone validation updates.
     *
     * @param listener callback notified when the observed state changes
     */
    public void removeValidationListener(Runnable listener) {
        validationListeners.remove(listener);
    }
}