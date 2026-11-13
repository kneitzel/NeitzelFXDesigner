package de.neitzel.fxdesigner.kit;

import static org.junit.jupiter.api.Assertions.*;

import de.neitzel.fxdesigner.contracts.*;
import java.net.URI;
import java.util.*;
import org.junit.jupiter.api.Test;

class DirectBindingDocumentTest {
  private static final String P = "de.neitzel.fx.view.";
  private static final DirectBindingDocument.Values VALUE =
      new DirectBindingDocument.Values("label", "text", "name", "view", "");

  private String apply(String text, List<EditBatch.Replacement> edits) throws Exception {
    String result =
        new EditBatch(7, "binding", edits)
            .applyTo(new DocumentSnapshot(URI.create("file:///test.fxml"), 7, text, true, false));
    new DirectBindingDocument(result);
    return result;
  }

  @Test
  void createsRequiredContainersWithoutSerializingTheDocument() throws Exception {
    for (String root :
        List.of(
            "<VBox/>",
            "<VBox xmlns:fx='urn:other'/>",
            "<VBox><!-- untouched -->\r\n</VBox>",
            "<VBox xmlns:f='http://javafx.com/fxml/1'><f:define/></VBox>",
            "<VBox xmlns:f='http://javafx.com/fxml/1'><f:define><"
                + P
                + "BindingList/></f:define></VBox>")) {
      String text = "<?neitzel-model app.Person?>\n" + root;
      var doc = new DirectBindingDocument(text);
      String result = apply(text, doc.write(null, VALUE, false));
      var created = new DirectBindingDocument(result);
      assertEquals(1, created.entries.size());
      assertEquals(VALUE, created.entries.getFirst().values());
      assertTrue(result.startsWith("<?neitzel-model app.Person?>\n"));
      assertFalse(result.contains("<?import"));
      if (text.contains("untouched")) assertTrue(result.contains("<!-- untouched -->\r\n"));
      if (text.contains("urn:other"))
        assertTrue(result.contains("xmlns:fx1=\"http://javafx.com/fxml/1\""));
    }
  }

  private String existing() {
    return "<?neitzel-model app.Person?>\n"
        + "<?import de.neitzel.fx.view.*?>\n"
        + "<VBox xmlns:fx='http://javafx.com/fxml/1'><!-- before"
        + " --><fx:define><BindingList><!-- preserve --><DirectBinding control = 'label'"
        + " property='text' path = 'name' direction='view' converter='app.Old'"
        + " custom='untouched'/><!-- after --><app.Unknown"
        + " value='keep'/></BindingList></fx:define><Label fx:id='label'/></VBox>";
  }

  @Test
  void changesOnlyRequestedAttributeRangesAndRetainsUnknownContent() throws Exception {
    String text = existing();
    var doc = new DirectBindingDocument(text);
    int index = doc.entries.getFirst().index();
    var value = new DirectBindingDocument.Values("label", "text", "home.street", "both", "app.New");
    String updated = apply(text, doc.write(index, value, false));
    assertEquals(
        text.replace("path = 'name'", "path = 'home.street'")
            .replace("direction='view'", "direction='both'")
            .replace("converter='app.Old'", "converter='app.New'"),
        updated);
    assertTrue(new DirectBindingDocument(updated).write(index, value, false).isEmpty());
    String escaped =
        apply(
            text,
            doc.write(
                index,
                new DirectBindingDocument.Values("label", "text", "a'&<", "view", ""),
                false));
    assertEquals("a'&<", new DirectBindingDocument(escaped).entries.getFirst().values().path());
    assertFalse(escaped.contains("converter='app.Old'"));
    assertFalse(new DirectBindingDocument(escaped).errors().isEmpty());
  }

  @Test
  void removesOnlyTheSelectedElementIncludingPairedTags() throws Exception {
    String text =
        existing()
            .replace("custom='untouched'/>", "custom='untouched'><!-- inner --></DirectBinding>");
    var doc = new DirectBindingDocument(text);
    var tag = doc.source.tags.get(doc.entries.getFirst().index());
    String result = apply(text, doc.remove(doc.entries.getFirst().index()));
    assertEquals(text.substring(0, tag.start()) + text.substring(tag.end()), result);
    assertTrue(result.contains("<!-- preserve --><!-- after -->"));
    assertTrue(result.contains("app.Unknown"));
  }

  @Test
  void replacesAllConflictingDirectAndComputedBindingsAtomically() throws Exception {
    String text =
        existing()
            .replace(
                "<!-- after -->",
                "<ComputedBinding control='label' property='text' method='#caption'/><!-- after"
                    + " -->");
    var doc = new DirectBindingDocument(text);
    assertTrue(doc.errors().stream().anyMatch(s -> s.contains("Duplicate")));
    assertThrows(DirectBindingDocument.Conflict.class, () -> doc.write(null, VALUE, false));
    String replaced = apply(text, doc.write(null, VALUE, true));
    var parsed = new DirectBindingDocument(replaced);
    assertEquals(1, parsed.entries.size());
    assertFalse(replaced.contains("<ComputedBinding"));
    assertTrue(parsed.errors().isEmpty());
    assertTrue(replaced.contains("app.Unknown"));
  }

  @Test
  void supportsExplicitElementsWrapperAndRefusesNestedPropertyEdits() throws Exception {
    String text =
        "<?import de.neitzel.fx.view.*?><VBox"
            + " xmlns:fx='http://javafx.com/fxml/1'><fx:define><BindingList><elements><DirectBinding"
            + " control='label'><property>text</property></DirectBinding></elements></BindingList></fx:define></VBox>";
    var doc = new DirectBindingDocument(text);
    assertFalse(doc.entries.getFirst().editable());
    assertThrows(
        IllegalArgumentException.class,
        () -> doc.write(doc.entries.getFirst().index(), VALUE, false));
    String result =
        apply(
            text,
            doc.write(
                null,
                new DirectBindingDocument.Values("other", "text", "name", "view", ""),
                false));
    assertEquals(2, new DirectBindingDocument(result).entries.size());
  }

  @Test
  void usesOnlyTheLibraryDeclarationsAndRejectsMalformedXml() throws Exception {
    String text =
        existing().replace("<?import de.neitzel.fx.view.*?>", "<?import app.DirectBinding?>");
    assertTrue(new DirectBindingDocument(text).entries.isEmpty());
    assertThrows(Exception.class, () -> new DirectBindingDocument("<VBox>"));
    assertThrows(
        Exception.class,
        () -> new DirectBindingDocument("<!DOCTYPE x SYSTEM 'file:///etc/passwd'><x/>"));
  }
}
