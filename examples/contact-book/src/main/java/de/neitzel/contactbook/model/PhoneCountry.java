package de.neitzel.contactbook.model;

import java.util.List;
import java.util.Optional;

/**
 * Supported country, its calling code and the rules for a canonical national number.
 *
 * @param isoCode ISO country code used for lookup
 * @param name name used for lookup or display
 * @param callingCode international dialing prefix without the national number
 * @param flag flag displayed beside the country name
 * @param minNationalDigits smallest valid number of national subscriber digits
 * @param maxNationalDigits largest valid number of national subscriber digits
 * @param trunkPrefix whether trunk prefix applies
 */
public record PhoneCountry(String isoCode, String name, String callingCode, String flag,
                           int minNationalDigits, int maxNationalDigits, boolean trunkPrefix) {

    /** Countries retained for phone country. */
    private static final List<PhoneCountry> COUNTRIES = List.of(
            new PhoneCountry("DE", "Deutschland", "49", "🇩🇪", 5, 13, true),
            new PhoneCountry("AT", "Österreich", "43", "🇦🇹", 4, 13, true),
            new PhoneCountry("CH", "Schweiz", "41", "🇨🇭", 6, 12, true));

    /**
     * Formats the country and calling code for the editor's choice control.
     *
     * @return label shown to the user
     */
    public String label() {
        return flag + " " + name + " (+" + callingCode + ")";
    }

    /** {@inheritDoc} */
    @Override
    public String toString() {
        return label();
    }

    /**
     * Returns countries.
     *
     * @return countries
     */
    public static List<PhoneCountry> countries() {
        return COUNTRIES;
    }

    /**
     * Looks up a supported country by its ISO identifier.
     *
     * @param isoCode ISO country code used for lookup
     * @return matching phone country, when available
     */
    public static Optional<PhoneCountry> byIsoCode(String isoCode) {
        return COUNTRIES.stream().filter(country -> country.isoCode.equals(isoCode)).findFirst();
    }

    /**
     * Looks up a supported country by its international calling code.
     *
     * @param callingCode international dialing prefix without the national number
     * @return matching phone country, when available
     */
    public static Optional<PhoneCountry> byCallingCode(String callingCode) {
        return COUNTRIES.stream().filter(country -> country.callingCode.equals(callingCode)).findFirst();
    }

    /**
     * Checks whether the national number follows this country's canonical format.
     *
     * @param nationalNumber national portion without the international dialing prefix
     * @return whether the supports canonical national number condition holds
     */
    public boolean supportsCanonicalNationalNumber(String nationalNumber) {
        return nationalNumber != null
                && nationalNumber.matches("[0-9]+")
                && nationalNumber.length() >= minNationalDigits
                && nationalNumber.length() <= maxNationalDigits
                && (!trunkPrefix || !nationalNumber.startsWith("0"));
    }
}