# OfflineSkins Fix (Fabric 1.21.4)

📖 **[Guida rapida](GUIDA.md)** · [Jar](../../releases)

Un guardaroba dentro Minecraft: scegli, disegna o scarica la tua skin, e chi gioca con te la vede subito. Senza account Mojang.

![L'editor di skin](docs/editor.png)

- **Pulsante "Skin"** nel menu principale e nel menu di pausa.
- **Editor**: disegno sul modello 3D e sul foglio, matita, gomma, riempi, contagocce, schiarisci, scurisci, grana, specchio, due strati,
  braccia sottili o larghe, annulla e ripeti.
- **Online**: galleria pubblica di MineSkin con ricerca e filtri (braccia, strato esterno, colore), oppure la skin di un account Minecraft.
- **Amici**: le skin degli altri giocatori, da copiare o modificare.
- **Su tutti i PC**: la skin indossata e quelle salvate vengono scritte sul computer di ogni giocatore del mondo, che deve avere questa mod.
- **Solo per me**: puoi vedere te stesso o un altro giocatore con una skin diversa, solo sul tuo PC. Un interruttore le mostra o le nasconde.
- Ogni giocatore appare con il suo file anche quando una mod per i mantelli (Capes, CICADA) risponderebbe prima di OfflineSkins.

## Come funziona

- `cachedImages/skins/<nome>.png` è la skin indossata, `cachedImages/skins/presets/<nome>/` contiene quelle salvate, `cachedImages/skins/local/` quelle viste solo su
  questo PC, che non vengono mai inviate.
- La skin ufficiale dell'account Minecraft non viene mai modificata: chi non ha la mod continua a vedere quella.
- Chi entra manda le proprie skin a chi ospita, che le passa agli altri. Nomi e immagini ricevuti vengono controllati prima di scrivere
  sul disco, e un giocatore può cambiare solo le proprie skin.

## Limiti

- Mondi aperti in LAN. Su un server dedicato la mod non funziona: ognuno vede solo i file sul proprio PC.
- Solo skin 64x64 (le vecchie 64x32 vengono convertite). Quelle in alta definizione restano a OfflineSkins.
- Un preset eliminato fuori dal mondo non viene eliminato sugli altri PC.
- La galleria di MineSkin è fatta dagli utenti e questa mod non la modera. Parole e nomi cercati vengono inviati a MineSkin o a Mojang.
- Le teste piazzate come blocco non sono toccate.

## Compilare

Java 21, e `offlineskins-1.21.4-v1-fabric.jar` in `lib/` (solo per i test): `./gradlew build`, `./gradlew runClientGameTest`.
Prova con due giochi collegati: `./gradlew runHostGameTest` e, insieme, `./gradlew runGuestGameTest`.

Licenza MIT. Mod indipendente, non affiliata a OfflineSkins, MineSkin o Mojang.
