# BTE Road Path (Fabric, Minecraft 26.3)

## .jar bauen – Weg A: GitHub (nichts installieren)
1. Auf github.com ein neues Repository anlegen.
2. Den Inhalt dieses Ordners hochladen. Wichtig: auch `.github/workflows/build.yml`
   (falls der Upload den Punkt-Ordner auslässt: "Add file > Create new file", als Name
   `.github/workflows/build.yml` eintippen und den Inhalt einfügen).
3. Reiter "Actions" > neuester Lauf "build" > unten "bte-roadpath" herunterladen und entpacken.

## .jar bauen – Weg B: am PC
JDK 25 und Gradle 9.8.2 installieren, in diesem Ordner `gradle build` ausführen.
Ergebnis: `build/libs/bte-roadpath-1.0.0.jar`

## Installieren
Die .jar zusammen mit Fabric API (für 26.3) in den `mods`-Ordner legen.

## Benutzen
1. Im Straßenplaner den Pfad zeichnen, "Pfad kopieren".
2. Im Spiel die Holzaxt (WorldEdit) in die Hand nehmen.
3. `/road orange_wool`
4. Nicht bewegen, bis "Fertig" erscheint.

`/road stop` bricht ab. Bei einer Pause: `/road weiter` (klickt an deiner jetzigen Position
und macht mit dem nächsten Punkt weiter) oder `/road nochmal` (wiederholt den /tpll).

Zum ersten Test: kurzer Pfad mit 3 Punkten.
