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
**Explorador (estilo Mix Silver)**: pestañas, botón *subir*, ruta con migas de pan, **vista lista o cuadrícula**, **miniaturas** de imágenes y videos,
filas con fecha · permisos y tamaño / nº de elementos, **búsqueda** en la carpeta, orden (nombre/fecha/tamaño/tipo, ascendente o inverso),
barra de estado (carpetas, archivos, espacio libre), selección múltiple con barra de acciones (copiar/cortar/pegar/eliminar/renombrar/propiedades),
menú ＋ (carpeta, archivo, WAD, PK3), archivos ocultos, panel lateral con **barras de uso de cada almacenamiento** y **carpetas recientes**.
Pulsación larga sobre un WAD → *Usar como recurso base* (IWAD con PLAYPAL/parches para ver gráficos y texturas con colores reales).

**Archivos**: abrir / crear / guardar / guardar como WAD (IWAD/PWAD) y PK3/ZIP (carga perezosa: abre WADs enormes sin gastar RAM);
lista de entradas con tipo detectado, búsqueda, filtros, carpetas dentro de PK3, abrir WAD incrustado, importar/exportar, nueva entrada,
renombrar, eliminar, duplicar, copiar/cortar/pegar entre archivos, subir/bajar lumps, propiedades, lista de mapas, IWAD↔PWAD,
**deshacer / rehacer a nivel de archivo**, **información del archivo** (tipo, tamaño, sprites totales, sprites y lumps duplicados con lista).

**PK3/ZIP con entradas duplicadas** (los SLADE antiguos guardaban la misma ruta varias veces): ahora se abren, se muestran con la marca ⚠ *duplicado*
y cada copia se lee de su propio offset (Android rechazaba estos ZIP con "Duplicate entry name"). Al guardar se conservan **todas** las copias
(antes se descartaban en silencio) o, si lo eliges, se deja una por nombre (la editada, o la primera). Menú *Duplicados…*: ver, quitar conservando
la primera/editada, o quitar conservando la última (la que usa el motor). Se puede recordar la elección (Ajustes). Un ZIP con el directorio
central dañado o truncado se **recupera** leyendo las cabeceras locales. Soporta Zip64, descriptores de datos y archivos con datos antepuestos.
El guardado valida el archivo escrito y, con la opción activada (por defecto), **conserva la versión anterior como `nombre.bk`** (`.bk1`, `.bk2`… nunca sobrescribe).

**Editor de gráficos / sprites** (todo lo de *Sprite Offset*): gráficos Doom, flats y PNG/JPG/GIF/BMP.
Vista **Auto / Sprite / HUD** (Auto se decide con los offsets originales; HUD = pantalla 320×200 con la línea de la barra de estado), **offsets X/Y**
editables arrastrando con un dedo, con flechas (se repiten al mantener) o escribiéndolos, dos dedos = zoom/pan, **PNG con chunk `grAb`** (lectura y escritura),
parche Doom con offsets de 16 bits, paletas del PLAYPAL (1-14, escala de grises sin PLAYPAL, *Abrir PLAYPAL…* desde archivo), **fondo** (cuadros/negro/gris/blanco),
zoom con presets, **reemplazar colores** (origen tomado de la imagen o por hex, color nuevo con alfa, tolerancia 0-100 %, deshacer; en gráficos Doom
se previsualiza ya cuantizado a la paleta), **información del sprite**, **pantalla completa**, *restablecer posición*, exportar PNG con `grAb`,
importar PNG (usa su `grAb` si lo tiene) y aviso **Guardar / Descartar / Cancelar** al cerrar con cambios sin guardar.
**Rotaciones y animación**: en una entrada con nombre de sprite (p. ej. `TROOA1`) → *Rotaciones*: brújula con las 8 rotaciones (también pares
espejo `TROOA2A8`) alineadas por su origen, selector de frames y animación.

**Otros visores / editores** (cada uno en su pestaña):
texto con **resaltado de sintaxis** (ACS, ZScript, DECORATE, MAPINFO…, DEHACKED/BEX) · hex · paleta PLAYPAL · sonidos DMX/WAV/OGG/MP3 · música MIDI y MUS ·
texturas TEXTURE1/2 + PNAMES (render real, exportar como TEXTURES de ZDoom) · **ENDOOM** (80×25, CP437, 16 colores, parpadeo; copiar texto / exportar PNG) ·
**video** (MP4/M4V/WebM/MKV/3GP/MOV… lo que decodifique el dispositivo; desde el explorador, desde un PK3 o desde otra app, con opción *Abrir con…*) ·
**mapas** Doom/Hexen (editar) y UDMF (solo ver): zoom/pan, vértices/líneas/cosas, mover con rejilla, propiedades y flags, añadir/borrar/duplicar cosas,
invertir y dividir líneas, deshacer, guardar al WAD.

## Barras de botones, filtro y búsqueda (1.2)
- **Ajustes ▸ Botones / Barra de herramientas**: elige la barra (explorador, archivos o editor de texto), arrastra ≡ para ordenar, marca/desmarca para mostrar u ocultar.
  Si desactivas todos los botones de una barra, la barra desaparece. *Reiniciar* restaura los valores por defecto.
- **Explorador**: barra inferior (lupa · vista · + · refrescar · recientes · seleccionar todo). La lupa abre el **filtro**: ≡ cambia el modo
  (Contiene / Prefijo / Sufijo / Palabras / Regex) y **enter, mantenido, abre "Buscar recursivamente"** (también con pulsación larga en la lupa y desde ⋮).
- **Buscar recursivamente**: nombres, contenido de archivos de texto, nombres de lumps/entradas **dentro de WAD, PK3 y ZIP**, con filtros de tipo, tamaño y fecha.
  Los resultados abren su propia pestaña; tocar un lump encontrado abre el WAD y el lump (los mapas se abren en el editor de mapas).
- **Editor de texto**: números de línea, *Ir a la línea*, posición del cursor y su propia barra inferior. Se activan/desactivan en Ajustes o en el menú ⋮.

## Lo que NO hace todavía (para ser claros)
Esto es un SLADE "esencial", no una copia 1:1 de todas sus funciones. Faltan: editor de mapas completo (dibujar sectores/líneas, modo 3D, texturas por lado),
editor de texturas (aquí solo visor/exportación), compilador de ACS (solo resaltado), editor especializado de DEHACKED (solo resaltado), edición de ENDOOM.
No se reproducen formatos de video que el dispositivo no decodifique (para eso, *Abrir con…* un reproductor externo).
Algunas se cubren con plugins (ver `PLUGINS.md`): nodos (ZDBSP/ZenNode), FluidSynth (MIDI→WAV), ports para probar mapas.

## Verificación (sin Android Studio)
- `sh core-tests/run.sh` — pruebas del núcleo en la JVM: formatos, **ZIP con duplicados** (con tu archivo real en `core-tests/fixtures/duplicate.zip`),
  descriptores de datos, directorio dañado/truncado, datos antepuestos, Zip64 (70 000 entradas), PNG `grAb`, modos Auto/HUD, reemplazo de colores,
  ENDOOM, duplicados en WAD (lumps de mapa por mapa), deshacer/rehacer, guardado con `.bk` y la **búsqueda recursiva** (nombre/contenido/dentro de WAD y PK3, filtros, orden de botones). Los ZIP generados también se validaron con `unzip -t` y `zipfile` de Python.
- `sh tools/check-android.sh` — compila **toda** la app contra los stubs de la API 34 (`android.jar`) y prueba el resaltador. Detecta errores de
  sintaxis/API, pero **no ejecuta** la interfaz: conviene probarla en un dispositivo.

## Estructura
```
app/src/main/java/com/sladedroid/core/   núcleo puro Java (probado en JVM): Archive, Entry, Zip, Png, SpriteTools, Endoom, Types, Gfx, Snd, Mus, MapData, TextureX
app/src/main/java/com/sladedroid/        interfaz: MainActivity (pestañas+panel), ExplorerView, ArchiveView, visores *Panel (GfxPanel+OffsetView, SpritePanel, EndoomPanel, VideoPanel…), Plugins, ShareProvider
plugin-sample/                           plugin APK de ejemplo (SHA-256)
core-tests/                              pruebas del núcleo (CoreTest, ZipTest, SpriteTest, FindTest, fixtures/) y ui/HlTest
tools/check-android.sh                   comprobación de compilación contra android.jar
```
