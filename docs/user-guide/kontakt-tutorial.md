# JavaFX-Einstieg: Kontaktverwaltung mit NeitzelLib FX

Dieses Tutorial verwendet das eigenständige Beispiel unter [`examples/contact-book`](../../examples/contact-book/README.md). Es beginnt mit einer lauffähigen JavaFX-Anwendung und zeigt anschließend, wie dieselbe FXML-View mit einem echten NeitzelLib-Binding im IntelliJ-Designer geöffnet und interaktiv ausprobiert wird. Die Kontakt- und Vorschau-Daten bleiben vorerst im Arbeitsspeicher; Telefon-, Adress- und JSON-Funktionen kommen in späteren Abschnitten hinzu.

## 1. Voraussetzungen und Versionen

Die überprüfte Ausgangskombination für dieses Beispiel ist:

| Teil | Version / Rolle |
| --- | --- |
| JDK für Build und App | JDK 25 |
| Maven | 3.9.11 oder neuer |
| JavaFX der Anwendung | 27.0.1 |
| NeitzelLib FX | `1.0.6-SNAPSHOT`, lokal gebautes Entwicklungsartefakt |
| IntelliJ-Plugin | NeitzelFXDesigner `0.1.0-SNAPSHOT`, lokal gebaut |
| IntelliJ-Host | SDK `263.7307.200` auf macOS; JavaFX/Scene Builder Kit 26 im Host |

Die JDK-/JavaFX-Version der Anwendung ist unabhängig vom JavaFX-Toolkit des IntelliJ-Prozesses. Anwendungs- und Vorschau-Code läuft im Zielprozess. Diese Kombination ist eine Entwicklungsbaseline, kein veröffentlichtes Release oder eine Zusage für andere IDE- und Betriebssystemversionen. Die zugehörigen Quellstände und Artefaktgrenzen stehen in der [NeitzelLib-Baseline](../runtime/neitzellib-baseline.md).

Für den `1.0.6-SNAPSHOT` müssen `fx` und für die Tests auch `fx-test` lokal installiert sein. Folge dazu dem Abschnitt „Rebuild and verify“ in der Baseline; die Workspace-Checkouts enthalten die benötigten Quellen unter `NeitzelLib/` und `NeitzelFXDesigner/`. Falls du dafür ein separates Maven-Repository verwendest, müssen Maven, Gradle und der aus IntelliJ gestartete Maven-Build auf dasselbe Repository zugreifen. Starte IntelliJ dann aus der Shell mit dem dort gesetzten `MAVEN_OPTS`. Das Beispiel kopiert keine Bibliotheksquellen und enthält keinen Designer-Host als Laufzeitabhängigkeit.

## 2. Die Anwendung separat starten

Öffne in IntelliJ **den Ordner `examples/contact-book` als eigenes Maven-Projekt**, nicht den Designer-Checkout als übergeordnetes Anwendungsmodul. Das Projekt verwendet den normalen Classpath und benötigt für seinen App-Start weder das Plugin noch `designer-preview-api`.

Im Beispielordner:

```sh
mvn -version
mvn -B -ntp test
mvn -B -ntp javafx:run
```

Prüfe, dass `mvn -version` sowohl Maven 3.9.11+ als auch Java 25 meldet. Das Fenster enthält zwei fiktive Kontakte. Wähle einen aus, ändere seinen Namen, füge einen Kontakt hinzu und lösche ihn wieder. Änderungen bleiben nur in diesem Prozess; nach einem Neustart erscheinen die Beispieldaten von vorn.

## 3. Model, View, ViewModel und Controller

- `Main` ist der Launcher und startet JavaFX mit `Application.launch`.
- `ContactBookApp` erzeugt das Beispieldatenmodell, den NeitzelLib-`ApplicationContext` und die `Scene`. Sie lädt `ContactBook.fxml` durch `ViewLoader`.
- `ContactBook` und `Contact` sind gewöhnliche JavaBeans. Sie enthalten keine JavaFX-Properties.
- `ContactBook.fxml` und `ContactDetails.fxml` sind die Views: FXML beschreibt die Controls und erklärt Bindings.
- NeitzelLib erzeugt zur Laufzeit ein beobachtbares `ViewModel`. Dafür werden keine `ViewModel`-Klassen generiert.
- `ContactBookController` behandelt Hinzufügen, Löschen und Auswahl. Beim Wechsel schließt er die bisherige verwaltete Detail-View, bevor er eine neue für das ausgewählte Model lädt.

Das erste bidirektionale Binding steht in `src/main/resources/de/neitzel/contactbook/view/ContactDetails.fxml`:

```xml
<DirectBinding control="nameField" property="text" path="name" direction="both"/>
```

`both` zeigt den initialen Modellnamen im Textfeld an und schreibt spätere Eingaben sofort über das ViewModel zurück in genau diesen `Contact`. Die Kontaktliste bindet ihre ObservableList ebenfalls direkt an `ContactBook.contacts`; die Auswahl wird vom Controller über das ViewModel gesetzt. Eine direkte JavaBean-Änderung nach dem Laden benachrichtigt NeitzelLib nicht. Ändere Werte daher über ein Binding oder das ViewModel, nicht durch einen stillen Setter am bereits angezeigten Model.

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

Die Pfade zu lokalen JDKs und Worker-JARs gehören nur in ignorierte Laufzeitdateien. Vom Designer-Checkout aus kannst du den projektspezifischen Helfer verwenden:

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

Die Vorschau und die normale Anwendung rufen dieselbe `ContactBook.fxml` und denselben `ContactBookApp.sample()`-Modellaufbau auf. Der Preview-Provider erstellt bei jedem `open` ein frisches Model und einen frischen Anwendungskontext. Das Schreiben oder erneute Öffnen der FXML speichert nur den View-Aufbau; es speichert nicht die geänderten Kontakte. Zurzeit gibt es absichtlich weder eine Datei noch eine Datenbank.

Ein Test lädt die echte FXML und prüft das Binding, den Kontaktwechsel und das Abtrennen der vorherigen Detail-View. Das optionale Profil fügt ausschließlich `src/designer/java`, `src/designer/resources` und die test-scoped Preview-API hinzu. Ohne `-Pdesigner-preview` gibt es keine Designer-Klassen im App-Runtime-Classpath.

## Weiter geht's

Die nächsten Abschnitte ergänzen Telefonnummern und Adressen als wiederverwendbare Components und zeigen anschließend, wie du Kontakte lokal als JSON speicherst und lädst.