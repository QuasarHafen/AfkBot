# AFK Bot – Fabric-Mod für Minecraft 26.3

Eine reine Client-Mod für deine AFK-Instanz. Sie sorgt dafür, dass der AFK-Account nach einem Server-Restart von selbst wieder auf den Server kommt. Außerdem erledigt sie kleine Aufgaben wie ein Bot: Kisten nach einem Item durchsuchen, eine bestimmte Anzahl herausnehmen und sich danach ausloggen und ausgeloggt bleiben.

Auf dem Server muss nichts installiert werden.

---

## Inhalt

1. [Funktionen](#funktionen)
2. [Voraussetzungen](#voraussetzungen)
3. [Installation](#installation)
4. [Schnellstart](#schnellstart)
5. [Befehle im Spiel](#befehle-im-spiel)
6. [Fernsteuerung per Chat / `/msg`](#fernsteuerung-per-chat--msg)
7. [Auto-Reconnect im Detail](#auto-reconnect-im-detail)
8. [Kisten-Aufgabe im Detail](#kisten-aufgabe-im-detail)
9. [Konfiguration (`config/afkbot.json`)](#konfiguration-configafkbotjson)
10. [Einschränkungen](#einschränkungen)
11. [Fehlerbehebung](#fehlerbehebung)
12. [Selbst bauen](#selbst-bauen)
13. [Projektaufbau](#projektaufbau)

---

## Funktionen

| Funktion | Beschreibung |
|---|---|
| **Auto-Reconnect** | Nach Kick, Timeout oder Server-Restart wird automatisch neu verbunden. Klappt es nicht, wird die Wartezeit jedes Mal länger. |
| **Auto-Join beim Start** | Beim Start von Minecraft wird automatisch der zuletzt besuchte Server betreten, z. B. nach einem Absturz der Instanz. |
| **Kisten durchsuchen** | Kisten, Doppelkisten, Fässer und Shulkerkisten in Reichweite werden nach einem Item durchsucht. Die Mod nimmt **genau** die gewünschte Anzahl heraus. |
| **Logout & offline bleiben** | Nach der Aufgabe loggt sich der Bot aus. Er verbindet sich nicht wieder neu, bis du selbst wieder joinst. |
| **Fernsteuerung** | Freigegebene Spieler (z. B. dein Hauptaccount) können den Bot per Chat oder `/msg` steuern. Der Bot antwortet per `/msg`. |

---

## Voraussetzungen

- **Minecraft 26.3**
- **Fabric Loader** ab 0.20.0
- **Fabric API** ab 0.161.0+26.3
- **Java 25** (bringen Minecraft-Launcher, Prism und Modrinth App ohnehin mit)

---

## Installation

1. `afkbot-1.0.0.jar` unter [Releases](../../releases) herunterladen oder selbst bauen (siehe [Selbst bauen](#selbst-bauen)).
2. In den `mods`-Ordner der AFK-Instanz kopieren:
   - **Modrinth App:** `%APPDATA%\ModrinthApp\profiles\<Profilname>\mods`
   - **Prism Launcher:** `%APPDATA%\PrismLauncher\instances\<Instanz>\minecraft\mods`
   - **Offizieller Launcher:** `%APPDATA%\.minecraft\mods`
3. Die Instanz starten. Beim ersten Start legt die Mod `config/afkbot.json` an.

> Installiere die Mod nur auf der AFK-Instanz. Auf deinem normalen Spiel-Client würde sonst auch der Auto-Join beim Start greifen. Du kannst ihn dort mit `/afkbot startjoin off` abschalten.

---

## Schnellstart

1. **AFK-Instanz starten und einmal normal dem Server beitreten.** Die Mod merkt sich dabei automatisch die Serveradresse.
2. **Den AFK-Account so hinstellen, dass die Kisten in Reichweite sind** (ca. 4–5 Blöcke). Der Bot läuft nicht herum.
3. **Optional: deinen Hauptaccount für die Fernsteuerung freigeben.**
   ```
   /afkbot owner add DeinHauptaccount
   ```
4. Fertig. Ab jetzt:
   - Startet der Server neu, kommt der Bot nach ca. 15 s von selbst wieder.
   - Mit `/afkbot take diamond 32` (oder per `/msg` vom Hauptaccount) holt er 32 Diamanten aus den Kisten und loggt sich danach aus.

---

## Befehle im Spiel

Alle Befehle sind Client-Befehle. Sie werden **nicht** an den Server geschickt und funktionieren daher auch ohne Rechte auf dem Server.

| Befehl | Wirkung |
|---|---|
| `/afkbot` | Zeigt eine kurze Hilfe. |
| `/afkbot take <item> <anzahl>` | Durchsucht die Kisten in Reichweite und nimmt `<anzahl>` Stück. Ob er danach ausloggt, bestimmt `logoutAfterTask` (Standard: ja). |
| `/afkbot take <item> <anzahl> logout` | Wie oben, loggt danach **immer** aus und bleibt offline. |
| `/afkbot take <item> <anzahl> bleiben` | Wie oben, bleibt danach **online**. |
| `/afkbot stop` | Bricht die laufende Aufgabe ab, auch einen geplanten Logout. |
| `/afkbot status` | Zeigt Fortschritt, Reconnect-Status, gespeicherten Server und Owner. |
| `/afkbot logout` | Sofort ausloggen und offline bleiben. |
| `/afkbot reconnect on\|off` | Auto-Reconnect ein- oder ausschalten. |
| `/afkbot startjoin on\|off` | Auto-Join beim Spielstart ein- oder ausschalten. |
| `/afkbot radius <1-6>` | Suchradius für Kisten in Blöcken. |
| `/afkbot owner add <name>` | Spieler darf den Bot per Chat steuern. |
| `/afkbot owner remove <name>` | Freigabe entfernen. |
| `/afkbot owner list` | Freigegebene Spieler anzeigen. |

**Item-Angabe:** Der Name wird per Tab vervollständigt, z. B. `diamond`, `minecraft:iron_ingot` oder `farmersdelight:tomato`. Modded Items funktionieren auch.

**Anzahl:** 1 bis 100000. Wie viel er wirklich tragen kann, hängt von der Stapelgröße ab (Vanilla: 36 × 64 = 2304, mit StackSizeTweaks bei 256er-Stapeln 36 × 256 = 9216). Ist das Inventar voll, hört er mit „Inventar ist voll“ auf.

### Beispiele

```
/afkbot take diamond 32
/afkbot take iron_ingot 200 bleiben
/afkbot take minecraft:golden_carrot 64 logout
/afkbot radius 5
```

---

## Fernsteuerung per Chat / `/msg`

Damit kannst du den Bot von deinem Hauptaccount aus steuern, ohne die AFK-Instanz anzufassen.

### Einrichten

Auf der **AFK-Instanz**:
```
/afkbot owner add DeinHauptaccount
```

### Benutzen

Von deinem **Hauptaccount**, entweder als Flüstern:
```
/msg AfkAccountName !afkbot take diamond 32
```
oder ganz normal im öffentlichen Chat:
```
!afkbot take diamond 32
```

| Chat-Befehl | Wirkung |
|---|---|
| `!afkbot take <item> <anzahl> [logout\|bleiben]` | Wie `/afkbot take`. Der Item-Name ohne `minecraft:` reicht. |
| `!afkbot stop` | Aufgabe abbrechen |
| `!afkbot status` | Status abfragen |
| `!afkbot logout` | Ausloggen und offline bleiben |

Der Bot antwortet per `/msg` mit dem Ergebnis, z. B.:
```
Fertig: 32/32 minecraft:diamond aus 6 Kiste(n) genommen.
```

### Sicherheit

- Nur Spieler in der `owners`-Liste werden beachtet. **Ist die Liste leer, ist die Fernsteuerung komplett aus.**
- Der Absender wird über die **signierte Chat-Nachricht** des Servers bestimmt, nicht über den Text. Niemand kann sich also als Owner ausgeben, indem er z. B. `<DeinName>` in den Chat schreibt.
- Den Präfix `!afkbot` kannst du in der Config über `chatPrefix` ändern.

---

## Auto-Reconnect im Detail

### Ablauf

1. Wird die Verbindung getrennt, erscheint der normale „Verbindung getrennt“-Bildschirm.
2. Oben blendet die Mod einen Knopf ein: **„Auto-Reconnect in 15s (klicken = abbrechen)“**.
3. Nach Ablauf verbindet die Mod neu.
4. Ist der Server noch nicht wieder da, startet der nächste Versuch mit längerer Wartezeit:

   | Versuch | Wartezeit (Standard) |
   |---|---|
   | 1 | 15 s |
   | 2 | 30 s |
   | 3 | 60 s |
   | 4+ | 120 s (Maximum) |

5. Nach einem erfolgreichen Join beginnt die Zählung wieder von vorn.

### Abbrechen

- Auf den Countdown-Knopf klicken, **oder**
- den Bildschirm verlassen („Zurück zur Serverliste“), **oder**
- dauerhaft: `/afkbot reconnect off`.

### Die „offline bleiben“-Sperre (`stayOffline`)

Loggt sich der Bot **absichtlich** aus (nach einer Aufgabe oder per `logout`), setzt er `stayOffline = true` und speichert das in der Config. Solange die Sperre gilt:

- gibt es **keinen** Auto-Reconnect,
- gibt es **keinen** Auto-Join beim Spielstart, auch nach einem Neustart der Instanz.

Die Sperre wird **automatisch aufgehoben**, sobald du selbst wieder einem Server beitrittst. Danach ist alles wieder scharf.

### Welcher Server?

Bei jedem Join speichert die Mod die Adresse (`lastServerIp`). LAN-Welten und Realms werden ignoriert. Beim Reconnect wird, wenn möglich, der Eintrag aus deiner Serverliste verwendet. So bleibt z. B. „Server-Ressourcenpaket: Aktiviert“ erhalten, und der Bot bleibt nicht an einer Abfrage hängen.

---

## Kisten-Aufgabe im Detail

### Was wird durchsucht?

- Kisten, Redstone-Truhen (Trapped Chests), **Doppelkisten** (nur einmal geöffnet), Fässer und Shulkerkisten (platziert)
- Nur Behälter, die der Spieler **vom aktuellen Standort aus erreichen** kann (Interaktionsreichweite, normalerweise ca. 4,5 Blöcke) und die im Suchradius liegen
- Reihenfolge: die nächste Kiste zuerst

**Nicht** durchsucht werden Endertruhen, Öfen, Trichter, Spender sowie Behälter aus anderen Mods (z. B. Rucksäcke).

### Ablauf

1. Der Bot dreht den Kopf zur Kiste, wie ein echter Spieler.
2. Er öffnet die Kiste per Rechtsklick und wartet kurz, bis der Inhalt geladen ist.
3. Er nimmt Items heraus:
   - **Passt der ganze Stapel noch:** Shift-Klick.
   - **Wird nur ein Teil gebraucht:** Er nimmt den Stapel auf und legt genau die benötigte Menge per Rechtsklick einzeln in einen freien Inventarplatz. Den Rest legt er zurück.
4. Er schließt die Kiste und geht zur nächsten.
5. Fehlen nach der letzten Kiste noch Items, wartet er `retryWaitSeconds` (Standard 5 Minuten), sucht die Kisten neu und holt nur noch den Rest. Das wiederholt er, bis die Anzahl erreicht ist (oder `maxRetries` erreicht / `/afkbot stop`).
6. Hat er genug, meldet er das Ergebnis im Chat (und per `/msg` an den Auftraggeber).
7. Ist Logout aktiv: nach 2 Sekunden ausloggen und offline bleiben.

### Zählweise

Gezählt wird der **Zuwachs** im Inventar gegenüber dem Start der Aufgabe. Hat der Bot schon 10 Diamanten dabei, endet `take diamond 32` mit 42 Diamanten im Inventar.

### Was passiert, wenn ...

| Situation | Verhalten |
|---|---|
| Nicht genug Items in den Kisten | Er nimmt alles, was da ist, meldet „20/32 …, es fehlen noch 12. Warte 5 min …“ und schaut nach 5 Minuten wieder nach. Das läuft, bis 32 erreicht sind. Mit `retryWaitSeconds: 0` hört er wie früher sofort auf. |
| Inventar voll | Er bricht ab (ohne Warten, das würde nichts ändern), meldet „Inventar ist voll“ und loggt aus (falls aktiv). |
| Kiste lässt sich nicht öffnen (Block darüber, Claim, gesperrt) | Nach 3 Sekunden überspringt er sie und macht mit der nächsten weiter. |
| Keine Kisten in Reichweite | Die Aufgabe startet gar nicht erst, mit Meldung. |
| Verbindung bricht während der Aufgabe ab (Kick, Restart) | Die Aufgabe wird gemerkt. Nach dem Reconnect auf denselben Server macht er weiter und holt nur noch den Rest. |

---

## Konfiguration (`config/afkbot.json`)

Die Datei liegt im `config`-Ordner der Instanz. Änderungen per Hand werden beim nächsten Spielstart übernommen. Die meisten Werte lassen sich auch mit `/afkbot …` im Spiel ändern.

```json
{
  "autoReconnect": true,
  "reconnectDelaySeconds": 15,
  "maxReconnectDelaySeconds": 120,
  "autoJoinOnStartup": true,
  "stayOffline": false,
  "lastServerIp": "mein.server.de",
  "lastServerName": "Mein SMP",
  "chestRadius": 4,
  "actionDelayTicks": 3,
  "clicksPerAction": 2,
  "logoutAfterTask": true,
  "retryWaitSeconds": 300,
  "maxRetries": 0,
  "owners": ["DeinHauptaccount"],
  "chatPrefix": "!afkbot",
  "replyToOwner": true
}
```

| Option | Standard | Bedeutung |
|---|---|---|
| `autoReconnect` | `true` | Nach einer Trennung automatisch neu verbinden. |
| `reconnectDelaySeconds` | `15` | Wartezeit vor dem ersten Versuch. Verdoppelt sich bei jedem Fehlversuch. |
| `maxReconnectDelaySeconds` | `120` | Obergrenze der Wartezeit. |
| `autoJoinOnStartup` | `true` | Beim Spielstart (Titelbildschirm) automatisch `lastServerIp` beitreten. |
| `stayOffline` | `false` | Wird vom Bot gesetzt, wenn er sich absichtlich ausloggt. Auf `false` setzen, um die Sperre per Hand aufzuheben. |
| `lastServerIp` | – | Zuletzt besuchter Server. Wird beim Join automatisch gesetzt. |
| `lastServerName` | `"AFK Server"` | Anzeigename dazu. |
| `chestRadius` | `4` | Suchradius in Blöcken. Mehr als die Reichweite bringt nichts. |
| `actionDelayTicks` | `3` | Pause zwischen Aktionen (20 Ticks = 1 s). **Erhöhen, wenn Anti-Cheat meckert.** |
| `clicksPerAction` | `2` | Klicks pro Aktion beim einzelnen Abzählen. Niedriger heißt langsamer und unauffälliger. |
| `logoutAfterTask` | `true` | Standardverhalten von `take` ohne `logout`/`bleiben`. |
| `retryWaitSeconds` | `300` | Fehlen nach allen Kisten noch Items: so lange warten, dann neu suchen. `0` = nicht warten, sofort aufhören. |
| `maxRetries` | `0` | Wie oft höchstens neu gesucht wird. `0` = unbegrenzt, bis die Anzahl erreicht ist. |
| `owners` | `[]` | Spieler, die per Chat steuern dürfen. Leer heißt Fernsteuerung aus. |
| `chatPrefix` | `"!afkbot"` | Präfix für Chat-Befehle. |
| `replyToOwner` | `true` | Antworten per `/msg` an den Auftraggeber schicken. |

---

## Einschränkungen

- **Keine Wegfindung.** Der Bot bewegt sich nicht, die Kisten müssen vom AFK-Platz aus erreichbar sein.
- **Gesucht wird nur nach dem Item-Typ.** Verzauberungen, Namen und andere Daten werden ignoriert. `take enchanted_book 1` nimmt irgendein verzaubertes Buch.
- **Kein Inhalt von Shulkerkisten in Kisten.** Items in Shulkerkisten, die selbst in einer Kiste liegen, werden nicht gefunden.
- **Die Chat-Steuerung hängt vom Server ab.** Sie funktioniert mit Vanilla-Chat und -`/msg`. Manche Chat- oder Essentials-Plugins verschicken Nachrichten als „Systemnachricht“ ohne Absender. Dann reagiert der Bot nicht. Die `/afkbot`-Befehle auf der AFK-Instanz selbst gehen immer.
- **Das Antworten nutzt `/msg`.** Gibt es den Befehl auf dem Server nicht, kommt keine Antwort. Dann `replyToOwner` auf `false` setzen.
- **Kein Anti-AFK.** Die Mod bewegt den Spieler nicht, um AFK-Kicks zu verhindern. Nach einem AFK-Kick verbindet sie sich aber wieder neu.
- **Serverregeln beachten.** Manche Server verbieten Bots oder Auto-Reconnect-Mods. Auf deinem eigenen Server entscheidest du selbst.

---

## Fehlerbehebung

| Problem | Lösung |
|---|---|
| Bot verbindet nach Restart nicht neu | `/afkbot status` prüfen: Ist `Reconnect: an` und ein Server gespeichert? Eventuell ist `stayOffline` gesetzt (nach einer Aufgabe gewollt). Einmal selbst joinen hebt das auf. |
| Kein Countdown auf dem Trennungs-Bildschirm | Wie oben. Außerdem: Wurde der Bildschirm sofort weggeklickt? Das bricht den Reconnect ab. |
| „Keine Kisten in Reichweite“ | Näher an die Kisten stellen oder `/afkbot radius 5`. Die Reichweite (ca. 4,5 Blöcke) gilt trotzdem. |
| Kisten werden übersprungen | Block über der Kiste, Katze darauf, Claim-Schutz (z. B. Open Parties and Claims) oder gesperrte Kiste. |
| Kick wegen „Invalid move“ / Anti-Cheat | `actionDelayTicks` erhöhen (z. B. 6–10), `clicksPerAction` auf 1 setzen. |
| Bot reagiert nicht auf `/msg` | Steht der Name in `/afkbot owner list`? Stimmt der Präfix? Siehe auch die Einschränkung zur Chat-Steuerung. |
| Bot hängt nach Reconnect an der Ressourcenpaket-Frage | Einmal per Hand joinen, das Paket akzeptieren und den Server in der Serverliste behalten. |

Die Mod schreibt alles mit dem Präfix `[AfkBot]` ins Log: `logs/latest.log` der Instanz.

---

## Selbst bauen

Du brauchst ein **JDK 25** (z. B. [Eclipse Temurin](https://adoptium.net/) oder über IntelliJ unter `%USERPROFILE%\.jdks`). Gradle lädt der Wrapper selbst herunter.

**PowerShell:**
```powershell
$env:JAVA_HOME = "C:\Pfad\zu\jdk-25"
.\gradlew.bat build
```

**Linux / macOS / Git Bash:**
```bash
JAVA_HOME=/pfad/zu/jdk-25 ./gradlew build
```

Ergebnis: `build/libs/afkbot-1.0.0.jar`

Zum Testen in einem Entwicklungs-Client: `.\gradlew.bat runClient`.

### Versionen

Die Versionen stehen in [gradle.properties](gradle.properties):

| Eigenschaft | Wert |
|---|---|
| `minecraft_version` | 26.3 |
| `loader_version` | 0.20.1 |
| `loom_version` | 1.19-SNAPSHOT |
| `fabric_api_version` | 0.161.0+26.3 |

Ab Minecraft 26.1 ist das Spiel nicht mehr verschleiert. Der Code nutzt daher direkt die offiziellen Mojang-Namen, es gibt keine Mappings.

---

## Projektaufbau

```
AfkBot/
├── build.gradle                 Build-Skript (Fabric Loom)
├── gradle.properties            Versionen
├── settings.gradle
├── gradlew / gradlew.bat        Gradle-Wrapper
└── src/main/
    ├── resources/
    │   └── fabric.mod.json      Mod-Metadaten (nur Client)
    └── java/dev/afkbot/
        ├── AfkBot.java          Einstieg: Befehle, Events, Chat-Fernsteuerung, Logout
        ├── AutoReconnect.java   Reconnect-Countdown, Auto-Join beim Start
        ├── ChestTask.java       Kisten finden, öffnen, Items abzählen
        └── BotConfig.java       Laden/Speichern von config/afkbot.json
```

### Wie es intern funktioniert

- **`AfkBot`** registriert die Fabric-Events:
  - `ClientTickEvents.END_CLIENT_TICK`: Taktgeber für Reconnect, Aufgabe und Logout
  - `ScreenEvents.AFTER_INIT`: blendet den Countdown-Knopf auf dem `DisconnectedScreen` ein und erkennt den ersten `TitleScreen`
  - `ClientPlayConnectionEvents.JOIN`: merkt sich den Server und hebt `stayOffline` auf
  - `ClientReceiveMessageEvents.CHAT`: Fernsteuerung, prüft den signierten Absender
  - `ClientCommandRegistrationCallback`: die `/afkbot`-Befehle
- **`AutoReconnect`** baut die Verbindung mit `ConnectScreen.startConnecting(...)` auf, genau wie der Knopf in der Serverliste.
- **`ChestTask`** ist ein kleiner Zustandsautomat:
  `NEXT_CHEST → OPEN → WAIT_OPEN → SETTLE → TRANSFER → CLOSE → …`.
  Er öffnet Kisten über `MultiPlayerGameMode.useItemOn` und verschiebt Items über `handleContainerInput`. Das sind dieselben Pakete wie bei echten Klicks.
- **Ausloggen** nutzt `Minecraft.disconnectFromWorld(...)`, genau wie der „Verbindung trennen“-Knopf im Pausemenü.
