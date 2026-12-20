# Plantilla Narrativa de Lore para Yefri, Fuko y Silas

El cargador data-driven [`DialogueJsonLoader.java`](../src/main/java/com/jojo/mod/dialogue/data/DialogueJsonLoader.java) soporta archivos de expansión mediante `"merge_into"` dentro de `src/main/resources/data/jojo/dialogues/*.json` (o en un Datapack bajo `data/<namespace>/dialogues/*.json`), permitiendo ampliar el lore de **Yefri**, **Fuko** y **Silas** sin recompilar código Java.

## Campos narrativos soportados en raíz
- `archetype`: Arquetipo literario/RPG del personaje (disponible también como `{archetype}` en `DialogueTextFormatter`).
- `motivation`: Qué persigue o qué le importa (disponible como `{motivation}`).
- `flaw`: Defecto o vulnerabilidad narrativa (disponible como `{flaw}`).
- `speech_style`: Guía de voz, tono y ritmo al escribir diálogos (disponible como `{speech_style}`).
- `unlockedLoreFlags`: Lista documental de flags de progreso de lore (`LoreFlagManager` los registra por jugador o con prefijo `world:` para estado global del mundo).

## Convención de diálogo conversacional compacto
- **Arriba (2–3 botones):** Respuestas directas en primera persona entre comillas (`«...»`, máx. ~52 caracteres) que contesten exactamente a la línea actual del NPC y lleven a un segundo turno conversacional.
- **Abajo (2 botones):** `"Preguntar otra cosa..."` (apuntando al sub-menú `"more_topics"` o `"root"`) y `"__close__"` (`"Despedirse"`), evitando saturar la pantalla con muros de botones genéricos.

## Condiciones y acciones de servidor para Quests por Punto de Control
Para mantener la inmersión total (sin mostrar opciones bloqueadas ni etiquetas de sistema dentro de `DialogueScreen`), usa estas condiciones y acciones evaluadas en el servidor:
- **Condiciones:**
  - `checkpoint_reached` (`"checkpoint": "stage_1_aldea"` | `"campfire_wild_west"` | `"punta_del_diablo"` | `"meta_stage_1"`)
  - `at_checkpoint` (`"checkpoint": ...`): exige estar físicamente cerca del punto de control.
  - `quest_state` (`"quest": "<id>"`, `"state": "NOT_STARTED"` | `"ACTIVE"` | `"COMPLETED"`)
  - `quest_step_min` (`"quest": "<id>"`, `"step": 1`)
- **Acciones silenciosas:**
  - `start_quest` (`"quest": "<id>"`), `advance_quest` (`"quest": "<id>"`, `"step": 2`), `complete_quest` (`"quest": "<id>"`)
  - `consume_item` (`"item": "minecraft:..."`, `"count": 2`)

## Cómo añadir un capítulo nuevo
1. Copia [`companion_lore_template.json`](./companion_lore_template.json) a `src/main/resources/data/jojo/dialogues/<personaje>_capitulo_X.json`.
2. Cambia `"merge_into"` a `"yefri"`, `"fuko"` o `"silas"`.
3. Declara los nuevos `entry_triggers`, `inject_options` (para inyectar botones al `root` o `more_topics` existente antes de `Despedirse`) y `nodes` con respuestas contextuales de 2–3 turnos.
4. Ejecuta `/reload` en el juego para probar tus diálogos al instante.
