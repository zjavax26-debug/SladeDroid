# Cambios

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
