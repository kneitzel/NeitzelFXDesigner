# Neitzel Designer in IntelliJ: Rundgang am Kontaktbuch

[Kurzstart](kontakt-kurzstart.md) · [Kontakt-Tutorial](kontakt-tutorial.md) · [Technische Referenz](authoring.md)

Öffne `ContactDetails.fxml` unter `src/main/resources/de/neitzel/contactbook/view` im Editor **Neitzel Designer**. Arbeite für die Übungen in einer Kopie des Beispiels, damit du FXML speichern und wieder öffnen kannst, ohne die fertige Lösung zu verändern. Die Bezeichnungen unten sind die Beschriftungen im Editor; je nach Platz musst du eine Werkzeugleiste aufklappen oder scrollen.

## Wo ist was?

![Schematische Ansicht des Neitzel Designers: Build- und Modusleisten oben, in Split links FXML, im Designbereich Hierarchie, Canvas und Standardinspektor, darunter Form controls mit Palette und Bindings.](images/kontakt-designer-aufbau.svg)

| Bereich | Wofür du ihn nutzt |
| --- | --- |
| **1 · Werkzeugleisten** | Oben: Build, Beispielwahl, Zielvorschau, Dokumenthistorie und Navigation. Darunter: **Source** (FXML), **Design** (Bearbeitungsfläche), **Split** (beide nebeneinander) und **Form preview** (Design plus gerendertes Bild). |
| **2 · Source** | Der FXML-Text ist maßgeblich. Bearbeite Deklarationen direkt, wenn dir ein visueller Editor keine passende Option anbietet. **Source** und der normale XML-Editor von IntelliJ bearbeiten dasselbe Dokument; es gibt keine zweite FXML-Datei. |
| **3 · Hierarchie** | Links im Designbereich findest du den Baum der vorhandenen Elemente. Die Hierarchie macht verschachtelte Layouts und schwer anklickbare Elemente auswählbar. Neue Controls wählst du nicht hier, sondern in der **Palette** unter **Form controls**. |
| **4 · Canvas** | Wähle und bearbeite Layout und Controls, nicht die Kontaktdaten. Zur Laufzeit wiederholte Zeilen sind hier keine einzeln deklarierten FXML-Elemente. Gerenderte Component-Platzhalter führen über **Open Component** zum separaten Editor. |
| **5 · Standardinspektor** | Rechts im Designbereich stellt der Kit-Inspektor unterstützte Eigenschaften und Layout-Constraints des gewählten Elements dar. Darunter zeigt der Designer bei einer Component-Auswahl zusätzlich die unterstützten Größen- und Layoutwerte an. Eine gerenderte Custom Component verspricht keinen beliebigen grafischen Eigenschaftseditor. |
| **6 · Form controls / Bindings** | Unter der Mitte: **Form controls** enthält die **Palette** für unterstützte Controls und bietet Einfügen, Umplatzieren, Setzen von Eigenschaften und Ereignisreferenzen. **Bindings** enthält Bindungseditoren, **Discover targets**, **Structure**, **Problems** und **Generate View**. Wenn du eines der beiden Felder aufklappst, klappt das andere zu. |
| **7 · Status und Ausgabe** | Unten siehst du den Build-, Render- und Vorschauzustand sowie Meldungen aus dem Workflow. Diagnosen mit FXML-Positionen findest du unter **Bindings → Problems**. |

![Aufnahme der IntelliJ-Designer-Ansicht mit ContactDetails.fxml in Split. Links steht der FXML-Text, in der Mitte die Hierarchie und der Canvas, rechts der Standardinspektor.](images/kontakt-designer-split.png)

Die Aufnahme zeigt den Neitzel-Designer-Bereich in IntelliJ. **Form controls** und **Bindings** sind zugeklappt; weitere Aktionen wie **Open Component** findest du bei dieser Fensterbreite im Überlauf `»` oben rechts.

Unterstützte Änderungen passen gezielt FXML-Text an, statt das ganze Dokument zu serialisieren. Sie sind jeweils eine Undo/Redo-Aktion. Prüfe dennoch nach einer Layoutänderung den FXML-Unterschied und die Vorschau: Nicht jede vom Kit angebotene Strukturaktion lässt sich verlustfrei auf FXML übertragen.

## Einfügen, auswählen und ändern

1. Starte in `ContactDetails.fxml` mit **Split**. In **Form controls** wählst du unter **Palette** ein `Label`, als **Destination** die `children` des äußeren `VBox` im `ScrollPane` und eine **Position**. **Insert control** schreibt ein `Label` an die gewählte Stelle. Wähle es im Canvas oder in der Hierarchie. Setze unter **Selected control → Property → text** den Text `Notiz zum Kontakt` mit **Set property**. Erwartet: Der Canvas zeigt das Label und in **Source** steht der neue Knoten mit `text`. Das Label bekommt keine Datenbindung.
2. Wähle unter **Selected control** das Textfeld `nameField`, dann **Property → promptText**. Setze `Vor- und Nachname` und klicke **Set property**. In **Split** siehst du jetzt `promptText="Vor- und Nachname"`; das `DirectBinding` auf `name` bleibt unverändert. Der Prompt ist ein Platzhalter, kein Vorgabewert, und erscheint nur im leeren Feld. **Reset property** entfernt das Attribut; berechnete Werte wie `width` sind nicht setzbar. Falls ein Edit im Standardinspektor nicht in **Source** ankommt, verwende **Form controls** oder ändere das Attribut direkt in **Source**.
3. Klicke **Undo** und **Redo** und vergleiche jeweils den Text. Klicke **Save**, schließe die FXML und öffne sie wieder im Neitzel Designer. Die gespeicherte Änderung muss weiter im Text stehen. Nutze alternativ die normalen IntelliJ-Befehle. Verwende für weitere Übungen die Original-`ContactDetails.fxml` oder setze die Teständerungen in der Kopie gezielt zurück.

![Form controls mit ausgewähltem TextField nameField, Property promptText und Set property.](images/kontakt-designer-form-controls.png)

Im Bild steht `Ticket05 Name` als Testwert für das Namensfeld. Oben zeigt **Destination** einen belegten Einzelplatz: Das verhindert das Einfügen an dieser Stelle, aber nicht das Setzen einer Eigenschaft am ausgewählten Control. Zum Einfügen aus Schritt 1 wählst du `VBox / children`.

Für einen weiteren Versuch wähle das Übungslabel unter **Bindings → Structure**, klicke **Copy subtree**, wähle im selben Panel ein unterstütztes `VBox` als Ziel und klicke **Paste subtree**. Der Designer fügt einen neuen Teilbaum ein, vergibt bei Bedarf neue `fx:id`-Werte und übernimmt zugehörige Bindings nur im passenden Zielkontext. **Delete subtree** löscht den gewählten Teilbaum samt darauf zielenden Bindings. **Rename identifier** ändert `fx:id` und unterstützte FXML-Verweise, aber keine Java-Felder: Benenne `nameField` nicht um, ohne die Java-Verwendung zu prüfen. Für das Verschieben zwischen unterstützten Zielslots nutze **Form controls → Move to destination**. Belegte Einzel-Slots müssen zuerst freigemacht werden. Andere Strukturänderungen, beliebige Ausdrücke und unbekannte Custom Properties bearbeitest du in **Source**; siehe [Grenzen der Strukturaktionen](../reference-safe-structure.md).

## Bindings suchen und prüfen

Wähle in `ContactDetails.fxml` **Build and Refresh**, dann **Bindings → Discover targets**. Setze **Model path** auf `name`, **Direction** auf `both` und klicke **Discover bindings**. Wähle `nameField.text` in der Ergebnistabelle und klicke **Use selected target**. Der Designer übernimmt das Ziel in **Direct bindings**; die Suche allein schreibt nichts. Das Beispiel enthält das Binding bereits: Wähle seine vorhandene Deklaration zum Bearbeiten, statt ein Duplikat anzulegen. Beim Anlegen eines neuen Bindings schreibt erst **Apply binding** die Deklaration. Alternativ öffnet **Form controls → Bind property** den Binding-Editor für eine bindbare Property eines Controls mit `fx:id`.

| Binding-Art | Was zur Laufzeit passiert | Wo du sie bearbeitest |
| --- | --- | --- |
| `DirectBinding` | Initialwerte kommen immer aus dem Model. Danach bedeutet `view` Model → View, `model` View → Model und `both` beides. Observable Listen können dieselbe Listeninstanz teilen; die Richtung ist dann keine Regel für einzelne Listenänderungen. | **Direct bindings**; der Inspector vergleicht Ziel-Property, Model-Pfad und Richtung. Ein optionaler Converter übersetzt zwischen beiden Typen, z. B. Text ↔ Zahl mit `AgeConverter` im [Person Desk](quick-start.md#5-build-inspect-and-preview). **Find Converters / Validate** prüft die kompilierten Signaturen, ohne den Converter auszuführen; nicht deklarierte Fähigkeiten können als Warnung erscheinen. Implementiere und teste ihn in Java. |
| `ComputedBinding` | Eine öffentliche, parameterlose Controller-Methode liefert einen Wert an das Control, etwa `#greeting` im Person Desk. Das ist kein bidirektionaler Model-Pfad und keine frei auswertbare Formel. | **Computed bindings**; Ziel und kompatible Methode auswählen. Die Methode und ihr korrektes Aktualisierungsverhalten gehören in Java. Das Kontaktbuch benutzt diese Art nicht. |
| `Repeat` | Eine beobachtbare Liste liefert pro Element eine Component. Im Kontaktbuch sind `phonePane` / `phoneNumbers` und `addressPane` / `addresses` zwei getrennte Wiederholungen. | **Repeat bindings**; Pane, direktes Listenattribut und passende Component auswählen. Die Liste und den Elementtyp legst du in Java fest. Telefonformatierung bleibt in `PhoneNumberEditor`, nicht in einer FXML-Formel. |
| `CommandBinding` | Ein Command am ViewModel liefert Aktion und Verfügbarkeit. Das Binding setzt `onAction` und `disable` am unterstützten Button oder Menüeintrag. Das Kontaktbuch nutzt stattdessen FXML-Handler wie `onAction="#saveBook"`. | **Command bindings**; Ziel und Command-Pfad bestimmen. Der Designer erzeugt weder den Command noch seine Fachlogik. Lege ihn in Java an und verwende nicht zugleich einen unabhängigen `onAction`-Handler am selben Ziel. |

Nicht jedes passende Namenspaar ist typkompatibel. Der Designer verwendet die Model-Deklaration `<?neitzel-model …?>` und den erfolgreichen Build zur Suche. Ein neu hinzugefügtes Java-Attribut oder ein neuer Controller-Handler wird erst nach einem frischen Build gefunden. Setze Ereignisse ohne Command unter **Form controls** (z. B. `onAction` und `#saveBook`); für nicht unterstützte Konstrukte bearbeite FXML und Java direkt. Die [Autorenreferenz](authoring.md#discovery-and-authoring) und der [Converter-Vertrag](../converter-validation.md) gehen ins Detail.

## Einen Binding-Fehler reparieren

1. Ändere in **Source** an `nameField.text` nur `direction="both"` zu `direction="falsch"`. Das ist weiter wohlgeformtes XML, aber kein gültiges NeitzelLib-Binding.
2. Öffne **Bindings → Problems** und klicke **Validate View**. Wähle den Fehler und dann **Go to FXML**. Die Navigation führt zur betroffenen Deklaration. Fehler blockieren einen neuen Preview-Start; Warnungen allein nicht.
3. Wähle in den angebotenen Korrekturen die Richtung `both` und klicke **Apply diagnostic fix**. Prüfe in **Source**, dass nur der falsche Richtungswert ersetzt wurde. Validierung und Preview sind danach wieder möglich. Im normalen IntelliJ-XML-Editor können dieselben zulässigen Korrekturen über **Alt+Enter** angeboten werden.

![Bindings mit geöffnetem Problems-Tab, ungültiger Richtung für nameField.text und ausgewähltem Fix Set binding direction to both.](images/kontakt-designer-problems.png)

**Problems** prüft geöffnete Designer-Dokumente und bekannte Build-/Entwurfsstände, nicht das ganze Projekt im Hintergrund. Nur bestimmte Fehler bieten eine gezielte Reparatur. Einen falsch geschriebenen Model-Pfad korrigierst du selbst im Binding-Editor oder in **Source**; entferne ein Binding nicht versehentlich, wenn du nur den Pfad berichtigen möchtest. [Unterstützte Korrekturen](../source-highlighting-fixes.md)

## Bauen, rendern oder interaktiv ausführen?

| Aktion | Ergebnis |
| --- | --- |
| **Build and Refresh** | Baut eine isolierte Maven-Kopie des gewählten Kontexts und aktiviert bei Erfolg einen Snapshot aus Klassen, Ressourcen und Abhängigkeiten. Erster Start, Änderungen an Java, POM, Abhängigkeiten oder Kontext sowie neue Beispiel-Provider brauchen diesen Schritt. Betroffene Java-/POM-/Konfigurationsentwürfe brauchen gegebenenfalls eine explizite Speicherfreigabe. |
| **Design** / **Render drafts** | Bearbeitbare Kit-Oberfläche mit Zielbildern für Components. Nach FXML-Änderungen kann der Designer aktuelle Entwürfe über den letzten passenden Snapshot legen. **Render drafts** fordert eine neue Darstellung an; es kompiliert keinen Java-Code. |
| **Form preview** | Ein Bild der ganzen Ziel-View, mit einstellbarer Breite und Höhe neben dem Designer. Damit prüfst du Umbruch und Rendering, aber keine Aktionen oder Dateneingabe. Wähle ein Beispiel, das zur geöffneten FXML gehört. |
| **Interactive preview** | Ein separates, bedienbares Fenster im Ziel-JVM. Klicke dieselbe Schaltfläche erneut für einen Neustart mit frischen Beispieldaten, oder **Stop preview** zum Beenden. Ein späterer FXML-Entwurf beendet ein offenes Fenster nicht sofort. Speichern einer betroffenen FXML oder expliziter Neustart lädt den neuen Entwurf und setzt den Vorschauzustand zurück. |
| **Preview last successful** | Nach veraltetem oder erfolglosem Build ist der alte Snapshot nur bewusst auswählbar. Der Designer kennzeichnet ihn als veraltet; korrigiere den Build, statt Ergebnisse gegen alte Klassen als aktuell zu interpretieren. |

Öffne `ContactBook.fxml` für **Kontaktverwaltung · Beispieldaten**. Wähle Ada, bearbeite zwei Adressen unabhängig voneinander und wechsle zu Grace und zurück. Für einzelne Components öffne `ContactDetails.fxml`, wähle den betreffenden Repeat-Platzhalter nach dem Build und klicke **Open Component**. Alternativ öffne `PhoneNumberEditor.fxml` oder `AddressEditor.fxml` direkt im Projektbaum. Dort gehören nach **Build and Refresh** jeweils **Telefonnummer · Beispieldaten** und **Adresse · Beispieldaten** hin, nicht das vollständige Kontaktbuch-Beispiel. Die Detail-View hat keinen eigenen interaktiven Beispiel-Provider.

In der Telefonvorschau probierst du Länderwechsel, nationale Eingabe und Fehlerkorrektur. In der Kontaktvorschau kannst du eine gültige schweizerische Nummer eingeben, **Speichern** wählen, das Land und die Nummer ändern und **Laden** klicken: Der Snapshot stellt beide Controls aus dem einen kanonischen String wieder her. In der Adressvorschau änderst du etwa `00123` zu `00042`; ein Neustart stellt die ursprüngliche PLZ wieder her. Die isolierten Components zeigen keine Entfernen-Funktion, da ihnen kein Kontakt gehört. Preview-Speichern und -Laden berühren nie die Benutzerdatei. Allgemein ist eine Ziel-JVM aber **keine Sandbox**: Starte nur vertrauenswürdigen Anwendungscode mit harmlosen Testdiensten. [Vorschau-Referenz](previews.md)

### Wenn etwas fehlt

| Symptom | Was du zuerst prüfst |
| --- | --- |
| FXML öffnet nur als Text oder der Designer meldet „unavailable“ | Passendes Plugin-ZIP und IDE-Build kontrollieren. `embed.scene.builder=false` in der Registry setzen und IntelliJ neu starten, JavaFX/FXML-Sprachunterstützung aktiviert lassen. Die [IntelliJ-Referenz](intellij.md) erklärt die Host-Sperre bei konkurrierenden Toolkits. |
| Kontext, Maven oder JDK fehlen | `examples/contact-book` als eigenes Maven-Projekt öffnen. Die eingecheckte `neitzel-fx-designer.json` wählt `contact-book` und das optionale Preview-Profil. Die ignorierten Dateien `.neitzel-fx-designer/host.properties` und `runtimes.json` wählen die lokalen Maven-/Werkzeugpfade und JDKs. Der Helfer überschreibt sie nicht. Build-JDK kompiliert, Ziel-JDK startet die App und Vorschau (hier beide 25); der IntelliJ-Prozess und sein JavaFX/Kit 26 sind davon getrennt. |
| Maven findet `fx` oder `designer-preview-api` nicht | Snapshots lokal installieren und IntelliJ/Maven-Worker auf dasselbe Maven-Repository zeigen lassen. `designer-preview-api` ist nur für Profil-Builds nötig. |
| Kein Beispiel, keine Ziele oder alte Ergebnisse | Erfolgreichen Build und Ausgabebereich prüfen. Warte nach dem Build, bis die Beispielsuche abgeschlossen ist. Beispiel-Deskriptoren sind auf genau eine FXML-Ressource gefiltert; Haupt-View und Components haben verschiedene Beispiele. Bei geändertem Java erneut **Build and Refresh**; bei Binding-Fehlern **Problems** prüfen. |
| Platzhalter ohne **Open Component** oder ohne echte Controls darin | Öffne das Quell-FXML direkt; ein per Controller geladenes Kind ist keine FXML-Deklaration der Eltern-View. Aus Abhängigkeits-JARs aufgelöste Ressourcen besitzen nicht zwangsläufig editierbare Projektquellen. |
| Der native XML-Editor meldet `Unable to coerce`, aber das Layout läuft | Unterscheide die IntelliJ-XML-Inspektion von **Validate View** im Designer. Prüfe die Stelle mit **Problems** und führe die echte View aus, bevor du eine funktionierende FXML-Deklaration umschreibst. |

## Was der Generator erzeugt – und was nicht

1. **Model-Metadaten:** Ein optionaler Maven-Annotation-Processor beschreibt JavaBean-Attribute und Elementtypen als Ressourcen unter `META-INF/neitzel-fx-designer/models/`. Er erzeugt keine Model-Instanz. Ohne diese Ressourcen kann der Designer auf kompilierte Signaturen zurückgreifen, wie im Kontaktbuch. Nach Änderungen der Processor-Auswahl oder nach Umbenennungen sauber neu bauen.
2. **Java-ViewModels:** Eine separate Processor-Option erzeugt typisierte Java-Klassen und eine Registry. Diese Quellen werden beim Build erzeugt; du änderst sie nicht im Editor. Eigene Logik gehört in reguläre Klassen. Das Kontaktbuch nutzt NeitzelLibs zur Laufzeit erzeugte ViewModels und braucht diese Option nicht.
3. **FXML-View:** Nach erfolgreichem Build öffne **Bindings → Generate View**, gib einen qualifizierten Model-Namen wie `de.neitzel.contactbook.model.Address` und optional einen vorhandenen Controller an und klicke **Load Model fields**. Wähle Felder und Controls. Gib einen neuen FXML-Dateinamen im selben Ordner ein, prüfe den genauen Text mit **Review generated View** und bestätige **Create reviewed View**. Das erzeugt eine neue, eigenständig editierbare Datei und überschreibt keine vorhandene. Die Erstellung selbst ist kein Text-Undo. Controller, Commands, Geschäftslogik, Components und Vorschau-Provider schreibst du weiter selbst. Teste einen neuen View nach erneutem Build; ein interaktives Beispiel braucht ggf. seinen eigenen Provider und Deskriptor.

Die [Generierungsreferenz](generation.md) zeigt die Compileroptionen und die Details der Review. Nicht Teil der Kontaktverwaltung sind **Table / Columns** (mit eigener Row Component), **DataGrid** und **Docking**. Zum Vertiefen: [Table und Row im Person Desk](authoring.md#discovery-and-authoring), [DataGrid-Einstellungen](authoring.md#grid-setups-and-group-headings) und [Docking im Archiver](authoring.md#dock-group-size-splitting-and-persistence).