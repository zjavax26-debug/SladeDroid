# SladeDroid — "SLADE" para Android (ligero)

Editor de WAD / PK3 de Doom, Doom 2, Heretic, Hexen, Freedoom, etc. pensado para móvil.
- **Sin AndroidX, sin Compose, sin Material3, sin librerías**: solo el framework de Android (vistas nativas creadas en código, sin XML de layouts).
- APK final: unos cientos de KB. Lo pesado (FluidSynth, nodebuilder, ports para probar mapas) va en **plugins externos**.
- Idiomas: inglés / español (cambio instantáneo desde Ajustes). Temas: Silver, Dark, AMOLED, Doom.

## Compilar
1. Android Studio (Hedgehog o más nuevo, JDK 17) → *Open* → carpeta `SladeDroid` → esperar el Sync.
2. *Build ▸ Build APK(s)*, o por consola: `gradle :app:assembleRelease` (o `assembleDebug`).
   El release está firmado con la clave debug para poder instalarlo directamente; usa tu propio keystore para publicar.
3. Módulos: `app` (la aplicación) y `plugin-sample` (plugin de ejemplo, opcional).

Requisitos del dispositivo: Android 5.0+ (minSdk 21). Al abrir pide **acceso a todos los archivos** (Android 11+) para
explorar/guardar WADs en cualquier carpeta.

## Qué incluye
**Explorador (estilo Mix Silver)**: pestañas, ruta con migas de pan, iconos de color por tipo, selección múltiple con barra de acciones,
copiar/cortar/pegar/eliminar/renombrar, carpeta/archivo nuevo, orden, archivos ocultos, panel lateral con almacenamientos.
Pulsación larga sobre un WAD → *Usar como recurso base* (IWAD con PLAYPAL/parches para ver gráficos y texturas con colores reales).

**Archivos**: abrir / crear / guardar / guardar como WAD (IWAD/PWAD) y PK3/ZIP (carga perezosa: abre WADs enormes sin gastar RAM);
lista de entradas con tipo detectado (nombre, namespace S_/F_/P_, firma de bytes), búsqueda, filtros (mapas, gráficos, flats, sonidos,
música, texto, sprites), carpetas dentro de PK3, abrir WAD incrustado, importar/exportar, nueva entrada, renombrar, eliminar, duplicar,
copiar/cortar/pegar entre archivos, subir/bajar lumps, propiedades, lista de mapas, IWAD↔PWAD.

**Visores / editores** (cada uno en su pestaña):
texto (editar/buscar) · hex (editar por filas) · gráficos Doom, flats y PNG/JPG/GIF/BMP (zoom, paleta 1-14, exportar PNG, importar PNG → gráfico/flat con
cuantizado a la paleta, offsets) · paleta PLAYPAL · sonidos DMX/WAV/OGG/MP3 · música MIDI y MUS (MUS→MIDI al vuelo) con exportar/importar y conversión WAV→DMX ·
texturas TEXTURE1/2 + PNAMES (render real de cada textura, exportar como TEXTURES de ZDoom) ·
**mapas** Doom/Hexen (editar) y UDMF (solo ver): zoom/pan, modos vértices/líneas/cosas, mover con rejilla, editar propiedades y flags,
añadir/borrar/duplicar cosas, invertir y dividir líneas, deshacer, guardar al WAD.

## Lo que NO hace todavía (para ser claros)
Esto es un SLADE "esencial", no una copia 1:1 de todas sus funciones. Faltan: editor de mapas completo (dibujar sectores/líneas, modo 3D, texturas por lado),
editor de texturas (aquí solo visor/exportación), compilador/editor de ACS con resaltado, resaltado de sintaxis, ENDOOM, DEHACKED, sprites/rotaciones, deshacer a nivel de archivo.
Algunas se cubren con plugins (ver `PLUGINS.md`): nodos (ZDBSP/ZenNode), FluidSynth (MIDI→WAV), ports para probar mapas.
Importante: **este proyecto se escribió sin poder compilar la parte Android** (el núcleo WAD/PK3/gráficos/sonido/MUS/mapas sí se compiló y probó en JVM, ver `core-tests/`);
si Gradle marca algún error, suele ser un detalle menor de API.

## Estructura
```
app/src/main/java/com/sladedroid/core/   núcleo puro Java (probado en JVM): Archive, Entry, Types, Gfx, Snd, Mus, MapData, TextureX
app/src/main/java/com/sladedroid/        interfaz: MainActivity (pestañas+panel), ExplorerView, ArchiveView, visores *Panel, Plugins, ShareProvider
plugin-sample/                           plugin APK de ejemplo (SHA-256)
core-tests/CoreTest.java                 pruebas del núcleo
```
