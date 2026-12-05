# EuroMillón para Android

Proyecto Android editable y compilable desde VS Code. La aplicación usa Java nativo y los sorteos incluidos en sus archivos JSON.

## Requisitos

- JDK 17 o posterior.
- Android SDK con Android 35.
- VS Code con las extensiones Java y Gradle recomendadas en `.vscode/extensions.json`.

## Modificar

- Interfaz, PIN, pestañas y generación: `EuroSimple-jadx/app/src/native/java/com/eurosimple/app/MainActivity.java`
- Historial de 3 y 6 meses: `EuroSimple-jadx/app/src/main/assets/`
- Iconos y nombre: `EuroSimple-jadx/app/src/native/res/`

## Compilar

Desde la carpeta del repositorio:

```powershell
.\EuroSimple-jadx\gradlew.bat -p .\EuroSimple-jadx :app:assembleDebug
```

En VS Code también se puede ejecutar **APK: compilar debug** con `Ctrl+Shift+B`.

El APK se genera en `EuroSimple-jadx/app/build/outputs/apk/debug/app-debug.apk`. Cada push o pull request a `main` compila el proyecto en GitHub Actions y publica el APK como artefacto de la ejecución.
