# Anillo

App Android (Kotlin + Jetpack Compose) para llevar el anillo anticonceptivo:
pauta 21 días puesto + 7 de descanso, regla de las 3 horas y alarmas locales en el móvil.

## Qué hace la fase 1

- **Hoy**: anillo de 28 días, cuántos días faltan para quitarlo o poner el nuevo.
- **Calendario**: días con el anillo, descanso, poner/quitar e incidencias.
- **Anillo fuera**: cuenta atrás de 3 h y qué hacer según la semana (reglas R1 a R4 de la ficha técnica).
- **Avisos**: alarmas locales (AlarmManager) que se reprograman solas tras reiniciar el móvil.

Todo se guarda en el móvil (Room). La sincronización con Google Sheets queda para la fase 2.

## Cómo conseguir la APK

Cada push a `main` compila la APK en GitHub Actions. En la pestaña **Actions**, abre la última
ejecución de "Compilar APK" y descarga el artefacto `anillo-apk`. En el móvil, permite instalar
apps de origen desconocido.

## Estructura

- `core/`: motor de la pauta y reglas, Kotlin puro con tests (`./gradlew :core:test`).
- `app/`: la app Android (pantallas, base de datos, alarmas).

Las reglas salen de la ficha técnica de NuvaRing (AEMPS, apartados 4.2, 4.4 y 6.6).
Esta app es una ayuda para recordar, no sustituye el consejo médico.
