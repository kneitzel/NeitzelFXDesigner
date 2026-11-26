package fixture.spring.model;

import java.util.ArrayList;
import java.util.List;

public final class Book {
  private String name;
  private Entry featured;
  private List<Entry> entries = new ArrayList<>();

  public static Book sample(String name) {
    var book = new Book();
    book.setName(name);
    var featured = new Entry("Featured");
    featured.setDetail(new Entry("Nested entry"));
    book.setFeatured(featured);
    book.getEntries().add(new Entry("First entry"));
    book.getEntries().add(new Entry("Second entry"));
    return book;
  }

  public String getName() { return name; }

  public void setName(String name) { this.name = name; }

  public Entry getFeatured() { return featured; }

  public void setFeatured(Entry featured) { this.featured = featured; }

  public List<Entry> getEntries() { return entries; }

  public void setEntries(List<Entry> entries) { this.entries = entries; }
}
