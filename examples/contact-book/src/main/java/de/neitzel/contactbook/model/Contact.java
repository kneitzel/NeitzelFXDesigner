package de.neitzel.contactbook.model;

public class Contact {

    private String name = "";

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
}