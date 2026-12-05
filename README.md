# Skull Guardian (Forge 1.20.1)

Cuando un jugador pasa a **modo espectador**, el servidor le manda a **todos los jugadores** la animación del
Guardián Calavera (pantalla completa + sonido, ~7 s). Calavera pixel-art con fondo transparente (se ve el gameplay) morada de ojos rojos en perspectiva, rayos rojos/violetas, luz roja y glitch final (sin manos).

- Minecraft **1.20.1**, Forge **47.3.0** (cualquier 47.x), Java 17.
- Va en la carpeta `mods` del **servidor** y de los **clientes**. Los jugadores que no lo tengan pueden entrar igual,
  pero no verán ni oirán la animación.
- Funciona con `/gamemode spectator`, F3+N, plugins/mods que cambien el modo, etc.

## Compilar con GitHub (sin instalar nada)
1. Crea un repositorio nuevo en GitHub y sube **todo el contenido** de esta carpeta (incluida `.github/`).
2. Entra en la pestaña **Actions** → se ejecuta solo "Build mod" (también con *Run workflow*).
3. Al terminar (unos minutos), abre la ejecución y descarga el artefacto **skullguardian-jar**: ahí está
   `skullguardian-1.1.3.jar`.
4. Para publicar una release con el jar: crea un tag, p. ej. `git tag v1.0.0 && git push --tags`.

## Configuración
- Servidor: `config/skullguardian-common.toml`
  - `playForEveryone` (true) · `includeTriggeringPlayer` (true) · `cooldownSeconds` (0)
- Cliente: `config/skullguardian-client.toml` → `enabled`, `volume`.

## Animaciones y comandos
- **Guardián Calavera** (la de siempre, mejorada): se reproduce al pasar a espectador.
- **Momento Revil** (nueva): misma animación y duración (10,4 s) que el video de referencia, con la calavera nueva. Suena una canción en bucle que NO se detiene sola: sigue sonando aunque la animación termine, hasta usar `/skullguardian stopmomento`.
- **Vista previa**: reproduce las dos animaciones seguidas, con un rótulo "Vista previa 1/2 · …".

| Comando | Qué hace | Permiso |
|---|---|---|
| `/skullguardian play [jugadores]` | Guardián Calavera | OP |
| `/skullguardian momentorevil [jugadores]` | Momento Revil | OP |
| `/skullguardian preview` | Vista previa de las 2 (solo la ves tú) | todos |
| `/skullguardian preview <jugadores>` | Vista previa para otros | OP |
| `/skullguardian stopmomento` o `/skullguardian stop` | Detiene el Momento Revil y su música (solo a ti) | todos |
| `/skullguardian stopmomento <jugadores>` | Lo detiene a otros | OP |

## Cambiar las animaciones
- Guardián Calavera: hojas en `textures/anim/` (`sheet_00`…`sheet_13`, 10 frames cada una, 640x360, 20 fps; 140 frames) y sonido `sounds/animation.ogg`.
  Se generan con `tools/render_animation.py` (`pip install pillow numpy scipy`). El dibujo de la calavera
  (mapa de pixeles de la referencia) está en `tools/skullmap.py`; la paleta morada, los ojos rojos, los rayos
  y la luz roja están en `tools/render_animation.py`.
- Momento Revil: hojas en `textures/anim2/` (`sheet_00`…`sheet_25`, 10 frames cada una, 640x360, 25 fps; 259 frames) y canción en bucle `sounds/momento.ogg` (se repite hasta usar el comando de detener).
  Se generan con `python3 tools/render_momento.py video.mp4` (necesita ffmpeg).
- Los scripts `render_*` escriben frames sueltos (`f000.png`…); después ejecuta `python3 tools/pack_sheets.py` para
  empaquetarlos en hojas y borrar los sueltos.
- Si cambias FPS, número de frames o resolución, actualiza el enum `Anim` y `FRAME_W/FRAME_H/SHEET_COLS/PER_SHEET` de
  `client/ClientAnimation.java` (y las constantes de `pack_sheets.py`).

## Compilar en tu PC (opcional)
Con Gradle 8.1.1+ y JDK 17: `gradle build` → `build/libs/skullguardian-1.1.3.jar`.
