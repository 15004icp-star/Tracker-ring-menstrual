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

- **Versiones publicadas**: en [Releases](../../releases) está la APK firmada de cada versión.
  Desde la app, *Avisos › Acerca de › Buscar actualización* la descarga e instala.
- **Publicar una versión nueva**: sube el número del archivo `VERSION` (por ejemplo a `0.3.0`)
  y llévalo a `main`. El workflow "Publicar versión" compila, firma y publica la APK con la
  etiqueta `v0.3.0`. Si esa versión ya existe, no hace nada.
- **Cada push a `main`** compila también la APK (pestaña Actions, artefacto `anillo-apk`).

### Firma

Todas las versiones se firman con `keystore/anillo-release.p12`. Su contraseña es el secreto
`ANILLO_KEY_PASSWORD` del repositorio. **Si se pierde, ninguna versión futura se podrá instalar
encima de las anteriores**: guárdala en un gestor de contraseñas.

El botón de actualizar consulta la API pública de GitHub: si el repositorio pasa a privado,
deja de funcionar.

## Estructura

- `core/`: motor de la pauta y reglas, Kotlin puro con tests (`./gradlew :core:test`).
- `app/`: la app Android (pantallas, base de datos, alarmas).

Las reglas salen de la ficha técnica de NuvaRing (AEMPS, apartados 4.2, 4.4 y 6.6).
Esta app es una ayuda para recordar, no sustituye el consejo médico.
