package de.neitzel.contactbook.model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PhoneNumber {

    private static final Pattern CANONICAL_NUMBER = Pattern.compile("\\+(\\d{1,3}) ([0-9]+)");

    private String value = "";
    private transient String draftCountryCode = "DE";
    private transient String draftNumber = "";
    private transient String validationError = "";
    private transient Contact owner;
    private transient List<Runnable> validationListeners = new ArrayList<>();

    public PhoneNumber() {
    }

    public PhoneNumber(String value) {
        setValue(value);
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value == null ? "" : value;
    }

    public static boolean isCanonical(String value) {
        Matcher matcher = value == null ? null : CANONICAL_NUMBER.matcher(value);
        if (matcher == null || !matcher.matches()) {
            return false;
        }
        return PhoneCountry.byCallingCode(matcher.group(1))
                .map(country -> country.supportsCanonicalNationalNumber(matcher.group(2)))
                .orElse(false);
    }

    public String draftCountryCode() {
        return draftCountryCode;
    }

    public String draftNumber() {
        return draftNumber;
    }

    public String validationError() {
        return validationError;
    }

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

    public Contact owner() {
        return owner;
    }

    public void owner(Contact owner) {
        this.owner = owner;
    }

    public void addValidationListener(Runnable listener) {
        validationListeners.add(listener);
    }

    public void removeValidationListener(Runnable listener) {
        validationListeners.remove(listener);
    }
}