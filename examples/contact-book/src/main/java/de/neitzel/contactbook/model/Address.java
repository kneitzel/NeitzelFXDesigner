package de.neitzel.contactbook.model;

public class Address {

    private String street = "";
    private String houseNumber = "";
    private String postalCode = "";
    private String city = "";
    private String country = "";
    private String additionalInfo = "";
    private transient Contact owner;

    public Address() {
    }

    public Address(String street, String houseNumber, String postalCode, String city,
                   String country, String additionalInfo) {
        setStreet(street);
        setHouseNumber(houseNumber);
        setPostalCode(postalCode);
        setCity(city);
        setCountry(country);
        setAdditionalInfo(additionalInfo);
    }

    public String getStreet() {
        return street;
    }

    public void setStreet(String street) {
        this.street = street == null ? "" : street;
    }

    public String getHouseNumber() {
        return houseNumber;
    }

    public void setHouseNumber(String houseNumber) {
        this.houseNumber = houseNumber == null ? "" : houseNumber;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public void setPostalCode(String postalCode) {
        this.postalCode = postalCode == null ? "" : postalCode;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city == null ? "" : city;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country == null ? "" : country;
    }

    public String getAdditionalInfo() {
        return additionalInfo;
    }

    public void setAdditionalInfo(String additionalInfo) {
        this.additionalInfo = additionalInfo == null ? "" : additionalInfo;
    }

    public Contact owner() {
        return owner;
    }

    public void owner(Contact owner) {
        this.owner = owner;
    }
}