# Decisiones de diseño y supuestos

## Supuestos
- "Familiar" en la versión 1 es una **etiqueta** (personal/familiar con miembro opcional), no perfiles separados.
- Las metas no tienen tabla de aportes propia: un aporte o retiro es un movimiento de tipo `GOAL_CONTRIBUTION` (retiro = valor negativo).
- Semanas de lunes a domingo; zona horaria del teléfono (America/Bogota en Colombia).
- Fechas guardadas como `epochDay` (entero) para consultas rápidas por rango.

## Desviaciones frente al prompt
| Prompt | Lo que se hizo | Por qué |
|---|---|---|
| Hilt | Inyección manual (`FinanzasApp` expone repositorio y ajustes) | Menos riesgo de error de compilación sin poder probar; fácil de migrar a Hilt |
| Gráficos con biblioteca | Gráficos propios en Canvas (dona y barras táctiles) | Sin dependencias extra |
| Todo el texto en strings.xml | La mayoría de textos están en el código | Rapidez; pendiente moverlos para traducir |
| Confirmación opcional de recurrentes | Se registran automáticamente | Simplicidad; se pueden detener en Más → Recurrentes |
| Editar recurrente "solo este / siguientes" | Editar cambia solo ese movimiento | Para cambiar los siguientes: detener y crear de nuevo |
| Opción "restar metas del saldo disponible" | No incluida | Los aportes ya salen de la cuenta |
| 4x1000 opcional | Solo existe la categoría "Costos financieros" | Cálculo automático pendiente |
| Modo demo con datos de ejemplo | No incluido | Para no mezclar datos inventados con los reales |
| Traspasar sobrante de presupuesto | No incluido | Pendiente |

## Pendientes (versión 1.1 / 2)
Exportar PDF · copia cifrada con contraseña · widget de acceso rápido · sincronización en la nube (la capa `Repo` ya aísla el almacenamiento) ·
límite de intentos fallidos del PIN · pruebas de migración de Room y de importar/exportar ida y vuelta · mover textos a `strings.xml`.

## Colores y accesibilidad
- El verde secundario `#10A66F` no alcanza 4.5:1 con texto blanco; se usa solo en acentos/contenedores con texto oscuro.
- Los estados de presupuesto combinan color, ícono y texto (no dependen solo del color).
- Modo oscuro con variantes más claras de verde, rojo y azul.

## Seguridad
- PIN: PBKDF2-HMAC-SHA256, 120.000 iteraciones, sal aleatoria de 16 bytes; nunca en texto plano.
- `allowBackup=false`; sin permiso de internet.
- La copia JSON **no está cifrada**: guárdala en un lugar seguro.
