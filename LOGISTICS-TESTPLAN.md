# Logistics-Mode – Stand 01.12.2026 (Nachmittag) und was du testen kannst

Branch: `logistics` (nicht gepusht, nicht in `main`). Starten wie immer, dann **Strg+F5** im Browser
(der Dev-Server baut die Oberfläche nur beim Neustart neu, alter Stand bleibt sonst im Cache).

## Neu am 01.12.2026 (Nachmittag): Layout + Verlege-Regeln

| Thema | Was jetzt passiert |
|---|---|
| Umschalten Simple → Logistics | Die Factory wird **neu angeordnet**: Reihen folgen dem Fluss (alles geht nach unten, nur Nebenprodukte wie das Wasser des Blenders gehen zurück nach oben), Miner direkt über ihren Verbrauchern, Produkt unten, Reihenfolge so, dass sich möglichst wenig kreuzt. Auto setup (beide Modi) nutzt dasselbe Layout. „Lay belts again“ lässt die Maschinen stehen. |
| Junctions / Merger falsch gedreht | Nach dem Verlegen wird jedes Teil gedreht und seine gleichwertigen Seiten getauscht, bis jede Leitung auf der Seite rein / raus geht, wo sie herkommt / hinwill. Junctions dürfen dafür beide Ausgänge nutzen (die Maschine wird immer zuerst gefüllt). |
| Wasser-Rücklauf (Battery) | Ein zurückkommendes Wasser geht direkt in den freien Eingang der Junction der ersten Maschine (keine Extra-Junction mit Schleife mehr). |
| Merger-Ketten | Laufen jetzt **zu** den Verbrauchern hin (Plastik bei Computer lief erst weg und dann zurück). |
| Kleine Zacken | Splitter → Maschine und Teil → Teil sind gerade Linien (vorher fast überall zwei kleine Knicke). Die Belts sehen bei jedem Laden gleich aus (vorher zufällig je nach Zoom beim Messen). |
| Clear | Neuer Knopf in der Factory-Leiste: leert die Factory (Name, Platz, Modus bleiben, Strg+Z holt alles zurück). |
| MW + Takt | Maschinen im Logistics-Mode zeigen wieder „93.75 % · -29.38 MW“. |

Gemessen (Auto setup, Logistics): Motor 707 → 83 Knicke, 70 → 18 Kreuzungen, Belt-Länge −49 %;
Computer 893 → 213 Knicke, 116 → 61 Kreuzungen; Battery 58 → 39 Knicke.

### Testliste dazu

1. **Battery** Auto setup in Logistics → Wasser: Extraktor + Scrap-Wasser in eine Junction, Blender-Wasser direkt in
   die Junction über der Alumina-Raffinerie, keine Schleifen. Alumina Solution kommt von der richtigen Seite rein.
2. **Computer / Motor / Modular Frame** → Manifolds gerade, Merger-Ketten Richtung Verbraucher.
3. Simple-Factory mit Battery bauen (Auto setup), dann **Logistics** klicken → Factory wird neu angeordnet.
4. **Clear** in einer vollen Factory → leer, Strg+Z → alles wieder da. Danach Auto setup erneut.
5. Maschinen-Box im Logistics-Mode: Takt % und MW stehen unter dem Rezept.
6. Bekannt: die 4 Eingänge des Manufacturers kreuzen sich in der Splitter-Reihe darüber (bei 4 Leitungen in einer
   Reihe nicht vermeidbar).

## Was neu ist (seit dem letzten Commit 9d4918f)

| Thema | Was jetzt passiert |
|---|---|
| Factorys ließen sich nicht mehr bewegen | Ursache: ein alter Layout-Fehler irgendwo in der Welt (z. B. zwei Maschinen direkt übereinander aus der Zeit vor der Regel) hat **jede** Bewegung abgelehnt. Jetzt wird nur abgelehnt, was eine Änderung **neu** kaputt macht. Alte Fehler stören nicht mehr („Lay belts again“ räumt sie auf). |
| AI Expansion Server / Supercomputer froren den Tab ein | Logistics-Mode jetzt max. **120 Maschinen pro Factory** (alle Gruppen zusammen). Größere Auto-Setups bleiben im Simple-Mode mit Hinweis, Umschalten wird mit Meldung abgelehnt. (AI Expansion Server = 807 Gebäude, Supercomputer = 440.) |
| Belts durch Maschinen | Rundungsfehler im Router: bei krummen Zoomstufen bekam **kein** Belt eine Route. Behoben, jeder Belt wird geroutet. Gegenüberliegende Enden auf einer Linie = gerades Stück. |
| Leere Belts / Pipes zu „+ to outside“ | Sicherheits-Überläufe, auf denen nichts fließt, werden nicht gezeichnet. Ein Sicherheits-Splitter / eine Junction, die nur durchreicht (1 rein, 1 raus, Reserve leer), wird **gar nicht gezeichnet**: ein durchgehender Belt von der Quelle direkt in die Maschine (kein lila Stummel mehr). Sobald auf der Reserve etwas fließt, erscheinen Teil und Belt wieder. |
| Rücklauf-Wasser / Merger vor dem Verbraucher | Der Merger / die Junction direkt vor dem ersten Verbraucher ist gedreht: raus nach unten in die Maschine, die Leitung kommt auf der Seite rein, von der sie kommt (keine Schleife mehr wie bei Alclad oben). |
| Wasser / Pipes ineffizient (Alclad) | Ein Nebenprodukt weiter unten (z. B. Wasser aus der Aluminum-Scrap-Raffinerie) wird **direkt vor dem ersten Verbraucher** eingespeist, nicht unten an der Quelle. Hauptleitung bleibt kurz. Nur-von-außen-Versorgung, die passt = **eine** Pipe mit abzweigenden Junctions. |
| Lay belts again / Splitter-Richtung | Splitter-Reihen starten dort, wo die Leitung reinkommt: ein Splitter nimmt sie **von oben**, versorgt seine Maschine und verteilt **nach links und rechts** (gedrehte Splitter). Kein Umweg mehr. Maschinen bleiben beim Neu-Verlegen an ihrem Platz. |
| Maschinen direkt übereinander | Im Logistics-Mode nicht mehr möglich (mind. eine freie kleine Reihe), nebeneinander geht. |
| Raster | Alles im Logistics-Mode auf dem 65×80-Raster (4 breit × 3 hoch pro Zelle). Maschinen-Box so breit wie ihre Maschinen (min. 4 Spalten). |
| Punkt im Splitter-Symbol | entfernt |
| Auto setup | Überschuss standardmäßig „Use it in this factory“ (wo möglich). |
| Empty factory mit nur Splittern | Box geht jetzt um die Teile herum (war außerhalb). |
| Splitter-Anschlüsse beim Verbinden | sprangen ineinander (CSS-Fehler), behoben. |

## Testliste für morgen (jeweils im Logistics-Mode)

1. **Alte Welt laden** (mit deiner kaputten Factory von gestern): Factorys verschieben → muss gehen.
   Dann in der kaputten Factory „Lay belts again“ → sauber neu verlegt, Maschinen bleiben stehen.
2. **AI Expansion Server** per Auto setup in einer Logistics-Factory → kein Freeze, Hinweis „at most 120 machines …“,
   Factory bleibt Simple. Danach Simple → Logistics klicken → rote Meldung, nichts friert.
3. **Alclad Aluminum Sheet** per Auto setup → Wasser: Extraktor kommt von rechts in die gedrehte Junction und geht
   direkt nach unten in die Alumina-Raffinerie, das Rückwasser kommt von oben rein. Über der Foundry und der
   Aluminum-Scrap-Raffinerie keine einzelnen Splitter / Junctions mehr, kein lila irgendwo.
4. **Iron Ingot 150/min** (5 Smelter) → Leitung kommt mittig von oben, fächert nach links/rechts auf, alles 100 %.
5. **Belt-Routing**: herumzoomen, Belts dürfen nirgends durch Maschinen / Splitter laufen. Hover über einen Belt
   oder Splitter → nur zugehörige Belts hell.
6. **Maschine direkt unter eine andere ziehen** → „Leave at least one free row …“.
7. **Anzahl erhöhen** (z. B. Smelter 4 → 7) neben einer anderen Factory → nichts überlappt, Nachbarn rücken.
8. **Splitter platzieren** → Richtung → ↓ ← ↑ unten in der Leiste, Belts bleiben beim Drehen dran.
9. **Splitter mit Splitter verbinden ohne Maschine** → geht, Item kommt später von der ersten Maschine / dem Port.
10. **Maschine ohne Rezept** → freier „+“-Anschluss, Belt dran → Rezept wird gewählt, wenn nur eins passt.

## Bekannte offene Punkte

- **Belts übereinander** in sehr vollen Factorys: der Zufallstest zählt bis zu 44 übereinanderliegende Belt-Stücke
  bei ~500 Belts (Router vermeidet geteilte Spuren nur per Kosten, verbietet sie nicht).
- **Performance**: schon ~60 Gebäude brauchen ~2 s zum ersten Bild (Browser-Layout für jede Einzelmaschine,
  React-Flow-Messungen). Deshalb das 120er-Limit. Echte Lösung später: nur Sichtbares rendern / weniger DOM pro
  Maschine.
- Sicherheits-Überläufe für Nebenprodukt-Leitungen bleiben nötig (ohne sie stehen Ketten mit Rückführung auf 0 %,
  wie im Spiel). Sie sind nur unsichtbar, solange nichts fließt. Ein unsichtbares Teil belegt trotzdem seine kleine
  Zelle: dort etwas abzulegen gibt „There is already something at this place“.
- `PlanSessionTest` (nicht Logistics) schlägt zwischen 23 und 24 Uhr im Winter fehl („Kept until“-Datum einen Tag
  zu spät wegen Sommerzeit in 180 Tagen) – kleiner Bug auf `main`.

## Automatische Tests

- JUnit: `./mvnw test -Dtest='Logistics*Test'` (Logistics, Stress inkl. jedes Item auf 100 %, Timing) – grün.
- Browser (headless Edge, Dateien in `target/pl-uitest`, gehen bei `mvnw clean` verloren), Aufruf
  `node <script> http://localhost:8080`:
  `flow-lx-battery`, `flow-lx-fan`, `flow-lx-route`, `flow-lx-parts`, `flow-lx-open`, `flow-lx-manual`,
  `flow-logistics … Computer` – alle grün.
- Zufallstest: `node flow-lx-fuzz.mjs http://localhost:8080 <seed> <schritte>` – baut, verbindet, verschiebt
  (einzeln / mehrere / ganze Factorys), Auto setup, Anzahl, Balance, Lay again, Drehen, Löschen, Undo/Redo und prüft
  nach jedem Schritt: JS-/Server-Fehler, alle Belts geroutet, nichts durch Boxen, keine Überlappung, alles in der
  Factory-Box, Raster; zählt „unübersichtlich“ (Belts / Labels übereinander). Screenshots `fuzz-<seed>-*.png`.
  Gefundene und behobene Bugs: Box ohne Maschinen ignorierte Splitter, Belt-Routing scheiterte bei krummen Koordinaten.
