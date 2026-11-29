# Kurzstart: Kontaktverwaltung in IntelliJ und ohne Designer

[Geführtes Tutorial](kontakt-tutorial.md) · [Designer-Oberfläche](kontakt-designer.md) · [Fertige Lösung](../../examples/contact-book/README.md)

## 1. App ohne Plugin starten

Dieser Kurzstart bleibt auf FX 1.0.6 und dessen `ApplicationContext`-Vorschau abgestimmt. Für den getrennten FX-Entwicklungsstand gibt es eine [Provider-Migration](projects.md#use-the-separated-fx-runtime-with-neitzel-di).

Du brauchst einen vollständigen **JDK 25**, Maven **3.9.11 oder neuer** und NeitzelLib `fx` und `fx-test` in Version `1.0.6`. Die Beispiel-POM lädt sie aus der Gitea Maven-Registry. Die JavaFX-Version **27.0.1.1** bringt Maven mit. Das Projekt läuft auf dem Classpath; du musst kein `module-info.java` schreiben und kein JavaFX-SDK in IntelliJ eintragen.

Öffne `examples/contact-book` als eigenes Projekt in IntelliJ. Falls IntelliJ es nicht als Maven-Projekt erkennt, verknüpfe die `pom.xml` als Maven-Projekt. Wähle JDK 25 als Project SDK und für Maven; aktiviere **nicht** das Profil `designer-preview`. Führe im Beispielordner aus:

```sh
mvn -version
mvn -B -ntp clean verify
mvn -B -ntp javafx:run
```

`mvn -version` muss Java 25 melden. Ohne vorhandene Datei öffnet sich das Fenster **Kontaktverwaltung** mit leerer Liste links und dem Hinweis **Wähle einen Kontakt aus, um die Details zu bearbeiten.** rechts. Existiert `~/.contact-book/contacts.json` bereits, lädt die App stattdessen diese Daten. Überschreibe keine bestehende Datei nur für den Test; nutze für den folgenden Durchlauf ein separates Testkonto, wenn dort bereits ein Kontaktbuch liegt.

1. Lege einen Kontakt an, benenne ihn um und füge zwei Telefonnummern sowie zwei Adressen hinzu. Mit Deutschland und `030 / 1234567` speichert die App `+49 301234567`; für eine zweite Nummer kannst du Schweiz und `044 668 18 18` wählen. Trage `00123` in eine Postleitzahl ein.
2. Probiere kurz einen Buchstaben im Nummernfeld. Der Fehler muss erscheinen und **Speichern** muss den Entwurf ablehnen. Korrigiere die Eingabe, speichere und schließe das Fenster.
3. Starte `mvn -B -ntp javafx:run` erneut, wähle den Kontakt und kontrolliere beide Listen. Die Länder und nationalen Nummern stehen wieder getrennt in den Controls, `00123` bleibt erhalten. Ändere den Namen ohne Speichern und klicke **Laden**: Die gespeicherte Kontaktliste ersetzt die ungespeicherte. Wähle den Kontakt erneut, falls nichts ausgewählt ist.

## 2. Dieselbe FXML im Neitzel Designer öffnen

Für die Vorschau kommen die Designer-Werkzeuge `0.1.2-SNAPSHOT`, das lokale Plugin und ein **IntelliJ SDK 263.7307.200 auf macOS** hinzu. Der Host nutzt JavaFX 27.0.1.1 und Kit 26; das Ziel verwendet weiterhin JavaFX 27.0.1.1. Folge der [Plugin-Installation und lokalen Konfiguration](kontakt-tutorial.md#4-das-projekt-mit-dem-designer-verbinden), inklusive `embed.scene.builder=false`. Nutzt du ein separates Maven-Repository, brauchen App-Build, Designer-Build und der in IntelliJ gestartete Prozess dessen Pfad.

1. Öffne `src/main/resources/de/neitzel/contactbook/view/ContactBook.fxml`. Wähle den Editor **Neitzel Designer** und darin **Build and Refresh**. Warte auf den erfolgreichen Build; der gewöhnliche IntelliJ-Build genügt nicht.
2. Wähle **Kontaktverwaltung · Beispieldaten** und **Interactive preview**. Anders als die unbefüllte App zeigt das Vorschaufenster `Ada Lovelace` und `Grace Hopper`. Ziehe das Fenster bei Bedarf breiter und höher, damit Schaltflächen und Detailfelder vollständig sichtbar sind. Wähle Ada und probiere die beiden Listen. Tippe einen neuen Namen, klicke **Speichern**, ändere ihn erneut und klicke **Laden**: Nur der Vorschau-Snapshot wird geladen.
3. Klicke in IntelliJ erneut auf **Interactive preview**. Der neue Prozess beginnt wieder mit Ada und Grace. Beende ihn mit **Stop preview**. Es wurde keine Benutzerdatei geschrieben.

Für einen zusätzlichen Build mit den drei Vorschautests: `mvn -B -ntp -Pdesigner-preview clean verify`. Die Tests prüfen die echten Views und die Provider; sie ersetzen keinen Test des registrierten IntelliJ-Editors. Bei einem fehlenden Editor, Build-Fehler oder leeren Beispielmenü hilft die [Diagnosetabelle im Rundgang](kontakt-designer.md#wenn-etwas-fehlt).