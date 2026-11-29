package de.neitzel.contactbook.model;

import lombok.Getter;

/** Postal address with separately editable street, postal code and locality. */
public class Address {

    /** Street name as entered in the address editor. */
    @Getter
    private String street = "";
    /** House number stored separately from the street. */
    @Getter
    private String houseNumber = "";
    /** Postal code retained as text. */
    @Getter
    private String postalCode = "";
    /** City or locality in the postal address. */
    @Getter
    private String city = "";
    /** Country associated with the address or phone entry. */
    @Getter
    private String country = "";
    /** Additional free-form address details. */
    @Getter
    private String additionalInfo = "";
    /** Object responsible for the associated state. */
    private transient Contact owner;

    /** Creates an empty address for editing or deserialization. */
    public Address() {
    }

    /**
     * Creates address from street, house number and postal code.
     *
     * @param street street name as entered in the address editor
     * @param houseNumber house number stored separately from the street
     * @param postalCode postal code retained as text
     * @param city city or locality in the postal address
     * @param country country associated with the address or phone entry
     * @param additionalInfo additional free-form address details
     */
    public Address(String street, String houseNumber, String postalCode, String city,
                   String country, String additionalInfo) {
        setStreet(street);
        setHouseNumber(houseNumber);
        setPostalCode(postalCode);
        setCity(city);
        setCountry(country);
        setAdditionalInfo(additionalInfo);
    }


    /**
     * Updates the street. An absent value is stored as an empty string.
     *
     * @param street street name as entered in the address editor
     */
    public void setStreet(String street) {
        this.street = street == null ? "" : street;
    }


    /**
     * Updates the house number. An absent value is stored as an empty string.
     *
     * @param houseNumber house number stored separately from the street
     */
    public void setHouseNumber(String houseNumber) {
        this.houseNumber = houseNumber == null ? "" : houseNumber;
    }


    /**
     * Updates the postal code. An absent value is stored as an empty string.
     *
     * @param postalCode postal code retained as text
     */
    public void setPostalCode(String postalCode) {
        this.postalCode = postalCode == null ? "" : postalCode;
    }


    /**
     * Updates the city. An absent value is stored as an empty string.
     *
     * @param city city or locality in the postal address
     */
    public void setCity(String city) {
        this.city = city == null ? "" : city;
    }


    /**
     * Updates the country. An absent value is stored as an empty string.
     *
     * @param country country associated with the address or phone entry
     */
    public void setCountry(String country) {
        this.country = country == null ? "" : country;
    }


    /**
     * Updates the additional info. An absent value is stored as an empty string.
     *
     * @param additionalInfo additional free-form address details
     */
    public void setAdditionalInfo(String additionalInfo) {
        this.additionalInfo = additionalInfo == null ? "" : additionalInfo;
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
     * Updates the owner associated with this address.
     *
     * @param owner object responsible for the associated state
     */
    public void owner(Contact owner) {
        this.owner = owner;
    }
}