# Clover Kingdom: Rebirth 1.0.2: NPCs y misiones

Mod NeoForge para Minecraft 26.2 (`modId: blockclover`, autor hunt3, requiere GeckoLib). Paquete raíz: `com.blockclover`.

> [!NOTE]
> Las secciones 1 y 2 salen de los archivos JSON del mod y de los nombres de clases y métodos (`javap`). La sección 3 sale del código descompilado con Vineflower y confirma el flujo principal.

## Idea general
Casi todo el contenido viene de **JSON** en `data/blockclover/quests/`. El código Java funciona como un motor que lee esos archivos (`QuestLoader`, un reload listener, así que se recarga con `/reload`).

```mermaid
flowchart LR
  JSON["prelude.json / kikka_road.json"] --> Loader[QuestLoader]
  Sites["hage_sites.json"] --> Loader
  Loader --> Service["QuestService (servidor, tick por jugador)"]
  Service --> Rules["QuestRules (lógica pura)"]
  Rules --> State["QuestState (por jugador)"]
  State --> Save["QuestSave (attachment del jugador)"]
  Service --> People["PeopleDirector (spawnea NPCs de historia)"]
  Service -->|payloads| Client["ClientQuests / QuestHud / QuestJournalScreen"]
```

---

## 1. NPCs

### Tipos de entidad (`npc/CloverNpcs`)
| Entidad | Clase | Uso |
|---|---|---|
| `PERSON` | `CloverPerson` (PathfinderMob) | Todos los humanos: personajes de historia, aldeanos, bandidos y magos. |
| `BOAR`, `WOLF`, `DEER`, `BOBCAT`, `RIDGE_HOUND`, `MANA_MOTH`, `INKBOUND_SCRIBE`, `RUNE_HUSK`, `CHAIN_WARDEN`, `KILN_GOLEM`, `CINDER_MOTH`, `KILN_MOTHER`, `TOLL_SENTINEL`, `ECHO_BAT`, `BELL_COLOSSUS` | `CloverBeast` (GeckoLib) | Animales y jefes. Sus stats y animaciones están en `blockclover/creatures.json`. |

Las dos clases implementan `CloverFighter`. Cuando pelean, les ponen un **`FighterBrain`** (la IA de combate de `combat/ai`: `KitBrain`, `McBrain`, `Decider`, `FighterDefs`…).

`CloverPerson` sincroniza estos datos: `NPC` (id), `LOOK` (apariencia), `FADED`, `TALKER`, `CHORE` (tarea que está haciendo), `GAIT` (forma de caminar), además de estados especiales para Revchi y la bruja voladora.
- **`storyOwner`**: el UUID del jugador dueño. Con `broadcastToPlayer()` cada jugador ve **solo sus propios NPCs de historia**, como si fueran instancias personales.
- **`transientSpawn`**: el NPC no se guarda en el mundo, se crea y se borra según haga falta.

### Tres "directores" de NPCs
1. **`quest/people/PeopleDirector`**: controla los NPCs de **historia** (Lily, Orsi, Asta, Yuno, Nash, Recca, Hollo, Aruru, Drouot, granjero, mercader, caballero, niño).
   - Revisa cada cierto número de ticks. `PeoplePlan.of(...)` decide **dónde tiene que estar cada NPC** según la misión activa y la hora del día.
   - Los crea como `StoryPerson`: miran al jugador, caminan hacia él, se van caminando y desaparecen con fade (`leave`, `leaveAfterTalk`, `fadeTick`).
   - `onInteract` responde al click derecho y abre el diálogo.
   - `handOver` y `handBack` pasan un NPC de la historia al sistema de combate y lo devuelven después (por ejemplo, en un spar).
2. **`TownResidentDirector`** y `TownResidentPerson`: los **aldeanos de ambiente** de 6 pueblos (hage, millers_hamlet, upper_muster, kikka, saussy, royal_capital), definidos en `data/blockclover/world/town_residents.json`.
   - Cada ruta tiene `roles`, `periods` (morning, midday, afternoon, evening), `speed` y `stops` con `dwellTicks` y `yaw`.
   - Abren y cierran puertas, esquivan obstáculos, charlan en pareja (`matchPairConversations`), cambian de paso (walk, jog, sprint) y usan props según su tarea.
   - Solo aparecen cerca de jugadores. Cuando nadie los mira, avanzan "virtualmente" por su ruta (`advanceVirtual`).
   - Su apariencia se genera de forma determinista con un hash FNV1a (`ResidentLooks`, `ResidentLookRules`).
   - El saludo al hablarles sale de `ResidentDialogue` y `resident_greetings.json`.
3. **`DynamicEncounterDirector`**: eventos aleatorios en el mundo (por ejemplo, un granjero acorralado por un lobo). Usa `dynamic_encounters.json`.

### En el cliente
`PersonRenderer` y `BeastRenderer` dibujan a los NPCs. `PersonMotion` elige las animaciones, `PersonIdleRules` las animaciones de reposo, saludo y charla por NPC, y `PersonFade` hace el desvanecido.

### Definición de un NPC de historia (en `prelude.json`, sección `npcs`)
```json
{ "id": "orsi", "name": "blockclover.prelude.npc.orsi", "preset": "commoner",
  "tint": "#5b4a3a", "home": "church", "windows": ["evening"],
  "hint": "...", "idle": "orsi_idle" }
```
- `home`: el lugar (place) donde vive.
- `windows`: los periodos del día en que se le puede encontrar.
- `idle`: el diálogo por defecto cuando no hay misión.

---

## 2. Sistema de misiones

### Archivos de datos
| Archivo | Contenido |
|---|---|
| `quests/prelude.json` (unos 180 KB) | Capítulo 1 (Hage): 42 misiones, 13 NPCs, 37 lugares, 7 meses, más de 100 diálogos. |
| `quests/kikka_road.json` | Capítulo 2 (el camino a Kikka). Se fusiona con el preludio (`QuestLoader.withRoad`). |
| `quests/hage_sites.json` | Coordenadas y radios de cada lugar. |
| `quests/dynamic_encounters.json` | Eventos aleatorios (probabilidad, zonas, cooldowns). |
| `quests/resident_greetings.json` | Saludos de los aldeanos. |
| `quests/content_history.json` | Contenido ya presentado al jugador. |

### Calendario y tiempo
La historia usa un **calendario propio** (`StoryClock`):
- Empieza el 1 de marzo a las 6:00, en `tower_doors`.
- Hay 4 periodos: morning (6–12), afternoon (12–18), evening (18–22) y night.
- Un día dura 20 minutos reales. Se duerme en el orfanato.
- Cada mes se cierra al completar una misión clave (`closesOn`), con un montage y una cutscene.
- Hay que tener nivel 8 para partir y nivel 10 para el "gate" (`departureLevel`, `gateLevel`).

### Tipos de misión (`kind`)
| kind | Cantidad en el preludio | Descripción |
|---|---|---|
| `main` | 15 | Historia principal. |
| `side` | 15 | Las da un NPC. Requieren `prereq` y tienen fecha límite (`offerThroughMonth`). |
| `hidden` | 6 | Se activan con un `trigger`, por ejemplo hablando con el diálogo idle de un NPC. |
| `event` | 4 | Aleatorias: `chancePerDay` de 0.5 a partir de part3. |
| `errand` | 2 o más | Encargos diarios del tablón: 3 por día, 1 pagado. |

### Estructura de una misión
```json
{
  "id": "prelude/er_tusks", "kind": "errand", "month": "march",
  "giver": "farmer", "prereq": ["prelude/m4"],
  "reward": { "enemies": 0.5, "trust": {"farmer": 1}, "gift": "stewed_tatoes",
              "loot": {"tier":"T1","slot":"ring","runeChance":0.25} },
  "steps": [
    { "id":"s1", "type":"talk", "npc":"farmer", "dialogue":"er_tusks_take", "place":"farmstead" },
    { "id":"s2", "type":"kill", "enemy":"boar", "levels":[3,4], "count":3, "item":"boar_tusk", "place":"f_sv" },
    { "id":"s3", "type":"talk", "npc":"farmer", "dialogue":"er_tusks_give", "takes":{"boar_tusk":3} }
  ]
}
```
- Los pasos son **secuenciales**: el progreso se guarda en `QuestState.quests[id]`.
- Cada paso tiene un `waypoint` (lugar o NPC). `QuestWaypoints` lo muestra en el HUD.
- `minutes` es el tiempo estimado del paso.
- `reward.enemies` da la XP equivalente a N enemigos (`QuestRules.enemyWorth`).
- `reward.trust` sube la confianza con ese NPC.

**Tipos de paso** (`type`): `talk`, `kill`, `reach`, `gather`, `recover`, `drill` (entrenamiento con muñecos), `field_deed` (hazaña en combate, por ejemplo footwork), `cook`, `eat`, `sleep`, `farm_visit`, `spend_points`, `level_at_least`, `ceremony_received` (ceremonia del grimorio), `open_journal` y `companions_depart`.

### Diálogos
Son grafos de nodos:
```json
"m1_lily": { "start": "n1", "nodes": {
   "n1": {"speaker":"lily","text":"blockclover.prelude.dlg.m1_lily.n1","next":"n1b"}, ... } }
```
Por las clases `QuestData$Condition`, `$Action`, `$Alt` y `$Option` de `QuestRules`, los nodos también admiten **opciones de respuesta**, **condiciones** (`condOk`), **textos alternativos** (`textOf`) y **acciones** (`runAction`). Los textos son claves de idioma: el texto real está en `assets/blockclover*/lang`.

### Cómo progresa una misión
1. `QuestService` hace un `tick` y un `poll` por jugador. Ahí sincroniza el calendario, ofrece misiones (`offer`) y detecta en qué lugar estás (`place`, `at`).
2. Los eventos del juego llegan como `QuestRules.Event`. Por ejemplo: muerte de un mob (`encounterDefeat`), hablar (`openDialogue`/`reply`), dormir (`slept`), cocinar, recoger ítems o ganar un spar (`fieldWin`).
3. `QuestRules.act` comprueba `stepMatches` contra el paso actual. Si coincide, avanza al siguiente. Al terminar el último paso llama a `complete`, que entrega recompensas, loot, ítems y confianza.
4. `commit` envía los payloads al cliente: `QuestSyncPayload` (estado), `QuestDialoguePayload`, `QuestWaypointPayload` y `QuestNoticesPayload`. El cliente responde con `QuestReplyPayload` y `QuestActionPayload`.
5. El guardado va en un **attachment del jugador** (`QUEST_SAVE`), en JSON y con migraciones (`QuestSave.upgrade`).

### Interfaz en el cliente
- `QuestHud`: tracker de la misión en pantalla.
- `QuestJournalScreen`: el diario de misiones.
- `QuestMonthScreen`: el resumen al cerrar cada mes.
- `ProgressCues`: avisos de progreso.

### Comandos
`QuestCommands` registra comandos de admin: `skip`, `status`, saltar a un mes o lugar, completar una misión y `reply`. `NpcCommands` sirve para invocar NPCs. Los nombres exactos aparecen al pulsar TAB en el juego.

---

## 3. Lo que muestra el código descompilado
Código en `scratch/decompiled/` (109 archivos de `npc`, `quest`, `client/npc` y `client/quest`).

**Click en un NPC** (`PeopleDirector.onInteract`):
1. Cancela la interacción vanilla.
2. Primero comprueba si el NPC pertenece a un evento dinámico (`DynamicEncounterDirector.tryInteract`).
3. Si es un `StoryPerson` visible para ese jugador, toma el lugar donde está y llama a `QuestService.openDialogue`.
4. Si no hay diálogo de misión, usa un saludo genérico (`ResidentDialogue.openStoryFallback`).

**Qué diálogo sale** (`QuestRules.openDialogue`):
- Si hay una misión activa cuyo paso actual es hablar con ese NPC en ese lugar, sale el `dialogue` de ese paso.
- Si no, y el NPC está en su `home` dentro de sus `windows`, sale su diálogo `idle`.
- Si no se cumple ninguna de las dos cosas, no hay diálogo.
- Crea una `Session` con un token, el nodo actual, la misión y el índice del paso.

**Responder** (`QuestRules.reply`):
- Valida el token y comprueba que el jugador todavía tiene los ítems que pide `takes`.
- Las respuestas pueden tener `decline` (rechazar la misión), `actions` y `next`.
- Al llegar al último nodo llama a `credit()`, que avanza el paso de la misión.

**Condiciones de diálogo** (`condOk`): `flag`, `notFlag`, `questDone`, `questNotStarted`, `trustAtLeast` y `monthAtLeast`.

**Acciones** (`runAction`): `setFlag`, `discover` (desbloquea una misión oculta), `trust`, `giveItem` y `race`.

**Avance de pasos** (`stepMatches`):
- Los pasos **pasivos** se comprueban en cada poll: `level_at_least`, `gather`, `time_window` y `day_passed`.
- Los pasos **de evento** necesitan que llegue un evento del mismo tipo con el mismo id: `kill` comprueba el enemigo, `cook` el plato, `drill` el ejercicio y `recover` el ítem.
- `reach` usa los flags `hage.site.<lugar>.<anchor>` y `field_deed` el flag `hage.field.<deed>`.

**Completar una misión** (`complete`):
- Marca el estado `done` y el flag de misión terminada (`doneFlag`).
- Da XP según `reward.enemies`. En los encargos, si ya no quedan pagados en el día, da un plato de regalo en lugar de XP.
- Suma la confianza con los NPCs y entrega los ítems.
- Si la misión cierra una parte, guarda una snapshot del estado.

## Si quieres extenderlo
- **Añadir una misión o un diálogo:** edita `prelude.json` o `kikka_road.json` y las claves de idioma. No hace falta tocar Java.
- **Añadir un lugar:** agrégalo a `places` y a `hage_sites.json`.
- **Añadir un aldeano:** agrega una ruta en `town_residents.json`.
- **Nuevos tipos de paso o NPCs con lógica propia:** eso sí requiere código Java (`QuestRules.stepMatches` y `PeoplePlan`).
