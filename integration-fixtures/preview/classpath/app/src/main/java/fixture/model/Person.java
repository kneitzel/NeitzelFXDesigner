package fixture.model;

public class Person {
  static {
    System.setProperty("fixture.person.initialized", "yes");
  }

  private java.util.List<Address> visits = new java.util.ArrayList<>();

  public java.util.List<Address> getVisits() {
    return visits;
  }

  public void setVisits(java.util.List<Address> value) {
    visits = value;
  }

  private int rank = 7;

  public int getRank() {
    return rank;
  }

  public void setRank(int value) {
    rank = value;
  }

  private String name = "Ada";
  private Address home = new Address();

  public Person() {
    System.setProperty(
        "fixture.models",
        Integer.toString(Integer.parseInt(System.getProperty("fixture.models", "0")) + 1));
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public Address getHome() {
    return home;
  }

  public void setHome(Address home) {
    this.home = home;
  }
}
