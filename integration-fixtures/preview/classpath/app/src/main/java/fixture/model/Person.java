package fixture.model;

public class Person {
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
