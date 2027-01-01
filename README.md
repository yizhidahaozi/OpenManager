<p align="center">
  <img src="art/launcher_icon.png" width="128" height="128" alt="Icono de OpenManager" />
</p>

<h1 align="center">OpenManager</h1>
<p align="center"><b>Gestor de archivos de doble panel y herramientas de ingeniería inversa para Android</b></p>
<p align="center"><i>Alternativa libre a MT Manager: código abierto, sin anuncios y sin funciones de pago</i></p>

<p align="center">
  <a href="https://github.com/uamo11/OpenManager/releases/latest"><img src="https://img.shields.io/github/v/release/uamo11/OpenManager?color=green&label=versi%C3%B3n" alt="Última versión" /></a>
  <a href="https://github.com/uamo11/OpenManager/actions/workflows/android.yml"><img src="https://github.com/uamo11/OpenManager/actions/workflows/android.yml/badge.svg" alt="Estado del CI" /></a>
  <img src="https://img.shields.io/badge/Android-6.0%2B%20(API%2023)-brightgreen.svg?logo=android" alt="Android 6.0 o posterior" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/licencia-GPLv3-blue.svg" alt="Licencia GPLv3" /></a>
  <a href="https://t.me/yOpenManager"><img src="https://img.shields.io/badge/Telegram-Canal-26A5E4.svg?logo=telegram&logoColor=white" alt="Canal de Telegram" /></a>
</p>

<p align="center">
  <a href="https://github.com/uamo11/OpenManager/releases/latest"><b>⬇️ Descargar</b></a> ·
  <a href="https://uamo11.github.io/OpenManager/"><b>🌐 Sitio web</b></a> ·
  <a href="https://github.com/uamo11/OpenManager-Plugins"><b>🧩 Plugins</b></a> ·
  <a href="RELEASE_NOTES.md"><b>📝 Novedades</b></a><br>
  <a href="README_en.md">English</a> · <b>Español</b> · <a href="README_zh-CN.md">简体中文</a>
</p>

<p align="center">
  <a href="https://uamo11.github.io/OpenManager/video/OpenManager-promo-es-16x9.mp4"><img src="art/promo-video-es.jpg" width="720" alt="Vídeo de presentación de OpenManager" /></a><br>
  ▶️ <a href="https://uamo11.github.io/OpenManager/video/OpenManager-promo-es-16x9.mp4"><b>Ver el vídeo</b></a> (1:20) · <a href="https://uamo11.github.io/OpenManager/video/OpenManager-promo-es-9x16.mp4">Vertical</a> (0:44)
</p>

## Contenido

- [Capturas](#capturas)
- [Instalar](#instalar)
- [Primeros pasos](#primeros-pasos)
- [Funciones](#funciones)
- [Plugins y temas](#plugins-y-temas)
- [Root y Shizuku: qué necesita cada cosa](#root-y-shizuku-qué-necesita-cada-cosa)
- [Formatos compatibles](#formatos-compatibles)
- [Privacidad](#privacidad)
- [Compilar](#compilar)
- [Contribuir](#contribuir)
- [Licencia](#licencia)

## Capturas

<table align="center">
  <tr>
    <td align="center" width="25%"><a href="art/screenshots/01_dual_panel.webp"><img src="art/screenshots/01_dual_panel.webp" alt="Doble panel" /></a><br><sub><b>Doble panel</b></sub></td>
    <td align="center" width="25%"><a href="art/screenshots/02_drawer.webp"><img src="art/screenshots/02_drawer.webp" alt="Menú lateral con plugins" /></a><br><sub><b>Menú lateral con plugins</b></sub></td>
    <td align="center" width="25%"><a href="art/screenshots/03_editor.webp"><img src="art/screenshots/03_editor.webp" alt="Manifiesto de un APK en el editor" /></a><br><sub><b>Manifiesto de un APK en el editor</b></sub></td>
    <td align="center" width="25%"><a href="art/screenshots/04_dex.webp"><img src="art/screenshots/04_dex.webp" alt="Herramientas DEX" /></a><br><sub><b>Herramientas DEX</b></sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><a href="art/screenshots/05_smali.webp"><img src="art/screenshots/05_smali.webp" alt="Editor Smali" /></a><br><sub><b>Editor Smali</b></sub></td>
    <td align="center" width="25%"><a href="art/screenshots/06_apktool.webp"><img src="art/screenshots/06_apktool.webp" alt="Apktool" /></a><br><sub><b>Apktool</b></sub></td>
    <td align="center" width="25%"><a href="art/screenshots/07_plugins.webp"><img src="art/screenshots/07_plugins.webp" alt="Plugins y temas" /></a><br><sub><b>Plugins y temas</b></sub></td>
    <td align="center" width="25%"><a href="art/screenshots/08_opencode.webp"><img src="art/screenshots/08_opencode.webp" alt="OpenCode en la terminal" /></a><br><sub><b>OpenCode en la terminal</b></sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><a href="art/screenshots/09_app_memory.webp"><img src="art/screenshots/09_app_memory.webp" alt="Memoria de una app" /></a><br><sub><b>Memoria de una app</b></sub></td>
    <td align="center" width="25%"><a href="art/screenshots/10_mcp.webp"><img src="art/screenshots/10_mcp.webp" alt="Servidor MCP" /></a><br><sub><b>Servidor MCP</b></sub></td>
    <td align="center" width="25%"><a href="art/screenshots/11_connections.webp"><img src="art/screenshots/11_connections.webp" alt="Conexiones" /></a><br><sub><b>Conexiones</b></sub></td>
    <td align="center" width="25%"><a href="art/screenshots/12_amoled.webp"><img src="art/screenshots/12_amoled.webp" alt="Ajustes en AMOLED" /></a><br><sub><b>Ajustes en AMOLED</b></sub></td>
  </tr>
</table>

Hay más en el [sitio web](https://uamo11.github.io/OpenManager/).

## Instalar

**Necesitas** Android 6.0 o posterior. No hace falta root.

1. Descarga `OpenManager-vX.X.X-release.apk` de la [última versión](https://github.com/uamo11/OpenManager/releases/latest). El APK `debug` es solo para desarrollo.
2. Ábrelo y permite la instalación si Android lo pide.
3. Al abrir la app, concede el acceso a los archivos.

**Actualizar:** en **Ajustes → Buscar actualizaciones**, o con Obtainium:

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/uamo11/OpenManager"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" height="54" alt="Consíguelo en Obtainium" /></a>

**Comprobar la descarga** (opcional): cada versión incluye `SHA256SUMS.txt`.

```bash
sha256sum -c SHA256SUMS.txt --ignore-missing
```

## Primeros pasos

| Para… | Haz esto |
| :--- | :--- |
| Copiar o mover | Abre el origen en un panel y el destino en el otro, selecciona y toca **Copiar** o **Mover** |
| Seleccionar | Desliza de lado sobre el icono de un archivo; sin levantar el dedo, sigue arriba o abajo para seleccionar varios |
| Ver todo lo que puedes hacer con un archivo | Mantenlo pulsado |
| Abrir el menú lateral | Desliza a la derecha sobre la barra inferior |
| Abrir el menú ⋮ | Desliza a la izquierda sobre la barra inferior |
| Abrir los marcadores | Desliza hacia arriba sobre la barra inferior |
| Cambiar el ancho de los paneles | Arrastra el tirador que hay entre ellos, sobre la barra inferior. Un toque los vuelve a igualar |
| Conectarte a un servidor | Menú lateral → **Conexiones** |
| Añadir funciones | Menú lateral → **Plugins y Temas** |

## Funciones

### 📁 Archivos
- Dos paneles independientes, cada uno con su orden, su historial y sus marcadores.
- Búsqueda con comodines y expresiones regulares, búsqueda de texto dentro de los archivos y buscador de duplicados.
- Renombrado por lotes, comparación de archivos, dividir y unir, enlaces simbólicos, permisos y sumas de verificación.
- Papelera opcional, vista de galería por carpeta y archivos de otras apps desde el selector de Android.

### 🗜️ Comprimidos
- Entra en un ZIP o un APK como en una carpeta: copia, crea, edita y borra dentro, también en un comprimido que está dentro de otro.
- Abre y extrae comprimidos **por partes**: `.7z.001`, `.zip.001`, `.z01`, `.part1.rar` y `.r00`.
- Extracción en paralelo con un motor propio en Rust que bloquea las rutas trampa (*Zip Slip*).
- Contraseña y nivel de compresión al crear un ZIP.
- Extrae particiones de `payload.bin`, también dentro del ZIP de una OTA.

### 📦 APK
- Información completa, firma y certificados, e instalación de APK normales y divididos.
- **AntiSplit**: une un APK dividido en uno solo.
- **Edición rápida** de nombre, paquete, versión e icono sin recompilar.
- **Firma** V1, V2 y V3, zipalign y creación de claves (JKS, BKS, PK8).
- **Apktool** en el teléfono para descompilar y recompilar.

### 🛠️ DEX, Java y recursos
- Editor DEX con varios `classes.dex` a la vez: paquetes, clases, métodos, cadenas, búsqueda profunda y edición de Smali.
- Descompilación a Java de APK, DEX, JAR y `.class` (con el plugin Java tools, que se descarga la primera vez; Android 7 o posterior).
- Edición del bytecode de un `.class`, también dentro de un JAR, y conversión entre JAR y DEX (JAR a DEX requiere Android 8 o posterior).
- Editor de `resources.arsc` con modo de traducción y diccionarios, y de XML binario como `AndroidManifest.xml`.
- Editor hexadecimal con inspector de datos, y comparación de DEX y APK por clases.

### 📝 Editor de código
- Colores para 39 lenguajes y formatos, sugerencias con las palabras del lenguaje y del archivo, búsqueda y reemplazo con expresiones regulares.
- Varios archivos abiertos, archivos enormes por partes y detección de la codificación.
- Tus colores y tu fuente, y copia `.bak` al guardar.

### 💻 Terminal
- Terminal con teclas extra, varias sesiones y root si lo tienes.
- **SSH** con claves, túneles y reconexión automática, y **Telnet**. Los archivos del servidor se abren por SFTP con la misma conexión.
- Python 3 y herramientas propias (`grep`, `find`, `tar`, `zstd`, `xxd`…) incluidas, sin instalar nada.
- Con los [plugins](#plugins-y-temas), Alpine o Ubuntu con git y miles de programas más.

### 🌐 Red y conexiones
- **SFTP, FTP, SMB y WebDAV** como si fueran carpetas. Los vídeos se ven mientras cargan.
- **Acceso desde el navegador** de un PC en la misma Wi-Fi, protegido con un código.
- **Compartir por enlace o QR** solo los archivos que elijas, sin instalar nada en el otro equipo.
- **Servidor FTP** con código QR y credenciales temporales.
- **ADB y fastboot por USB**: controla otro teléfono con un cable OTG, sin PC.

### 📱 Apps
- Extraer el APK, ver sus componentes y su manifiesto, y gestionar permisos.
- **Bloatware** clasificado por riesgo con la lista de UAD-ng.
- **Backups de apps** con sus datos y permisos (root): se restauran aunque la app ya no esté instalada, también los de ROM-Shifter.
- **Detecciones**: rastreadores dentro de tus apps, permisos de identidad y carpetas que dejaron las apps desinstaladas.
- **Base de datos de ajustes de Android**: ver, buscar, cambiar y restaurar (root o Shizuku para escribir).
- **Actividad de la app** (root): en vivo, los archivos que abre, a dónde se conecta, qué ejecuta y a qué servicios de Android llama, visto desde el kernel con eBPF.
- **Apps en ejecución** con su memoria real y lo que calienta el teléfono.

### 🎬 Ver, leer y escuchar
- Vídeo hasta 4K con AV1, listas de reproducción y barra de tiempo también en vídeos sin índice.
- Fotos, y música en segundo plano.
- PDF, EPUB, FB2, Word, HTML y MHTML, con lectura en voz alta en libros, PDF, texto y páginas web.
- Bases de datos **SQLite**: edita celdas, filas y tablas, y ejecuta SQL.

### 🔒 Bóveda
- Vídeos cifrados con XChaCha20-Poly1305 y una clave derivada con Argon2id. Se abre con contraseña, PIN o huella.
- No aparece en ningún menú: para configurarla, mantén pulsado **Información** en Ajustes durante 7 segundos.
- **Si olvidas la contraseña no hay forma de recuperar los vídeos.**

### 🛡️ Protección
- **Dead Man y DFRoot** avisan o bloquean antes de un borrado masivo o de escribir en particiones del sistema, también desde la terminal y los scripts.
- **Ejecución protegida**: abre un binario o un script vigilado en una carpeta privada, con o sin internet, y al terminar te dice con un semáforo qué intentó hacer.

> [!WARNING]
> Estas protecciones reducen el riesgo, pero ninguna lo elimina. Haz una copia antes de modificar el sistema.

### 🎨 Aspecto
- Temas claro, oscuro, AMOLED y con los colores de Material 3, imagen de fondo y 8 estilos de iconos.
- **Ultra RAM** para teléfonos con poca memoria.
- En español, inglés, chino simplificado, ruso, portugués de Brasil, indonesio y vietnamita. Otros idiomas están traducidos en parte.

## Plugins y temas

**Python Runner** y **Text Translator** ya vienen con la app y se ajustan en **Ajustes → Plugins**. Los demás se instalan desde **menú lateral → Plugins y Temas → Tienda**. Antes de instalar ves los permisos y, si el plugin trae un programa, lo que se descarga y ocupa. Cada paquete se comprueba con su SHA-256.

| Plugin | Qué añade | Comandos |
| :--- | :--- | :--- |
| **Linux (Alpine)** | Un Linux muy pequeño con bash, git, ssh y `apk` | `linux`, `bash`, `git`, `ssh`, `apk`… |
| **Linux (Ubuntu)** | Ubuntu 26.04 LTS con `apt`. Solo ve su carpeta, salvo que le des más acceso | `ubuntu` |
| **Pip (uv)** | Python completo con sus paquetes | `python3`, `pip`, `uv` |
| **Text from Images (OCR)** | Saca el texto de fotos y PDF escaneados, o crea un PDF con texto | `ocr`, `tesseract` |
| **Document Converter** | `.doc`, `.docx`, `.odt`, `.rtf`, `.xls` y `.xlsx` a PDF, Word, Excel, web o texto | `document` |
| **FFmpeg** | Convierte, comprime y corta vídeos y sonido | `media`, `ffmpeg`, `ffprobe` |
| **yt-dlp** | Descarga vídeos y música en la carpeta que elijas | `download`, `yt-dlp` |
| **Cloud Drives (rclone)** | Dropbox, OneDrive, Google Drive, MEGA, pCloud, Box y Yandex Disk, como carpetas de la app | `rclone` |
| **Offline Voices** | Más de 160 voces sin conexión para el lector y para todo el teléfono | |
| **Il2Cpp Dumper (Rodroid)** | Clases, campos y métodos de los juegos hechos con Unity | `il2cpp` |
| **Lua 5.4** | Scripts `.lua` y consola de Lua | `lua`, `luac` |
| **MCP server** | Un asistente de IA (Claude Code, OpenCode…) trabaja con el teléfono usando las herramientas de OpenManager, con los permisos que tú le des | |
| **LocalSend** | Envía y recibe archivos, carpetas y textos en tu red local, con LocalSend en el otro equipo | |
| **OM Music** | YouTube Music con tu cuenta o sin ella, con descargas para escuchar sin conexión | |
| **Key Attestation Checker** | Bootloader, nivel de seguridad y certificados del chip del teléfono | |
| **Run Python** | Ejecuta un `.py` desde la lista de archivos | |
| **Traductor** | Traduce el texto que selecciones en el editor, gratis o con tu propia API | |
| **NetVex** | Comprueba qué proxies funcionan y su velocidad | |
| **OpenCode, Antigravity y Claude Code** | Asistentes de programación en la terminal | `opencode`, `agy`, `claude` |
| **Cyber Emerald** | Un tema completo con sus iconos | |

Los que traen un programa funcionan **sin root y sin Termux**, en teléfonos de 64 bits.

**El sello de verificado** marca lo que publica [nuestro repositorio](https://github.com/uamo11/OpenManager-Plugins). En la pestaña **Repos** puedes añadir los de otras personas: instala solo los de quien confíes.

¿Quieres crear uno? El formato está en [OpenManager-Plugins](https://github.com/uamo11/OpenManager-Plugins).

## Root y Shizuku: qué necesita cada cosa

| | Sin permisos especiales | Shizuku | Root |
| :--- | :---: | :---: | :---: |
| Archivos, comprimidos, editores, APK, red y plugins | ✅ | ✅ | ✅ |
| `Android/data` y `Android/obb` | Hasta Android 10 | ✅ | ✅ |
| Quitar bloatware y gestionar permisos de otras apps | ❌ | ✅ | ✅ |
| `/data`, `/system` y el resto del sistema | ❌ | ❌ | ✅ |
| Copia de seguridad de apps con sus datos | ❌ | ❌ | ✅ |

Funciona con Magisk, KernelSU, KernelSU Next y APatch. [Shizuku](https://shizuku.rikka.app/) da permisos de ADB sin root.

## Formatos compatibles

| Tipo | Formatos |
| :--- | :--- |
| Comprimidos (abrir y extraer) | ZIP, 7z, RAR, TAR, GZ, BZ2, XZ, ZST, ISO, CAB |
| Comprimidos (crear) | ZIP, 7z, OM (7z), TAR.XZ |
| Android | APK, APKS, XAPK, APKM, DEX, ARSC, XML binario, `payload.bin` |
| Java | JAR, `.class` |
| Documentos y libros | PDF, EPUB, FB2, DOCX, DOC, RTF, HTML, MHTML, Markdown, TXT |
| Otros | SQLite, fuentes TTF y OTF, binarios ELF y PE |

## Privacidad

- **Sin anuncios, sin telemetría y sin cuentas.**
- La app solo usa internet para lo que tú abres o activas: buscar actualizaciones en GitHub (se puede desactivar), la tienda de plugins, las traducciones en línea y los servidores que añadas.
- La traducción en línea envía el texto que traduces al servicio elegido.
- Los programas que instalas con un plugin se conectan por su cuenta y tienen sus propias condiciones.
- Todo, con más detalle, en la [política de privacidad](PRIVACY.md#español).

## Compilar

**Necesitas** Linux o macOS con:
- JDK 21.
- Android SDK con la plataforma 37. El NDK lo instala Gradle si falta.
- [Rust](https://rustup.rs) con `cargo` y `rustup`: el motor nativo se compila junto con la app.

```bash
git clone https://github.com/uamo11/OpenManager.git
cd OpenManager
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # pruebas unitarias
```

Para firmar con tu clave, copia `signing.properties.example` como `signing.properties` y rellénalo antes de `./gradlew assembleRelease`.

<details>
<summary><b>Cómo está organizado el código</b></summary>

| Carpeta | Contenido |
| :--- | :--- |
| `app/src/main/java/…/filelist` | El explorador, los paneles y las acciones sobre archivos |
| `app/src/main/java/…/provider` | Sistemas de archivos: local, root, comprimidos, SFTP, FTP, SMB y WebDAV |
| `app/src/main/java/…/viewer` | Editores y visores: texto, DEX, ARSC, HEX, SQLite, PDF, vídeo… |
| `app/src/main/java/…/terminal` | Terminal, SSH, Telnet y ejecución protegida |
| `app/src/main/java/…/extensions`, `linux` | Tienda, plugins, temas y programas de los plugins |
| `app/src/main/java/…/appmanager` | Apps, bloatware, copias de seguridad y detecciones |
| `app/src/main/java/…/vault` | Bóveda |
| `native/om-extract` | Núcleo en Rust: extracción, recorrido de carpetas y XML binario |
| `native/om-vault` | Cifrado de la Bóveda (Rust) |
| `native/om-sentinel` | Vigilante de la ejecución protegida (Rust) |
| `native/om-kernel` | Lo que hace una app, visto desde el kernel (eBPF y Rust) |
| `native/om-box`, `om-py`, `om-proot` | Herramientas de la terminal, Python y Linux sin root |
| `tools` | Pruebas de principio a fin en el emulador |
| `web` | El [sitio web](https://uamo11.github.io/OpenManager/) |

</details>

Cada cambio se prueba en GitHub Actions: pruebas unitarias y uso real de la app en un emulador de Android, con capturas.

## Contribuir

- 🐛 **¿Algo falla?** [Abre un reporte](https://github.com/uamo11/OpenManager/issues/new/choose) con los pasos, la versión y el registro.
- 💡 **¿Tienes una idea?** Mira antes las [peticiones más votadas](https://github.com/uamo11/OpenManager/issues?q=is%3Aissue+is%3Aopen+label%3Aenhancement+sort%3Areactions-%2B1-desc) y vota con 👍: las más votadas van primero.
- 🔧 **¿Código?** Haz un fork, crea una rama y abre un pull request. Los textos nuevos de la app van en los 7 idiomas: una prueba lo comprueba.
- 💬 **¿Dudas?** Escribe en [Telegram](https://t.me/yOpenManager).

## Licencia

OpenManager es software libre bajo la [GNU GPL v3](LICENSE) o posterior.

```text
Copyright (C) 2018-2026 Hai Zhang, uamo11 y colaboradores
```
