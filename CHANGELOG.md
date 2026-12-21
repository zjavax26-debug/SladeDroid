# Cambios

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
