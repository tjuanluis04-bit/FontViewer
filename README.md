# Font Viewer

App Android nativa (Kotlin + Jetpack Compose) para explorar las tipografías
(`.ttf` / `.otf`) de una carpeta del teléfono, previsualizar un texto con cada una,
reproducirlas automáticamente y moverlas entre carpetas.

## Funciones principales
- **Carpeta de fuentes**: se elige desde una ventana flotante propia (con subcarpetas).
- **Agrupación por familia**: Regular / Bold / Italic quedan juntas bajo el mismo nombre.
- **Lista o cuadrícula** con miniatura "Aa" renderizada en cada tipografía.
- **Favoritos** y filtro "Solo favoritas".
- **Flechas ▲▼** para cambiar de tipografía; la lista se desplaza y resalta la fuente actual.
- **Reproducción automática** en bucle: hacia abajo o hacia arriba, con pausa y velocidad ajustable.
- **Ajustes del texto**: tamaño, espacio entre letras, espacio entre palabras e interlineado.
- **Colores**: color del texto, color de fondo y contorno opcional (con grosor).
- **Mover tipografías**: mantén presionada una fuente para seleccionar (una o varias) y toca "Mover".
  Se abre una ventana flotante con las carpetas del almacenamiento interno, donde puedes
  entrar a subcarpetas, subir de nivel y crear carpetas nuevas.
- **Modo oscuro** manual (independiente del sistema).

## Permiso de almacenamiento
Para poder listar carpetas y mover archivos, la app pide **acceso a todos los archivos**.
La primera vez aparece el botón "Conceder acceso", que abre Ajustes; activa el interruptor
de la app y vuelve. Se concede una sola vez.

## Crear el repositorio en GitHub desde cero
1. Instala git y abre una terminal en esta carpeta (`FontViewer/`).
2. Inicia el repositorio local:
   ```bash
   git init
   git add .
   git commit -m "Proyecto inicial: Font Viewer"
   ```
3. Ve a https://github.com/new, elige un nombre (por ejemplo `font-viewer`) y **no** marques
   "Add a README" (ya hay uno). Crea el repositorio.
4. Conéctalo y sube el código (reemplaza `TU-USUARIO`):
   ```bash
   git remote add origin https://github.com/TU-USUARIO/font-viewer.git
   git branch -M main
   git push -u origin main
   ```

## Compilar el APK automáticamente
Al hacer `push` a la rama `main`, el workflow `.github/workflows/build-apk.yml` se ejecuta solo:

1. Entra a tu repositorio en GitHub → pestaña **Actions**.
2. Abre el workflow **"Build APK"** (tarda unos 2-4 minutos).
3. Al terminar, descarga `FontViewer-debug-apk` desde **Artifacts** (es un `.zip` con `app-debug.apk`).

También puedes lanzarlo a mano: **Actions → Build APK → Run workflow**.

## Instalar el APK
1. Pasa `app-debug.apk` al teléfono y ábrelo desde el explorador de archivos.
2. Si Android avisa sobre "orígenes desconocidos", habilítalo para esa app.
3. Instala y abre la app.

## Notas técnicas
- `minSdk` 26 (Android 8.0).
- Íconos: cada densidad lleva `ic_launcher_background.png` y `ic_launcher_foreground.png`
  (108/162/216/324/432 px) más el ícono clásico (48/72/96/144/192 px). Ver `store/playstore-icon.png`.
- Si un archivo ya existe en la carpeta destino con el mismo nombre, no se sobrescribe: se omite y se avisa.
- Al actualizar desde una versión anterior, la carpeta y los favoritos guardados se convierten automáticamente.
