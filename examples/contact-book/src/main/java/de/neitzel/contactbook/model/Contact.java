package de.neitzel.contactbook.model;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.List;
import java.util.Objects;

public class Contact {

    private String name = "";
    private ObservableList<PhoneNumber> phoneNumbers = FXCollections.observableArrayList();
    private ObservableList<Address> addresses = FXCollections.observableArrayList();

    public Contact() {
    }

    public Contact(String name) {
        setName(name);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    public List<PhoneNumber> getPhoneNumbers() {
        return phoneNumbers;
    }

    @SuppressWarnings("unchecked")
    public void setPhoneNumbers(List<PhoneNumber> phoneNumbers) {
        Objects.requireNonNull(phoneNumbers, "phoneNumbers");
        for (PhoneNumber number : this.phoneNumbers) {
            if (!phoneNumbers.contains(number) && number.owner() == this) {
                number.owner(null);
            }
        }
        this.phoneNumbers = phoneNumbers instanceof ObservableList<?> observable
                ? (ObservableList<PhoneNumber>) observable
                : FXCollections.observableArrayList(phoneNumbers);
        this.phoneNumbers.forEach(number -> number.owner(this));
    }

    public void addPhoneNumber(PhoneNumber number) {
        Objects.requireNonNull(number, "number");
        number.owner(this);
        phoneNumbers.add(number);
    }

    public void removePhoneNumber(PhoneNumber number) {
        if (phoneNumbers.remove(number)) {
            number.owner(null);
        }
    }

    public List<Address> getAddresses() {
        return addresses;
    }

    @SuppressWarnings("unchecked")
    public void setAddresses(List<Address> addresses) {
        Objects.requireNonNull(addresses, "addresses");
        for (Address address : this.addresses) {
            if (!addresses.contains(address) && address.owner() == this) {
                address.owner(null);
            }
        }
        this.addresses = addresses instanceof ObservableList<?> observable
                ? (ObservableList<Address>) observable
                : FXCollections.observableArrayList(addresses);
        this.addresses.forEach(address -> address.owner(this));
    }

    public void addAddress(Address address) {
        Objects.requireNonNull(address, "address");
        address.owner(this);
        addresses.add(address);
    }

    public void removeAddress(Address address) {
        if (addresses.remove(address)) {
            address.owner(null);
        }
    }
}