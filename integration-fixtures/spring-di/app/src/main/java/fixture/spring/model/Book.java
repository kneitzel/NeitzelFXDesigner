package fixture.spring.model;

import java.util.ArrayList;
import java.util.List;

/** Model supplying the book and entry data used by the Spring preview. */
public final class Book {

  /** Creates an instance of {@code Book}. */
  public Book() {}

  /** Name used for lookup or display. */
  private String name;
  /** Entry selected for prominent display in the fixture. */
  private Entry featured;
  /** Entries retained for book. */
  private List<Entry> entries = new ArrayList<>();

  /**
   * Creates the sample book used in the preview fixture.
   *
   * @param name name used for lookup or display
   * @return the sample book used in the preview fixture
   */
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

  /**
   * Returns name used for lookup or display.
   *
   * @return name used for lookup or display
   */
  public String getName() { return name; }

  /**
   * Updates the name.
   *
   * @param name name used for lookup or display
   */
  public void setName(String name) { this.name = name; }

  /**
   * Returns entry selected for prominent display in the fixture.
   *
   * @return entry selected for prominent display in the fixture
   */
  public Entry getFeatured() { return featured; }

  /**
   * Updates the featured.
   *
   * @param featured entry selected for prominent display in the fixture
   */
  public void setFeatured(Entry featured) { this.featured = featured; }

  /**
   * Returns entries.
   *
   * @return entries
   */
  public List<Entry> getEntries() { return entries; }

  /**
   * Updates the entries.
   *
   * @param entries entries in declaration order
   */
  public void setEntries(List<Entry> entries) { this.entries = entries; }
}
