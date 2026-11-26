package de.neitzel.contactbook.model;

import java.util.List;
import java.util.Optional;

public record PhoneCountry(String isoCode, String name, String callingCode, String flag,
                           int minNationalDigits, int maxNationalDigits, boolean trunkPrefix) {

    private static final List<PhoneCountry> COUNTRIES = List.of(
            new PhoneCountry("DE", "Deutschland", "49", "🇩🇪", 5, 13, true),
            new PhoneCountry("AT", "Österreich", "43", "🇦🇹", 4, 13, true),
            new PhoneCountry("CH", "Schweiz", "41", "🇨🇭", 6, 12, true));

    public String label() {
        return flag + " " + name + " (+" + callingCode + ")";
    }

    @Override
    public String toString() {
        return label();
    }

    public static List<PhoneCountry> countries() {
        return COUNTRIES;
    }

    public static Optional<PhoneCountry> byIsoCode(String isoCode) {
        return COUNTRIES.stream().filter(country -> country.isoCode.equals(isoCode)).findFirst();
    }

    public static Optional<PhoneCountry> byCallingCode(String callingCode) {
        return COUNTRIES.stream().filter(country -> country.callingCode.equals(callingCode)).findFirst();
    }

    public boolean supportsCanonicalNationalNumber(String nationalNumber) {
        return nationalNumber != null
                && nationalNumber.matches("[0-9]+")
                && nationalNumber.length() >= minNationalDigits
                && nationalNumber.length() <= maxNationalDigits
                && (!trunkPrefix || !nationalNumber.startsWith("0"));
    }
}