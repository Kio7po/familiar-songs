# Mod icon tools

Tools that made `icon-rendered.png`, a rendered alternative to the mod icon (not in use). They are not part of the build.

## 1. Render the ocarina in 3D

`IconRenderer.java` renders the ocarina item with the game's own item renderer, at the angle set by `YAW` and `PITCH` (now 30° to the left and 30° from above, orthographic). The result is `neoforge/run/icons/ocarina.png`, 1024×1024 with a transparent background.

1. Copy `IconRenderer.java` to `neoforge/src/main/java/io/github/kio7po/familiarsongs/neoforge/client/`.
2. In the constructor of `FamiliarSongsNeoForgeClient`, add:
   ```java
   net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
           (net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> IconRenderer.tick());
   ```
3. Run `./gradlew :neoforge:runClient`. The game opens, renders the image on the title screen and closes. Without a display (for example in a container), run it under a virtual one: `LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a ./gradlew :neoforge:runClient`.
4. Undo steps 1 and 2.

## 2. Compose the icon

`compose.py` (Python 3 with Pillow) adds the background, the note pattern, the shadow, the outline and the border, and writes the 256×256 icon. Colours, sizes and the pattern are constants at the top of the script.

```bash
python3 tools/icon/compose.py neoforge/run/icons/ocarina.png common/src/main/resources/assets/familiarsongs/textures/gui/sprites/ocarina/clef.png tools/icon/icon-rendered.png
```
