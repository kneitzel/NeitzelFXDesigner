# Kontaktverwaltung · JavaFX-Einstieg mit NeitzelLib FX

Ein kleines Maven-Projekt für den Einstieg in JavaFX und MVVM. Die Anwendung verwaltet Kontakte mit Kontaktliste, editierbarem Namen und wiederholten Telefon- und Adress-Components. Der [Kurzstart](../../docs/user-guide/kontakt-kurzstart.md) führt zur App und zur ersten Vorschau; das [Tutorial](../../docs/user-guide/kontakt-tutorial.md) erklärt Aufbau, Bindings, `Repeat`, Eingabeprüfung und JSON-Persistenz. Die [Designer-Oberfläche](../../docs/user-guide/kontakt-designer.md) ist separat beschrieben.

## Bauen und starten

Voraussetzungen sind `de.neitzel.lib:fx:1.0.6` (für die Tests zusätzlich `fx-test`), JDK 25 und Maven 3.9.11 oder neuer. Die Beispiel-POM bezieht die Bibliothek aus der Gitea Maven-Registry. Die [NeitzelLib-Baseline](../../docs/runtime/neitzellib-baseline.md) dokumentiert die geprüften Artefakte. Aus diesem Ordner:

```sh
mvn -version
mvn -B -ntp test
mvn -B -ntp javafx:run
```

Die normale App benötigt weder NeitzelFXDesigner noch dessen Vorschau-Artefakte. Beim ersten Start ist das Kontaktbuch leer; **Speichern** und **Laden** verwenden standardmäßig `~/.contact-book/contacts.json` (unter macOS also im Benutzerordner). Gültige Telefonnummern werden je Zeile als ein kanonischer String gespeichert; ein ungültiger Entwurf behält den letzten gültigen Wert bei und erscheint in der Übersicht. Adressen lassen sich je Kontakt ergänzen und als eigene Component bearbeiten; auch die Postleitzahl bleibt Text.

## Dem Ablauf folgen

| Datei | Aufgabe |
| --- | --- |
| `src/main/java/de/neitzel/contactbook/Main.java` | Startet JavaFX über `Application.launch`. |
| `ContactBookApp` | Erzeugt das leere Startmodell, `ApplicationContext`, `Scene` und Haupt-View. |
| `storage/ContactBookStorage` | Stellt den Dateispeicher im Anwendungskontext bereit; das JSON enthält nur Kontaktdaten, keine Auswahl oder UI-Entwürfe. |
| `storage/JsonContactBookStore`, `storage/ContactBookJsonCodec` | Prüfen das JSON-Schema und Telefonnummern; Schreibvorgänge ersetzen die Datei atomar. |
| `model/ContactBook`, `model/Contact`, `model/PhoneNumber`, `model/Address` | JavaBeans ohne JavaFX-Properties; Telefonnummern enthalten einen kanonischen Wert sowie flüchtigen Entwurfs-/Fehlerzustand, Adressfelder sind Strings. |
| `view/ContactBook.fxml` | Kontaktliste, Aktionen, globale Telefonnummern-Fehlerübersicht und Binding der Model-Liste. |
| `view/ContactDetails.fxml` | Scrollbare Detail-View, bidirektionales Namens-Binding und `Repeat` für Telefon- und Adress-Components. |
| `view/PhoneNumberEditor.fxml` | Eigenständige `fx:root`-Component mit Länderwahl, nationalem Eingabefeld und Validierungshinweis. |
| `view/PhoneNumberEditor`, `view/ContactDetailsController` | Java koordiniert Telefon-Controls, prüft Beispielregeln und fügt Nummern sowie Adressen am ausgewählten Kontakt hinzu. |
| `view/AddressEditor.fxml` | Eigenständige `fx:root`-Component mit sechs direkten bidirektionalen Feld-Bindings. |
| `view/AddressEditor` | Zeigt die Entfernen-Aktion nur innerhalb eines Kontakts; die sechs Textfelder bindet NeitzelLib direkt. |
| `src/test/.../PhoneNumberEditorTest` | Prüft echte Views, unabhängige Zeilen, Eingabeprüfung, Korrektur, spätes Setzen und Listenaktionen. |
| `src/designer/.../PhoneNumberPreviewProvider` | Eigenständiger frischer Vorschauzustand für die Telefonnummern-Component. |
| `src/test/.../AddressEditorTest` | Prüft echte Views, alle Adressfelder, führende PLZ-Nullen, Listenaktionen und den Kontaktwechsel. |
| `src/designer/.../AddressPreviewProvider` | Eigenständiger frischer Vorschauzustand für die Adress-Component. |
| `src/test/.../JsonContactBookStoreTest`, `ContactBookPersistenceTest` | Prüfen UTF-8-Rundlauf, Datenvalidierung, Dateifehler, UI-Aktionen und Fehler über Kontaktwechsel hinweg. |

`ContactBookApp.sample()` stellt für die Designer-Vorschau `Ada Lovelace` und `Grace Hopper` mit fiktiven Telefonnummern und unterschiedlichen Adressen bereit. Die normale App lädt dagegen die lokale Datei und bleibt ohne gespeicherte Datei leer. `Address.postalCode` ist ein String, damit Werte wie `00123` erhalten bleiben. Die Beispielregeln für Telefonnummern ersetzen keine vollständige nationale Nummernplan-Validierung.

## Optionale Designer-Vorschau

Die Provider dieses Beispiels liefern einen `ApplicationContext` für FX 1.0.6. Beim Wechsel auf den getrennten FX-Entwicklungsstand gilt die [Provider-Migration](../../docs/user-guide/projects.md#use-the-separated-fx-runtime-with-neitzel-di).

Die Vorschau hängt am Maven-Profil `designer-preview` und der eingecheckten `neitzel-fx-designer.json`. Zuerst müssen die Designer-Worker und die passende lokale Preview-API im NeitzelFXDesigner-Checkout installiert sein. Folge danach dem [Tutorialabschnitt für Plugin und lokale Projektkonfiguration](../../docs/user-guide/kontakt-tutorial.md#4-das-projekt-mit-dem-designer-verbinden). Für den Profil-Build:

```sh
mvn -B -ntp -Pdesigner-preview test
```

Das Profil ergänzt die Vorschau-API mit `test`-Scope und registriert Provider mit frischen Models für Kontaktbuch, Telefon und Adresse. Die Kontaktbuch-Vorschau speichert ausschließlich in einem Snapshot der jeweiligen Session; sie liest oder schreibt niemals `~/.contact-book/contacts.json` und startet nach einem Vorschau-Neustart wieder mit den Beispieldaten. Das Profil ist nicht erforderlich, um die normale Anwendung zu kompilieren, zu testen oder zu starten.
## Native application image

Run `mvn clean package` from this directory using JDK 25.0.5.1 or a newer Java 25 maintenance update. The Maven package phase places ContactBook and its Java runtime under `target/app/`. Open `ContactBook.app` on macOS, `ContactBook/ContactBook.exe` on Windows or `ContactBook/bin/ContactBook` on Linux.
