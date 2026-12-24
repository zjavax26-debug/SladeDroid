# Cambios

## 1.3 — abrir y guardar rehechos
- **Guardado único y seguro** (`Archive.save`): temporal oculto → fsync → **verificación** (cabecera, directorio y CRC por lump / registros y datos editados en PK3) →
  `rename` atómico. El original no se toca hasta que la copia nueva está completa y correcta; si falla, queda intacto y no sobran archivos.
  Comprueba espacio libre, carpeta escribible y que el archivo no haya sido modificado por otra app mientras estaba abierto. Recupera restos de un guardado interrumpido.
- **Eliminadas las copias `.bk`**, el ajuste *Copia .bk* y todo su código (`Archive.backupName`, `lastBackup`, copia en `EntryPanel`).
- **Eliminada la pregunta de duplicados al guardar** y el ajuste asociado: se conservan siempre todas las copias; limpieza manual en *Duplicados…*.
- **Abrir**: lectura de WAD reescrita (tamaños sin signo, lumps truncados se recortan a los bytes reales —sin contar el directorio—, directorio inválido = error claro),
  errores con código traducido (`ArchiveError`), un WAD se detecta por su cabecera aunque tenga otra extensión, reparaciones avisadas con un solo aviso (ya no una ventana).
- **Integración del editor de sprites / editores de entradas**: una sola función `commit()` (aplica al archivo con deshacer, o escribe el archivo suelto de forma atómica);
  el guardado propio de cada editor y su copia `.bk` desaparecen. Nuevo *Guardar el archivo en disco* dentro de los editores. Mensaje *Aplicado al archivo* en vez de un
  *Guardado* engañoso.
- **Pregunta de cambios sin guardar unificada** (*Guardar / No guardar / Cancelar*) para archivos, sprites, texto, hex y mapas, y una sola al salir de la app (*Guardar todo*).
- **WAD/PK3 dentro de un PK3**: se guarda de vuelta en su entrada del contenedor.
- *Guardar como*: confirma solo si el destino existe, corrige la extensión y rechaza un archivo abierto en otra pestaña. Un archivo nuevo vacío ya no cuenta como modificado.
- Textos obsoletos eliminados y nuevos textos de error ES/EN. Nuevas pruebas JVM: `core-tests/SaveTest.java`.

## 1.2
- **Barras de botones personalizables** (*Ajustes ▸ Botones / Barra de herramientas*): ordena arrastrando el asa ≡, activa o desactiva con las casillas,
  *Guardar* / *Cancelar* y *Reiniciar*. Tres barras: **explorador**, **archivos (WAD/PK3)** y **editor de texto**. Los iconos se dibujan por código (sin imágenes).
- **Barra de herramientas inferior** en el explorador (buscar, vista lista/cuadrícula, añadir, refrescar, carpetas recientes, seleccionar todo; opcionales: ordenar,
  ocultos, buscar recursivo, inicio, subir), en la vista de archivos (filtro, nueva entrada, importar, guardar, deshacer, rehacer, seleccionar todo, información) y en el editor de texto.
  Mientras hay selección la barra cede su lugar a la barra de acciones.
- **Lupa → barra de filtro** (cerrar · modo · texto · enter). Modos: *Contiene, Prefijo, Sufijo, Palabras, Regex* (regex inválida en rojo).
  **Mantener pulsado enter** (o la lupa) abre **Buscar recursivamente**.
- **Buscar recursivamente**: tipo (todo, carpetas, archivos, imágenes, audio, video, WAD/PK3/ZIP, texto), solo la carpeta actual, *contenido de archivos* (muestra línea y texto),
  **dentro de WAD / PK3 / ZIP** (nombres de lumps y rutas; al tocar un resultado abre el archivo y la entrada), ignorar carpetas con `.nosearch`, mayor / menor que (B-GB),
  fecha anterior / posterior. Resultados en una pestaña propia con búsqueda en segundo plano, detener / repetir, abrir, ir a la carpeta y copiar ruta.
- **Editor de texto**: números de línea (línea actual resaltada, se pueden desactivar), barra de estado *Lín / Col / total*, *Ir a la línea*.
- Menú de orden con marcas de selección y casilla *Descendente*; historial de carpetas con *Borrar historial*.
- Textos en inglés/español para todo lo nuevo (y algunos que faltaban: contenido, modos de sprite).
- Pruebas JVM nuevas: `core-tests/FindTest.java` (búsqueda por nombre/contenido/dentro de archivos, filtros, orden de botones).

## 1.1
- **PK3/ZIP con entradas duplicadas**: lector/escritor ZIP propio (`core/Zip.java`). Se abren, cada copia se lee de su offset, se guardan todas
  (antes se descartaban), recuperación de directorio central dañado, Zip64, descriptores de datos, datos antepuestos. Copia en crudo de lo no modificado.
- Política de duplicados al guardar (conservar / quitar, recordar), menú *Duplicados…*, marca ⚠ en la lista, información del archivo.
- Guardado validado + copia `.bk` (archivos e imágenes sueltas).
- Deshacer / rehacer a nivel de archivo.
- Editor de gráficos con todo lo de Sprite Offset (modos Auto/Sprite/HUD, offsets, PNG grAb, reemplazo de colores, fondo, info, pantalla completa…).
- Visor de rotaciones/animación de sprites.
- ENDOOM, resaltado de sintaxis (incl. DEHACKED), reproductor de video.
- Explorador estilo MiX Silver (cuadrícula, miniaturas, búsqueda, subir, estado, barras de almacenamiento, recientes).
- Abrir imágenes y videos desde otras apps.
