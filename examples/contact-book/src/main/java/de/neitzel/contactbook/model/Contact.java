package de.neitzel.contactbook.model;

import lombok.Getter;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.List;
import java.util.Objects;

/** Contact-book entry owning its editable phone numbers and postal addresses. */
public class Contact {

    /** Name used for lookup or display. */
    @Getter
    private String name = "";
    /** Ordered phone entries belonging to the contact. */
    private ObservableList<PhoneNumber> phoneNumbers = FXCollections.observableArrayList();
    /** Ordered postal addresses belonging to the contact. */
    private ObservableList<Address> addresses = FXCollections.observableArrayList();

    /** Creates an empty contact for editing or deserialization. */
    public Contact() {
    }

    /**
     * Creates contact from name.
     *
     * @param name name used for lookup or display
     */
    public Contact(String name) {
        setName(name);
    }


    /**
     * Updates the name. An absent value is stored as an empty string.
     *
     * @param name name used for lookup or display
     */
    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    /**
     * Returns ordered phone entries belonging to the contact.
     *
     * @return ordered phone entries belonging to the contact
     */
    public List<PhoneNumber> getPhoneNumbers() {
        return phoneNumbers;
    }

    /**
     * Updates the phone numbers.
     *
     * @param phoneNumbers ordered phone entries belonging to the contact
     */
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

    /**
     * Associates the phone entry with this contact and appends it to the observable list.
     *
     * @param number phone entry or numeric value to validate
     */
    public void addPhoneNumber(PhoneNumber number) {
        Objects.requireNonNull(number, "number");
        number.owner(this);
        phoneNumbers.add(number);
    }

    /**
     * Removes the phone entry and clears its owner when present.
     *
     * @param number phone entry or numeric value to validate
     */
    public void removePhoneNumber(PhoneNumber number) {
        if (phoneNumbers.remove(number)) {
            number.owner(null);
        }
    }

    /**
     * Returns ordered postal addresses belonging to the contact.
     *
     * @return ordered postal addresses belonging to the contact
     */
    public List<Address> getAddresses() {
        return addresses;
    }

    /**
     * Updates the addresses.
     *
     * @param addresses ordered postal addresses belonging to the contact
     */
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

    /**
     * Associates the address with this contact and appends it to the observable list.
     *
     * @param address postal address selected for editing
     */
    public void addAddress(Address address) {
        Objects.requireNonNull(address, "address");
        address.owner(this);
        addresses.add(address);
    }

    /**
     * Removes the address and clears its owner when present.
     *
     * @param address postal address selected for editing
     */
    public void removeAddress(Address address) {
        if (addresses.remove(address)) {
            address.owner(null);
        }
    }
}