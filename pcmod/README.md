# PC Mod (Fabric, Minecraft 26.3)

Desktop computers with a built-in web browser. Source project - **not compiled or tested yet** (see "Verify first").

## Build
Easiest path: generate a fresh 26.3 project at https://fabricmc.net/develop (Java 25, Loom 1.17, Gradle 9.6),
then copy `src/` over the generated one. Or use the included `build.gradle` (needs a Gradle 9.6 wrapper: `gradle wrapper`).
`./gradlew build` -> `build/libs/pcmod-1.0.0.jar`. Install on the client AND server with Fabric API.
Re-generate assets any time: `python3 tools_generate_assets.py`.

## Gameplay
- Computer Processor: copper/redstone/gold ingot. Computer: `IGI / CPC / IRI` (iron, glass pane, copper, processor, redstone).
- Colours: beige, black, white (swap with dye/sand, shapeless).
- Power: a computer needs redstone signal next to it. Standard 4+, Low-power upgrade 1+, High-performance 8+.
- Right-click with an upgrade item to change hardware. Low-power: 2 tabs, slow boot. High-performance: 8 tabs, fast boot.
- Right-click empty-handed to open the monitor. Power button, boot/shutdown animations, tabs (Ctrl+T/W), address bar (Ctrl+L),
  back/forward/refresh(F5)/home, bookmarks (* or Ctrl+D, B panel, "Set as home"), scrolling, loading bar + spinner.
- Bookmarks, homepage and hardware tier are stored in the block entity (saved with the world, per computer).

## Browser design
Embedding real Chromium (e.g. via the MCEF library) is possible on the client but is a heavy native dependency that I
couldn't verify for 26.3, so this build ships a built-in browser: fetches pages client-side (java.net.http), parses HTML into
text + clickable links. No images, CSS or JavaScript, so modern JS-heavy sites will look bare or empty. Search uses DuckDuckGo's HTML page
(configurable). Config: `config/pcmod.json` -> `searchUrl`, `allowlist`, `blocklist`. Local-network addresses are blocked by default.
Multiplayer: the server only stores block state/bookmarks; each player's browser runs on their own client.

## Verify first (written against 26.x API notes, no compiler available)
Most likely to need small fixes on first compile:
- `ComputerScreen`: `GuiGraphicsExtractor.text(...)`/`fill(...)`, `MouseButtonEvent`/`KeyEvent`/`CharacterEvent` accessors,
  `keyboardHandler.getClipboard()`.
- `PcMod`: `FabricBlockEntityTypeBuilder`, `PayloadTypeRegistry.clientboundPlay()/serverboundPlay()` (renamed in recent Fabric API).
- `ComputerBlock`: `neighborChanged` signature (`Orientation`), `useItemOn` return values.
- Block model/blockstate partial-property matching (`facing,on` without `powered`).
- Sounds: vanilla sounds are used as placeholders (no custom .ogg files shipped).

## Build the jar in the cloud (no install)
1. Create a free GitHub account and a new repository.
2. Upload everything in this folder (including the hidden `.github` folder) to it.
3. Open the repo's **Actions** tab -> **build** -> wait for the green check.
4. Click the run, scroll to **Artifacts**, download **pcmod-jar**. Unzip it to get `pcmod-1.0.0.jar`.
If the run is red, open it and copy the error text.
