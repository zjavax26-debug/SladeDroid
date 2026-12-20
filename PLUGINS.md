# Plugins de SladeDroid

Hay dos tipos. Los dos aparecen en *Menú ⋮ ▸ Plugins* y en los menús de cada visor.

## 1) Plugins APK (app independiente)
Una app cualquiera con una **activity** que responda a la acción `com.sladedroid.action.PLUGIN`:

```xml
<activity android:name=".MiPlugin" android:exported="true" android:label="Mi plugin"
          android:theme="@android:style/Theme.NoDisplay">   <!-- o con interfaz propia -->
  <intent-filter>
    <action android:name="com.sladedroid.action.PLUGIN"/>
    <category android:name="android.intent.category.DEFAULT"/>
  </intent-filter>
  <meta-data android:name="sladedroid.ops" android:value="render_audio,custom"/>
</activity>
```

**Operaciones (`op`)**

| op | entrada | salida esperada |
|---|---|---|
| `test_map` | WAD temporal con tus cambios (+ extras `map`, `iwad`, `warp`, `file`, `dir`) | ninguna (lanza el juego) |
| `build_nodes` | WAD temporal con el mapa (extra `map`) | WAD con SEGS/SSECTORS/NODES/REJECT/BLOCKMAP del mapa |
| `render_audio` | MIDI (MUS ya convertido) | WAV |
| `custom` | cualquier entrada | archivo (se ofrece importarlo como entrada nueva) |

**Protocolo**: el host abre tu activity con `startActivityForResult`:
- `intent.getData()` → `content://` del archivo de entrada (permiso de lectura concedido).
- extra `output` (Uri) → `content://` donde escribir el resultado (permiso de escritura): `getContentResolver().openOutputStream(uri, "wt")`.
- extras `op`, `name` y los extras de cada operación (strings).
- Responde con `setResult(RESULT_OK, intent)` (opcional: extra `message` = texto que se muestra al usuario) y `finish()`.
Ejemplo completo y mínimo: `plugin-sample/` (calcula SHA-256).

### Plugin FluidSynth (idea de implementación)
Crea un APK aparte con NDK + FluidSynth, `sladedroid.ops = render_audio`; en la activity: lee el MIDI de `getData()`, renderiza con un SoundFont
(`.sf2` que elija el usuario) a WAV de 16 bit y escribe en `output`. SladeDroid lo ofrecerá en *Sonido ▸ Plugins* y exportará el WAV.
(El APK principal no cambia de tamaño.)

## 2) Lanzadores JSON (sin código)
Archivos `*.json` en `<almacenamiento>/SladeDroid/plugins/` (se crea un ejemplo desactivado la primera vez). Sirven para lanzar cualquier app instalada
(p. ej. un port de Doom / Chocolate Doom) con tus cambios:

```json
{
  "name": "Mi port de Doom",
  "enabled": true,
  "op": "test_map",
  "package": "paquete.del.port",
  "class": "paquete.del.port.MainActivity",
  "action": "android.intent.action.VIEW",
  "send_data": true,
  "uri": "content",
  "mime": "application/octet-stream",
  "extras": { "args": "-iwad {iwad} -file {file} -warp {warp}" }
}
```
Tokens en `extras`: `{file}` WAD temporal · `{iwad}` IWAD base (Ajustes) · `{map}` p.ej. MAP07 / E1M3 · `{warp}` "7" o "1 3" · `{dir}`.
Cada port Android recibe sus parámetros de forma distinta: ajusta `class`, `action` y `extras` según su documentación.
Si no tienes lanzador, *Menú del archivo ▸ Probar / abrir con…* abre el WAD con cualquier app que lo acepte.
