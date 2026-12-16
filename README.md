# FinanzasPro

App Android (Kotlin + Jetpack Compose + Room) para administrar finanzas personales y familiares en pesos colombianos (COP).
Funciona 100 % sin conexión; la app **no pide permiso de internet**.

> **Estado:** el código fue escrito sin poder compilarlo (el entorno de desarrollo no tenía Android SDK).
> Es normal que Android Studio muestre algún error de compilación menor la primera vez; ver "Primer arranque".

## Cómo abrirla y compilarla

1. Instala **Android Studio** (Ladybug 2024.2 o superior) con el SDK de Android 35.
2. `File → Open` y elige esta carpeta (`FinanzasPro`). Deja que Gradle sincronice (necesita internet la primera vez).
3. Conecta un teléfono con depuración USB o crea un emulador (Android 8.0 / API 26 o superior).
4. Pulsa **Run ▶**. Para generar el APK: `Build → Build Bundle(s) / APK(s) → Build APK(s)`.
5. Pruebas unitarias de las fórmulas: `./gradlew test`.

### Primer arranque (si algo no compila)
Pega el mensaje de error en el chat con Claude y se corrige. Los puntos con más probabilidad de ajuste son versiones
de librerías (`app/build.gradle.kts`) y APIs experimentales de Material 3.

## Qué incluye

| Módulo | Estado |
|---|---|
| Panel principal (saldo, ingresos, gastos, ahorro, presupuesto, dona por categoría, recientes) | ✅ |
| Movimientos: ingreso fijo/variable, gasto, transferencia, aporte a meta; ámbito personal/familiar, cuenta, frecuencia | ✅ |
| Recurrencias automáticas (WorkManager + al abrir la app) y pantalla para detenerlas | ✅ |
| Búsqueda y filtros; eliminar con "Deshacer" | ✅ |
| Presupuestos diario/semanal/mensual/anual, total o por categoría, real vs proyectado | ✅ |
| Alertas locales al 70 %, 85 % y 100 % (una vez por presupuesto y periodo) | ✅ |
| Metas múltiples: aporte requerido, % cumplido, pendiente, proyección, aportar/retirar/pausar | ✅ |
| Reportes diario/semanal/mensual/anual, comparativo con el periodo anterior, barras mes a mes y dona interactiva | ✅ |
| Asistente por reglas (capacidad real, proyección 12/24 meses en 3 escenarios, desviaciones, simulador) | ✅ |
| PIN (PBKDF2 + sal), biometría, bloqueo automático, ocultar valores, bloquear capturas | ✅ |
| Copia JSON versionada, restauración con vista previa, exportación CSV | ✅ |
| Modo oscuro, cuentas y categorías colombianas precargadas, tarjetas de crédito como cuentas con deuda | ✅ |
| Exportar PDF, copia cifrada con contraseña, widget, sincronización en la nube | ⏳ pendientes (ver `DECISIONES.md`) |

## Estructura

```
app/src/main/java/co/finanzaspro/
  FinanzasApp.kt, MainActivity.kt, AppViewModel.kt
  data/     Entidades Room, DAOs, repositorio, copias de seguridad, ajustes y PIN
  domain/   Dinero (COP), periodos, fórmulas de metas y asistente (lógica pura, con pruebas)
  ui/       Tema, componentes, gráficos (Canvas), pantallas y navegación
app/src/test/  Pruebas unitarias de fórmulas y casos límite
```

## Reglas contables clave
- El dinero se guarda como **enteros en pesos** (nunca decimales).
- Una **transferencia** no es ingreso ni gasto.
- Un **aporte a meta** baja el saldo disponible pero no cuenta como gasto (cuenta como ahorro).
- Una **tarjeta de crédito** es una cuenta cuyo saldo negativo es deuda; pagarla es una transferencia hacia ella.
- Saldo disponible = suma de cuentas que no son tarjeta de crédito.
