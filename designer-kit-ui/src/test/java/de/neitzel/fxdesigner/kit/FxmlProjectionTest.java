package de.neitzel.fxdesigner.kit;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FxmlProjectionTest {
  private static final String XML =
      """
      <?neitzel-model app.Person?>
      <?import javafx.scene.layout.VBox?>
      <?import app.Card?>
      <VBox xmlns:fx="http://javafx.com/fxml/1" fx:controller="app.Controller">
      <!-- retained -->
      <fx:define><app.Binding control="card" path="home"/></fx:define>
      <Card fx:id="card" caption="before" prefWidth="310" custom="preserve"/>
      </VBox>
      """;

  @Test
  void patchesOnlySupportedAttributesAndPreservesOriginalMetadata() throws Exception {
    var projection = new FxmlProjection(XML);
    String projected = projection.project();
    assertFalse(projected.contains("app.Controller"));
    assertFalse(projected.contains("app.Card"));
    assertFalse(projected.contains("app.Binding"));
    String restored =
        projection.restore(projected.replace("caption=\"before\"", "caption=\"after\""));
    assertTrue(restored.contains("caption=\"after\""));
    assertTrue(restored.contains("custom=\"preserve\""));
    assertTrue(restored.contains("app.Binding"));
    assertTrue(restored.contains("app.Controller"));
    assertTrue(restored.contains("retained"));
    assertTrue(restored.contains("neitzel-model"));
  }

  @Test
  void editsTheStatusBarBesideAnAttachedMarginWithoutChangingItsXml() throws Exception {
    String source = """
        <?import javafx.scene.layout.*?>
        <?import javafx.geometry.Insets?>
        <?import de.neitzel.fx.view.BindingList?>
        <BorderPane xmlns:fx="http://javafx.com/fxml/1">
          <fx:define><BindingList/></fx:define>
          <bottom><HBox spacing='8'>
            <BorderPane.margin><Insets top='5' right='12' bottom='9' left='12'/></BorderPane.margin>
          </HBox></bottom>
        </BorderPane>
        """;
    var projection = new FxmlProjection(source);
    String projected = projection.project();
    String edited = projection.restore(projected.replace("spacing=\"8\"", "spacing=\"10\""));
    assertEquals(source.replace("spacing='8'", "spacing='10'"), edited);
    assertEquals(source, projection.restore(projected));
  }

  @Test
  void rejectsExternalEntitiesAndExecutableFXML() throws Exception {
    assertThrows(
        Exception.class,
        () -> new FxmlProjection("<!DOCTYPE x SYSTEM 'file:///tmp/private'><VBox/>"));
    assertThrows(
        Exception.class,
        () ->
            new FxmlProjection(
                    "<VBox"
                        + " xmlns:fx=\"http://javafx.com/fxml/1\"><fx:script>evil</fx:script></VBox>")
                .project());
  }

  @Test
  void rejectsStructuralEditsAndSupportsUnnamedComponents() throws Exception {
    var projection = new FxmlProjection(XML);
    String projected = projection.project();
    assertThrows(
        Exception.class,
        () -> projection.restore(projected.replace("fx:id=\"card\"", "fx:id=\"different\"")));
    var anonymous = new FxmlProjection(XML.replace("fx:id=\"card\"", ""));
    String view = anonymous.project();
    assertEquals(XML.replace("fx:id=\"card\"", ""), anonymous.restore(view));
    assertTrue(anonymous.previewText().contains("fx:id=\"__designer_"));
  }

  @Test
  void kitIdentifierRenameUpdatesKnownBindingsInOneSourceTransaction() throws Exception {
    String text =
        XML.replace(
            "<app.Binding control=\"card\" path=\"home\"/>",
            "<de.neitzel.fx.view.BindingList><de.neitzel.fx.view.DirectBinding control=\"card\""
                + " path=\"home\" property=\"model\"/></de.neitzel.fx.view.BindingList>");
    var projection = new FxmlProjection(text);
    String projected = projection.project();
    assertEquals(
        text.replace("fx:id=\"card\"", "fx:id=\"renamed\"")
            .replace("control=\"card\"", "control=\"renamed\""),
        projection.restore(projected.replace("fx:id=\"card\"", "fx:id=\"renamed\"")));
  }

  @Test
  void preservesEveryUnchangedCharacterAndUsesAttributeRanges() throws Exception {
    String text = XML.replace("caption=\"before\"", "caption = 'a &amp; b'").replace("\n", "\r\n");
    var p = new FxmlProjection(text);
    String view = p.project();
    assertEquals(text, p.restore(view));
    assertTrue(p.componentAttribute("card", "caption", "a & b").isEmpty());
    var edits = p.edits(view.replace("caption=\"a &amp; b\"", "caption=\"after\""));
    assertEquals(1, edits.size());
    assertEquals("a &amp; b", text.substring(edits.getFirst().start(), edits.getFirst().end()));
    assertEquals(
        text.replace("a &amp; b", "after"),
        p.restore(view.replace("caption=\"a &amp; b\"", "caption=\"after\"")));
  }

  @Test
  void projectsFullyQualifiedNestedAndAnonymousComponents() throws Exception {
    String text =
        "<?import javafx.scene.layout.VBox?><VBox"
            + " xmlns:fx=\"http://javafx.com/fxml/1\"><VBox><app.Card caption='one'/><app.Card"
            + " caption='two'><opaque value='retained'/></app.Card></VBox></VBox>";
    var p = new FxmlProjection(text);
    String view = p.project();
    assertEquals(2, p.components().size());
    assertEquals(
        text.replace("caption='two'", "caption='changed'"),
        p.restore(view.replace("caption=\"two\"", "caption=\"changed\"")));
    assertTrue(p.previewText().contains("<opaque value='retained'/ >".replace("/ >", "/>")));
    assertEquals(text, p.restore(view));
  }

  @Test
  void fxRootAndUnnamedStandardControlsKeepOriginalDeclarations() throws Exception {
    String text =
        "<?import javafx.scene.layout.VBox?><?import javafx.scene.control.Label?><fx:root"
            + " type='VBox' xmlns:fx='http://javafx.com/fxml/1'"
            + " xmlns='http://javafx.com/javafx/21'><Label text='before'/></fx:root>";
    var p = new FxmlProjection(text);
    assertEquals(
        text.replace("text='before'", "text='after'"),
        p.restore(p.project().replace("text=\"before\"", "text=\"after\"")));
  }

  @Test
  void sourcePropertyEditsEscapeQuotesWithoutTouchingUnknownContent() throws Exception {
    var p = new FxmlProjection(XML);
    p.project();
    var changes = p.componentAttribute("card", "custom", "a\"<&\n");
    assertEquals(1, changes.size());
    assertEquals("a&quot;&lt;&amp;&#10;", changes.getFirst().text());
  }

  @Test
  void preservesAlternatePrefixesCommentsCdataAndQuotedDelimiters() throws Exception {
    String text =
        "<?import javafx.scene.layout.VBox?><?import app.Card?><VBox"
            + " xmlns:f='http://javafx.com/fxml/1'><!-- <Card/> --><f:define><String"
            + " f:id='hidden'><![CDATA[<x/>]]></String></f:define><Card f:id='card' caption = 'a"
            + " &gt; b' custom='&quot;'/></VBox>";
    var p = new FxmlProjection(text);
    String projected = p.project();
    assertEquals(
        text.replace("a &gt; b", "changed"),
        p.restore(projected.replace("caption=\"a &gt; b\"", "caption=\"changed\"")));
  }

  @Test
  void rejectsPropertyReparentingInsteadOfSilentlySavingIt() throws Exception {
    var p =
        new FxmlProjection(
            "<?import javafx.scene.layout.BorderPane?><?import"
                + " javafx.scene.control.Label?><BorderPane"
                + " xmlns:fx='http://javafx.com/fxml/1'><left><Label"
                + " fx:id='label'/></left></BorderPane>");
    String projected = p.project();
    assertThrows(
        Exception.class,
        () -> p.restore(projected.replace("<left>", "<right>").replace("</left>", "</right>")));
  }

  @Test
  void addsAnAttachedConstraintImportWithoutReserializingTheDocument() throws Exception {
    String text =
        "<?xml version='1.0'?>\r\n"
            + "<javafx.scene.layout.AnchorPane xmlns:fx='http://javafx.com/fxml/1'><app.Card"
            + " fx:id='card' caption='same'/></javafx.scene.layout.AnchorPane>";
    var p = new FxmlProjection(text);
    String projected =
        p.project().replace("caption=\"same\"", "caption=\"same\" AnchorPane.leftAnchor=\"12\"");
    String restored = p.restore(projected);
    assertTrue(
        restored.startsWith(
            "<?xml version='1.0'?>\r\n<?import javafx.scene.layout.AnchorPane?>\r\n"));
    assertTrue(restored.contains("caption='same' AnchorPane.leftAnchor=\"12\""));
    assertTrue(restored.endsWith("</javafx.scene.layout.AnchorPane>"));
    var again = new FxmlProjection(restored);
    assertEquals(restored, again.restore(again.project()));
  }
}
