# Kontaktverwaltung · JavaFX-Einstieg mit NeitzelLib FX

Ein kleines Maven-Projekt für den Einstieg in JavaFX und MVVM. Die Anwendung verwaltet Kontakte mit Kontaktliste, editierbarem Namen und wiederholten Telefon- und Adress-Components. Der [Kurzstart](../../docs/user-guide/kontakt-kurzstart.md) führt zur App und zur ersten Vorschau; das [Tutorial](../../docs/user-guide/kontakt-tutorial.md) erklärt Aufbau, Bindings, `Repeat`, Eingabeprüfung und JSON-Persistenz. Die [Designer-Oberfläche](../../docs/user-guide/kontakt-designer.md) ist separat beschrieben.

## Bauen und starten

Voraussetzungen sind `de.neitzel.lib:fx-injection:1.0.8` (für die Tests zusätzlich `fx-test` in derselben Version), JDK 25 und Maven 3.9.11 oder neuer. Die Beispiel-POM bezieht die Bibliothek aus der Gitea Maven-Registry. Die [NeitzelLib-Baseline](../../docs/runtime/neitzellib-baseline.md) dokumentiert die geprüften Artefakte. Aus diesem Ordner:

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
| `ContactBookApp`, `ContactBookViews` | Erzeugen das leere Startmodell, die Scene und die View-Abhängigkeiten für die App. |
| `storage/ContactBookStorage` | Stellt den Dateispeicher für die aktuelle Sitzung bereit; das JSON enthält nur Kontaktdaten, keine Auswahl oder UI-Entwürfe. |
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

Die Provider dieses Beispiels liefern verwaltete `ViewDependencies` für NeitzelLib 1.0.8. Maven lädt die Bibliothek aus der Gitea-Registry.

Die Vorschau hängt am Maven-Profil `designer-preview` und der eingecheckten `neitzel-fx-designer.json`. Zuerst müssen die Designer-Worker und die passende lokale Preview-API im NeitzelFXDesigner-Checkout installiert sein. Folge danach dem [Tutorialabschnitt für Plugin und lokale Projektkonfiguration](../../docs/user-guide/kontakt-tutorial.md#4-das-projekt-mit-dem-designer-verbinden). Für den Profil-Build:

```sh
mvn -B -ntp -Pdesigner-preview test
```

Das Profil ergänzt die Vorschau-API mit `test`-Scope und registriert Provider mit frischen Models für Kontaktbuch, Telefon und Adresse. Die Kontaktbuch-Vorschau speichert ausschließlich in einem Snapshot der jeweiligen Session; sie liest oder schreibt niemals `~/.contact-book/contacts.json` und startet nach einem Vorschau-Neustart wieder mit den Beispieldaten. Das Profil ist nicht erforderlich, um die normale Anwendung zu kompilieren, zu testen oder zu starten.

## JVM-Anwendungspaket

`mvn -B -ntp clean package` erzeugt mit JDK 25.0.5.1 oder einem neueren Java-25-Wartungsupdate ein plattformspezifisches App-Image mit Java-Laufzeit unter `target/app/`. Starte auf macOS `ContactBook.app`, unter Windows `ContactBook/ContactBook.exe` und unter Linux `ContactBook/bin/ContactBook`.

## GraalVM Native Image

Baue dieses Beispiel auf Linux ARM64 mit GraalVM Community 25.6.5.1 als `JAVA_HOME` und auf `PATH`. Unter Debian benötigt der Linker `build-essential zlib1g-dev libgl1-mesa-dev libgtk-3-dev libxtst-dev`. Der Build verwendet OpenJFX 27.0.1 und die passenden StaticFX-Archive. Installiere die Artefakte aus beiden Checkouts in dasselbe lokale Maven-Repository:

- Im NeitzelLib-Checkout (1.0.10) `./mvnw -B -ntp -pl fx-injection,fx-test -am install`
- Im NeitzelFXDesigner-Checkout (0.1.2-SNAPSHOT) `./mvnw -B -ntp -pl designer-maven-plugin -am install`

Baue und starte die Anwendung aus diesem Beispielordner.

```sh
mvn -B -ntp -Pnative-fx clean verify
target/native/contact-book
```

Der Native-Build verwendet dieselben Java-Klassen und FXML-Dateien wie die JVM-Anwendung. Das Profil `native-fx` legt seine Ausgaben in `target/native/` ab. HEBI erfasst die allgemeinen JavaFX-Zugriffe aus FXML. Das Ziel `native-bindings` des Designers ergänzt die Bindings anhand der kompilierten Models. Die Metadaten für die JSON-Records und die dynamischen Service- und Logging-Ressourcen gehören zum nativen Profil. Der ausführbare Build erfolgt in der Phase `verify`. Zur Weitergabe gehören der Launcher und die von Native Image im selben Ordner erzeugten `.so`-Dateien zusammen. **Build and Refresh** verwendet die Ziel-JVM und das Profil `designer-preview` aus `neitzel-fx-designer.json`. Wenn ein Kontext beide Profile auswählt, überspringt der Refresh über `skipNativeBuild` auch die native Toolchain-Prüfung. Für die explizite Erzeugung des Programms prüft Maven Linux ARM64, die GraalVM-Version und die zur OpenJFX-Version passenden Archive. Vorschauklassen und -ressourcen liegen dort in `test-classes` und die Vorschau-API ist eine Testabhängigkeit.

Prüfe das Native Image unter Xvfb mit Python ab 3.11, `xdotool` und dem Standardfont DejaVu Sans:

```sh
xvfb-run -a python3 check-native.py target/native/contact-book --evidence-dir target/native/qualification
```

Der Test bedient die Anwendung in zwei getrennten Prozessen und ergänzt Namen und Straße, die nach dem Neustart in den jeweiligen Eingabefeldern angezeigt werden. Verwende pro Lauf einen neuen Qualifikationsordner. Der Ordner enthält die Startprotokolle, die gespeicherte JSON-Datei nach jedem Prozess, das isolierte Benutzerverzeichnis und SHA-256-Prüfsummen für das Programm und seine Begleitbibliotheken.
