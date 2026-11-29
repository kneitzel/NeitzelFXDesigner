# JavaFX-Einstieg: Kontaktverwaltung mit NeitzelLib FX

Dieses Tutorial verwendet das eigenständige Beispiel unter [`examples/contact-book`](../../examples/contact-book/README.md). Es beginnt mit einer lauffähigen JavaFX-Anwendung und zeigt anschließend, wie dieselbe FXML-View mit echten NeitzelLib-Bindings und wiederverwendbaren Components im IntelliJ-Designer geöffnet und interaktiv ausprobiert wird. Die normale App speichert das Kontaktbuch lokal als JSON; die Designer-Vorschau hält ihre Beispieldaten ausschließlich in einem sitzungslokalen Snapshot.

[Kurzstart](kontakt-kurzstart.md) · [Bebilderter Rundgang zur Designer-Oberfläche](kontakt-designer.md)

## 1. Voraussetzungen und Versionen

Die überprüfte Ausgangskombination für dieses Beispiel ist:

| Teil | Version / Rolle |
| --- | --- |
| JDK für Build und App | JDK 25 |
| Maven | 3.9.11 oder neuer |
| JavaFX der Anwendung | 27.0.1.1 |
| NeitzelLib FX | `1.0.6`, aus der Gitea Maven-Registry |
| IntelliJ-Plugin | NeitzelFXDesigner `0.1.2-SNAPSHOT`, lokal gebaut |
| IntelliJ-Host | SDK `263.7307.200` auf macOS; JavaFX 27.0.1.1 und Scene Builder Kit 26 im Host |

Die JDK-/JavaFX-Version der Anwendung ist unabhängig vom JavaFX-Toolkit des IntelliJ-Prozesses. Anwendungs- und Vorschau-Code läuft im Zielprozess. Die Kombination wurde mit dem aufgeführten IntelliJ SDK auf macOS geprüft. Die zugehörigen Quellstände und Artefaktgrenzen stehen in der [NeitzelLib-Baseline](../runtime/neitzellib-baseline.md).

Dieses Tutorial nutzt die FX-1.0.6-Loader mit `ApplicationContext`. Für eine eigene Anwendung auf dem getrennten Entwicklungsstand gilt die [Provider-Migration](projects.md#use-the-separated-fx-runtime-with-neitzel-di).

Die Beispiel-POM bezieht `fx` und das Testmodul `fx-test` in Version `1.0.6` aus der Gitea Maven-Registry. Falls du dafür ein separates Maven-Repository verwendest, müssen Maven, Gradle und der aus IntelliJ gestartete Maven-Build auf dasselbe Repository zugreifen. Starte IntelliJ dann aus der Shell mit dem dort gesetzten `MAVEN_OPTS`. Das Beispiel kopiert keine Bibliotheksquellen und enthält keinen Designer-Host als Laufzeitabhängigkeit.

## 2. Die Anwendung separat starten

Öffne in IntelliJ **den Ordner `examples/contact-book` als eigenes Maven-Projekt**, nicht den Designer-Checkout als übergeordnetes Anwendungsmodul. Das Projekt verwendet den normalen Classpath und benötigt für seinen App-Start weder das Plugin noch `designer-preview-api`.

Im Beispielordner:

```sh
mvn -version
mvn -B -ntp test
mvn -B -ntp javafx:run
```

Prüfe, dass `mvn -version` sowohl Maven 3.9.11+ als auch Java 25 meldet. Ohne gespeicherte Datei zeigt die normale App zunächst einen leeren Kontaktbereich. Füge Kontakte hinzu, ändere Namen, Telefonnummern oder Adressen und nutze **Speichern**; eine spätere Sitzung kann das Kontaktbuch mit **Laden** wiederherstellen. Eine ungültige Telefonnummernzeile zeigt ihren Fehler und bleibt in der Gesamtübersicht markiert; korrigiere oder entferne sie, bevor du speicherst. Den Speicherort und den JSON-Aufbau erklären wir in Abschnitt 8.

## 3. Model, View, ViewModel und Controller

Ein JavaFX-Fenster (`Stage`) zeigt eine `Scene`. In deren Wurzel platziert ein Layout wie `BorderPane` weitere Layouts und Controls wie `ListView`, `Button` oder `TextField`. FXML beschreibt diesen Baum, Java startet das Fenster und behandelt Aktionen. Das ViewModel ist die beobachtbare Verbindung zwischen Controls und Fachdaten: Du tippst in ein Textfeld, NeitzelLib schreibt ins Model, und die Kontaktliste zeigt den neuen Namen an.

- `Main` ist der Launcher und startet JavaFX mit `Application.launch`.
- `ContactBookApp` erzeugt das leere Startmodell, den NeitzelLib-`ApplicationContext` und die `Scene`. Sie lädt `ContactBook.fxml` durch `ViewLoader`; der injizierte Speicher lädt beim Start eine vorhandene Datei.
- `ContactBook`, `Contact`, `PhoneNumber` und `Address` sind gewöhnliche JavaBeans. Sie enthalten keine JavaFX-Properties. Ein Telefonobjekt speichert seine gültige Nummer als einen String; pro Zeile merkt es zusätzlich einen nicht persistierten Entwurf samt Validierungsfehler. Alle Adressfelder, auch die Postleitzahl, sind Strings.
- `ContactBook.fxml` und `ContactDetails.fxml` sind die Views: FXML beschreibt Controls, Bindings und die wiederholten Telefon- und Adress-Components.
- NeitzelLib stellt beobachtbare `ViewModel`-Instanzen zur Laufzeit bereit. `ContactDetailsViewModel` ist eine kleine handgeschriebene Spezialisierung für die beiden Listen. Das Beispiel verwendet keinen Codegenerator.
- `ContactBookController` behandelt Hinzufügen, Löschen, Auswahl und die über alle Kontakte sichtbare Telefonnummern-Fehlerübersicht. Beim Wechsel schließt er die bisherige verwaltete Detail-View, bevor er eine neue für das ausgewählte Model lädt.
- `ContactBookStorage` stellt Dateispeicher und Ladevorgang unabhängig von der View bereit. Die FXML-Aktionen rufen den Controller auf; Status und Fehler erscheinen in der Hauptansicht.
- `ContactDetailsController` fügt Telefonnummern und Adressen am richtigen Kontakt hinzu. `PhoneNumberEditor` ist eine eigenständige Component, die sich mit NeitzelLibs `ViewModel` an genau ein `PhoneNumber` bindet; `AddressEditor` lässt NeitzelLib die einzelnen Textfelder direkt an genau ein `Address` binden.

Das erste bidirektionale Binding steht in `src/main/resources/de/neitzel/contactbook/view/ContactDetails.fxml`:

```xml
<DirectBinding control="nameField" property="text" path="name" direction="both"/>
```

`both` zeigt den initialen Modellnamen im Textfeld an und schreibt spätere Eingaben sofort über das ViewModel zurück in genau diesen `Contact`. Die Kontaktliste bindet ihre ObservableList ebenfalls direkt an `ContactBook.contacts`; die Auswahl wird vom Controller über das ViewModel gesetzt. Eine direkte JavaBean-Änderung nach dem Laden benachrichtigt NeitzelLib nicht. Ändere Werte daher über ein Binding oder das ViewModel, nicht durch einen stillen Setter am bereits angezeigten Model.

### Das erste Binding selbst nachvollziehen

1. Beginne in einer Kopie des fertigen Beispiels. Öffne `ContactBook.fxml`: `contactList.items` erhält die Liste aus `ContactBook.contacts`. Im Controller ruft die Auswahl `showDetails` auf. Verfolge dort, wie die vorherige verwaltete View geschlossen und `ContactDetails.fxml` mit dem ausgewählten `Contact` geladen wird.
2. Öffne `ContactDetails.fxml`: Das Textfeld erhält `fx:id="nameField"`; das ist der Name, unter dem der FXML-Loader das Control für das Binding findet. Die Deklaration `<?neitzel-model de.neitzel.contactbook.model.Contact?>` benennt den Model-Typ für den Designer. Das konkrete `Contact`-Objekt übergibt der Controller beim Laden. Die `BindingList` liegt unter `fx:define`, weil sie kein sichtbarer Teil des Layouts ist. `path="name"` meint das JavaBean-Attribut mit `getName()` und `setName(...)`.
3. Ändere testweise `direction="both"` zu `direction="view"` und starte die App neu. Lege zwei Kontakte an, ändere im ersten den Namen und wechsle hin und zurück. Der eingegebene Name kommt nicht im Model an. Wiederhole mit `both`: Jetzt zeigt auch die Liste den neuen Namen, und nur der erste Kontakt hat sich geändert. Speichern ist für diesen Test nicht nötig. Damit steht der erste Datenfluss, bevor du in den nächsten Kapiteln Listen und Persistenz nachvollziehst.

## 4. Das Projekt mit dem Designer verbinden

Die Projektkonfiguration ist eingecheckt: `neitzel-fx-designer.json` benennt den Maven-Kontext, die Java-25-Build- und Zielrollen und das optionale Profil `designer-preview`. Sie enthält keine lokalen Rechnerpfade. Das Projekt ignoriert `.neitzel-fx-designer/` und `target/`.

Das Beispielprojekt wird normal zuerst getestet und gestartet. Für eine IntelliJ-Vorschau müssen zusätzlich die Designer-Artefakte gebaut/installiert sein. Baue die Maven-Module im Designer-Checkout wie im [Quick Start, Abschnitt 2](quick-start.md#2-build-the-project-side-tools-and-development-host) beschrieben. Baue danach das lokale Plugin mit einem JDK 25 und dem passenden IntelliJ SDK:

```sh
export JAVA_HOME=/absolute/path/to/jdk-25
export IDEA_HOME=/Applications/YourQualifiedIDE.app/Contents
./designer-intellij/gradlew -p designer-intellij --no-daemon \
  -PideaHome="$IDEA_HOME" test buildPlugin verifyPluginProjectConfiguration
```

Das Plugin-ZIP liegt in `designer-intellij/build/distributions/`. Installiere es in IntelliJ über **Plugins → Install Plugin from Disk** und starte IntelliJ neu. Öffne anschließend **Find Action → Registry**, setze `embed.scene.builder` auf `false` und starte IntelliJ bei Bedarf erneut. Das eingebettete Scene Builder Plugin darf nicht gleichzeitig aktiv sein: beide laden konkurrierende JavaFX-Glass-/Kit-Toolkits in denselben IDE-Prozess. Lass die JavaFX-/FXML-Sprachunterstützung aktiviert. Die [IntelliJ-Anleitung](intellij.md) beschreibt den Host und seine Grenzen ausführlicher.

Wenn du eine FXML-Datei im **Neitzel Designer** öffnest, legt das Plugin die fehlenden lokalen Dateien im Kontaktbuch-Projekt an. Sind Kontext, JDK und Maven eindeutig, öffnet sich der Editor direkt. Bei mehreren passenden Optionen fragt der Designer nach der Auswahl. Die Pfade bleiben unter `.neitzel-fx-designer/`. Für eine manuelle Einrichtung kannst du vom Designer-Checkout aus den Helfer verwenden:

```sh
python3 scripts/configure-library-example.py \
  --project /absolute/path/to/NeitzelFXDesigner/examples/contact-book \
  --target-java-home /absolute/path/to/jdk-25
```

Er schreibt `.neitzel-fx-designer/runtimes.json` und `host.properties` im Beispielprojekt. Der Helfer setzt voraus, dass die Designer-Worker-Artefakte bereits installiert sind und überschreibt vorhandene lokale Einstellungen nicht. `neitzel-fx-designer.json` bleibt dagegen Teil des Projekts und wählt den Kontext `contact-book`.

## 5. FXML bauen und Daten interaktiv ausprobieren

1. Öffne `src/main/resources/de/neitzel/contactbook/view/ContactBook.fxml` mit dem **Neitzel Designer**-Editor. Die normale IntelliJ-XML-Ansicht bleibt daneben verfügbar.
2. Wähle **Build and Refresh**. Erst dieser Schritt erstellt einen erfolgreichen, isolierten Anwendungssnapshot; ein gewöhnlicher Maven- oder IntelliJ-Build aktiviert die Vorschau nicht.
3. Wähle **Kontaktverwaltung · Beispieldaten** im Vorschau-Auswahlfeld, falls es nicht schon vorausgewählt ist. Starte **Interactive preview**. Die Vorschau zeigt die Liste und lädt die Detail-View für den ausgewählten Kontakt.
4. Ändere den Namen, wechsle den Kontakt und ändere ihn ebenfalls. Klicke im Designer erneut auf **Interactive preview**, um die Vorschau neu zu starten. Das neue Fenster zeigt wieder `Ada Lovelace` und `Grace Hopper`. Mit **Stop preview** beendest du den Vorschauprozess.

Die Vorschau und die normale Anwendung rufen dieselbe `ContactBook.fxml` auf. Der Preview-Provider erstellt bei jedem `open` ein frisches Beispieldatenmodell, einen frischen Anwendungskontext und einen isolierten Snapshot-Speicher. **Speichern** und **Laden** lassen sich damit interaktiv ausprobieren, berühren aber nie die lokale Benutzerdatei; ein Vorschau-Neustart beginnt wieder mit `Ada Lovelace` und `Grace Hopper`. Die normale Anwendung verwendet stattdessen den JSON-Dateispeicher.

Ein Test lädt die echte FXML und prüft das Binding, den Kontaktwechsel und das Abtrennen der vorherigen Detail-View. Das optionale Profil fügt ausschließlich `src/designer/java`, `src/designer/resources` und die test-scoped Preview-API hinzu. Ohne `-Pdesigner-preview` gibt es keine Designer-Klassen im App-Runtime-Classpath.

## 6. Telefonnummern als wiederverwendbare Component

Eine Telefonnummer ist hier ein Model-Objekt mit genau einem gültigen, kanonischen Wert. Zum Beispiel speichert Deutschland `+49 301234567`: ein `+`, die internationale Vorwahl, genau ein Leerzeichen und danach nur Ziffern. `PhoneCountry` hält für die kleine Tutorialauswahl Deutschland (`+49`), Österreich (`+43`) und die Schweiz (`+41`) mit Flagge und Bezeichnung bereit.

`ContactDetails.fxml` beschreibt mit `Repeat`, dass NeitzelLib für jedes Element aus `phoneNumbers` eine frische `PhoneNumberEditor`-Component erzeugt:

```xml
<Repeat pane="phonePane"
        component="de.neitzel.contactbook.view.PhoneNumberEditor"
        collection="phoneNumbers"/>
```

Die Liste ist eine `ObservableList`. Änderungen im Controller an `Contact.phoneNumbers` fügen deshalb eine Zeile hinzu oder entfernen sie; `Repeat` verwaltet die Lebensdauer und das Model jeder Zeile. Der **Telefonnummer hinzufügen**-Button wird vom `ContactDetailsController` behandelt. Die Component zeigt die Schaltfläche **Entfernen** nur, wenn sie zu einem Kontakt gehört; in der eigenständigen Vorschau wäre sie sonst wirkungslos.

### Aufbau und Verhalten der Component

`PhoneNumberEditor` erweitert `VBox` und implementiert `HasViewModel`. Die eigene FXML-Datei beginnt mit `fx:root`; sie beschreibt eine ComboBox, ein separates Eingabefeld für die nationale Nummer und einen Fehlerhinweis. Die Controls und ihr Layout bleiben in FXML sichtbar und bearbeitbar. Java befüllt die Auswahl, rendert in jeder Dropdown-Zeile sowie in der geschlossenen Auswahl Flagge, Land und Vorwahl und verbindet die Eingabeereignisse mit genau dem beobachtbaren `value`-Attribut des ViewModels.

Beim Laden von `+49 301234567` findet die Component die passende Vorwahl und zeigt `Deutschland (+49)` sowie `301234567` getrennt an. Bei einer gültigen Eingabe normalisiert sie nationale Formatzeichen und setzt das eine `value`-Attribut. So wird `030 / 1234567` mit ausgewähltem Deutschland zu `+49 301234567`. Auch bei einer späteren Änderung über das beobachtbare Attribut – zum Beispiel `viewModel.property("value").setValue("+41 446681818")` – aktualisiert ein Observer beide Controls. Der Model-Setter einer schon geladenen JavaBean ist dagegen still und benachrichtigt weder das ViewModel noch die Controls; nutze dafür das Binding oder die beobachtbare ViewModel-Property.

Das Beispiel erlaubt im nationalen Feld Ziffern, Leerzeichen, `/`, Klammern und Bindestriche. Für alle drei ausgewählten Länder entfernt es eine führende nationale Amtsnull und prüft anschließend eine einfache Länge: Deutschland 5–13, Österreich 4–13 und Schweiz 6–12 Ziffern. Das sind bewusst kleine Lernregeln, keine vollständige Prüfung des amtlichen Nummernplans. Die nationale Eingabe nimmt kein internationales `+` an; ein Wechsel der Länderauswahl interpretiert die Eingabe nie automatisch als ein anderes Land. Stattdessen wird die vorhandene Eingabe mit dem neu gewählten Land geprüft und nur bei Erfolg in einem Schritt als vollständiger Wert veröffentlicht.

Bei leerer, zu kurzer oder unzulässiger Eingabe erscheint eine korrigierbare Fehlermeldung. Der letzte gültige `value`-String bleibt dabei unverändert. Der unveröffentlichte Entwurf und sein Fehler liegen vorübergehend am jeweiligen `PhoneNumber`-Objekt, damit `ContactBookController` ungültige Zeilen auch nach einem Wechsel zur nächsten Person zählen kann. Ein gespeicherter kanonischer Wert wird beim Anzeigen nicht nochmals um eine nationale Amtsnull gekürzt; Werte mit einer solchen Null werden stattdessen als nicht kanonisch abgelehnt. Nach Korrektur verschwinden Zeilen- und Gesamtfehler, beim Entfernen wird der ungültige Entwurf mit der Zeile gelöscht.

### Im Designer nachvollziehen

1. Öffne `src/main/resources/de/neitzel/contactbook/view/ContactDetails.fxml` im Neitzel Designer und führe **Build and Refresh** aus.
2. Wähle im Canvas eine wiederholte Telefonnummern-Component und nutze **Open Component**. Der Designer öffnet `PhoneNumberEditor.fxml` separat; die interne Component-Struktur bleibt im Kontakt-Canvas absichtlich eine Einheit.
3. Führe für `PhoneNumberEditor.fxml` **Build and Refresh** aus, wähle **Telefonnummer · Beispieldaten** und starte **Interactive preview**. Ändere das Land und die Nummer, probiere eine ungültige Eingabe und korrigiere sie. Die eigenständige Vorschau hat bewusst keine Entfernen-Schaltfläche.
4. Starte die Component-Vorschau erneut: Sie beginnt mit den fiktiven Ausgangsdaten. Das Kontaktbeispiel **Kontaktverwaltung · Beispieldaten** verwendet dagegen das vollständige Kontaktbuch mit mehreren Zeilen pro Person.

## 7. Adressen als wiederverwendbare Component

Eine Adresse enthält Straße, Hausnummer, Postleitzahl, Ort und Land sowie einen optionalen Adresszusatz. Alle Werte bleiben Zeichenketten: Hausnummern wie `4B` sind möglich, und eine Postleitzahl wie `00123` verliert keine führende Null. Das Beispiel prüft Adressen nicht inhaltlich; eine leere Adresse darf bearbeitet oder entfernt werden.

`ContactDetails.fxml` deklariert neben dem Telefon-Repeat eine zweite Wiederholung. Jede Adresse des ausgewählten Kontakts erhält eine eigene `AddressEditor`-Component:

```xml
<Repeat pane="addressPane"
        component="de.neitzel.contactbook.view.AddressEditor"
        collection="addresses"/>
```

`Contact.addresses` ist eine `ObservableList`. `ContactDetailsController` fügt mit **Adresse hinzufügen** ein neues, leeres `Address`-Objekt hinzu; die Component fügt sich daraufhin ohne manuelles FXML-Nachladen in die Liste ein. Der **Adresse entfernen**-Button entfernt genau das Modellobjekt der angeklickten Zeile. Die ObservableList und `Repeat` schließen dabei die nicht mehr benötigten Bindings. Ohne Adressen zeigt die Detailansicht nur den Button; eine, zwei oder mehr Adressen werden jeweils als separate Zeilen dargestellt.

In `AddressEditor.fxml` stehen sechs bidirektionale `DirectBinding`-Deklarationen. Der Name des Felds wird auf das gleichnamige JavaBean-Attribut abgebildet; zum Beispiel:

```xml
<DirectBinding control="postalCodeField" property="text" path="postalCode" direction="both"/>
```

NeitzelLib liest die initiale Postleitzahl aus dem `Address`-Model und schreibt Änderungen im Textfeld sofort zurück. Die Component selbst koordiniert keine Properties und benötigt keine manuelle Feldzuweisung. Ihre kleine Java-Klasse verwaltet nur die Entfernen-Aktion und zeigt sie nur bei Adressen, die zu einem Kontakt gehören; eine isolierte Preview-Adresse kann nicht wirkungslos entfernt werden.

### Im Designer nachvollziehen

1. Öffne `src/main/resources/de/neitzel/contactbook/view/ContactBook.fxml` und führe **Build and Refresh** aus.
2. Öffne `ContactDetails.fxml`, wähle eine wiederholte Adress-Component und nutze **Open Component**. Der Designer öffnet `AddressEditor.fxml` separat; die interne Component bleibt im Kontakt-Canvas eine Einheit.
3. Führe für `AddressEditor.fxml` **Build and Refresh** aus, wähle **Adresse · Beispieldaten** und starte **Interactive preview**. Ändere zum Beispiel die Postleitzahl, auch mit führenden Nullen.
4. Starte die Component-Vorschau erneut. Der `AddressPreviewProvider` erzeugt für jede Session ein neues Model und einen neuen Anwendungskontext. Die Standalone-Component hat keinen Kontaktbesitzer und daher keinen Entfernen-Button.

Die erste Zeile testet die echten Views ohne Designer. Die zweite ergänzt die Tests der drei Beispiel-Provider:

```sh
mvn -B -ntp test
mvn -B -ntp -Pdesigner-preview test
```

## 8. Kontaktbuch lokal als JSON speichern und laden

Die normale Anwendung verwendet den Speicherort `~/.contact-book/contacts.json`, also `.contact-book/contacts.json` im Benutzerordner. Der Ordner wird beim ersten Speichern angelegt; eine fehlende Datei ist beim Start kein Fehler und ergibt ein leeres Kontaktbuch. **Speichern** und **Laden** stehen oben im Fenster. Die Statuszeile zeigt Erfolg, fehlende Datei oder den konkreten Fehler.

Die JSON-Datei enthält nur Fachdaten. Telefonnummern bleiben einzelne kanonische Strings, Adressen sind Objekte; Reihenfolge und Textwerte wie Postleitzahlen mit führenden Nullen bleiben erhalten:

```json
{
  "contacts": [
    {
      "name": "Ada Lovelace",
      "phoneNumbers": ["+49 301234567", "+43 12345678"],
      "addresses": [
        {
          "street": "Musterstraße",
          "houseNumber": "4B",
          "postalCode": "00123",
          "city": "München",
          "country": "Deutschland",
          "additionalInfo": "Hinterhaus"
        }
      ]
    },
    {
      "name": "Grace Hopper",
      "phoneNumbers": [],
      "addresses": []
    }
  ]
}
```

`selectedContact`, ViewModel-Properties sowie Telefonentwürfe und Validierungsfehler stehen nicht in der Datei. Beim Laden wird erst das gesamte Dokument geprüft und in ein neues Model umgewandelt; nur wenn alle Felder und Telefonnummern gültig sind, ersetzt die Anwendung die beobachtbare Kontaktliste. Bei kaputtem JSON, unbekannten Feldern oder einer nicht unterstützten Vorwahl erscheint eine Fehlermeldung und das aktuell geöffnete Buch bleibt erhalten. Beim Speichern prüft der Controller alle Kontakte, nicht nur den ausgewählten: Ein ungültiger Telefonentwurf blockiert den Vorgang, bis die Nummer korrigiert oder die Zeile entfernt ist.

`ContactBookJsonCodec` bildet die JavaBeans auf ein explizites Schema ab. `JsonContactBookStore` schreibt zunächst eine UTF-8-Temporärdatei im selben Verzeichnis und ersetzt anschließend die Zieldatei atomar. Unterstützt das Dateisystem keine atomare Ersetzung, wird der Fehler angezeigt und die zuvor gespeicherte Datei bleibt unangetastet. Es gibt keine Datenbank oder Datenbankeinrichtung.

In der Designer-Vorschau besitzt jede Preview-Session dagegen einen eigenen `SnapshotContactBookStore` im Speicher. Damit sind dieselben Schaltflächen interaktiv, aber reale Benutzerdaten bleiben geschützt; eine frische Session beginnt stets wieder mit Beispieldaten.

Prüfe die Persistenz und beide Varianten mit:

```sh
mvn -B -ntp clean verify
mvn -B -ntp -Pdesigner-preview clean verify
```

## Weiter geht's

- Im [Designer-Rundgang](kontakt-designer.md) änderst du ein Layout, findest ein Binding-Ziel und reparierst einen FXML-Fehler, ohne Java-Logik aus dem Canvas ableiten zu müssen.
- Der [Kurzstart](kontakt-kurzstart.md) enthält einen kurzen Durchlauf zum Vergleich der fertigen App mit der Vorschau.
