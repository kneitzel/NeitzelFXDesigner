package fixture.spring.model;

public final class Entry {
  private String name;
  private Entry detail;

  public Entry(String name) {
    this.name = name;
  }

  public String getName() { return name; }

  public void setName(String name) { this.name = name; }

  public Entry getDetail() { return detail; }

  public void setDetail(Entry detail) { this.detail = detail; }
}
