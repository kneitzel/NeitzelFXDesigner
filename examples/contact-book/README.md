# Kontaktverwaltung · JavaFX-Einstieg mit NeitzelLib FX

Ein kleines Maven-Projekt für den Einstieg in JavaFX und MVVM. Die Anwendung verwaltet fiktive Kontakte mit Kontaktliste, Auswahl und editierbarem Namen. Das ausführliche [Tutorial](../../docs/user-guide/kontakt-tutorial.md) führt durch Maven-Import, Model/View/ViewModel/Controller, das erste Binding und die IntelliJ-Vorschau.

## Bauen und starten

Voraussetzungen sind `de.neitzel.lib:fx:1.0.6-SNAPSHOT` (für die Tests zusätzlich `fx-test`), JDK 25 und Maven 3.9.11 oder neuer. Der lokale Entwicklungs-Snapshot wird aus dem NeitzelLib-Checkout gebaut; siehe [Baseline und Rebuild](../../docs/runtime/neitzellib-baseline.md). Aus diesem Ordner:

```sh
mvn -version
mvn -B -ntp test
mvn -B -ntp javafx:run
```

Die normale App benötigt weder NeitzelFXDesigner noch dessen Vorschau-Artefakte. Die Daten werden nur im Arbeitsspeicher gehalten und beim nächsten Start durch frische Beispieldaten ersetzt.

## Dem Ablauf folgen

| Datei | Aufgabe |
| --- | --- |
| `src/main/java/de/neitzel/contactbook/Main.java` | Startet JavaFX über `Application.launch`. |
| `ContactBookApp` | Erzeugt das Beispieldatenmodell, `ApplicationContext`, `Scene` und Haupt-View. |
| `model/ContactBook`, `model/Contact` | Einfache JavaBeans ohne JavaFX-Properties. |
| `view/ContactBook.fxml` | Kontaktliste, Aktionen und Binding der Model-Liste. |
| `view/ContactDetails.fxml` | Detail-View mit dem bidirektionalen Namens-Binding. |
| `view/ContactBookController` | Synchronisiert Auswahl und Aktionen; schließt die alte Detail-View beim Wechsel. |
| `src/test/.../ContactBookLoadsTest` | Prüft die echte FXML, Model-Schreibzugriff und Auswahlwechsel. |
| `src/designer/.../ContactBookPreviewProvider` | Optionaler, frischer Vorschauzustand außerhalb des normalen App-Builds. |

`ContactBookApp.sample()` erstellt `Ada Lovelace` und `Grace Hopper`. Das Beispiel enthält vorerst keine Telefon-/Adressfelder und keine Persistenz.

## Optionale Designer-Vorschau

Die Vorschau hängt am Maven-Profil `designer-preview` und der eingecheckten `neitzel-fx-designer.json`. Zuerst müssen die Designer-Worker und die passende lokale Preview-API im NeitzelFXDesigner-Checkout installiert sein. Folge danach dem [Tutorialabschnitt für Plugin und lokale Projektkonfiguration](../../docs/user-guide/kontakt-tutorial.md#4-das-projekt-mit-dem-designer-verbinden). Für den Profil-Build:

```sh
mvn -B -ntp -Pdesigner-preview test
```

Das Profil ergänzt die Vorschau-API mit `test`-Scope und registriert einen Provider mit frischen Models. Es ist nicht erforderlich, um die normale Anwendung zu kompilieren, zu testen oder zu starten.