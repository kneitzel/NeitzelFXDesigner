package fixture.model;

public class GeneratedPerson {
  static {
    System.setProperty("fixture.generated.initialized", "yes");
  }

  private String name = "Generated sample";
  private GeneratedAddress home = new GeneratedAddress();
  private java.util.List<GeneratedAddress> visits = new java.util.ArrayList<>();

  public String getName() {
    return name;
  }

  public void setName(String v) {
    name = v;
  }

  public GeneratedAddress getHome() {
    return home;
  }

  public void setHome(GeneratedAddress v) {
    home = v;
  }

  public java.util.List<GeneratedAddress> getVisits() {
    return visits;
  }

  public void setVisits(java.util.List<GeneratedAddress> v) {
    visits = v;
  }
}
