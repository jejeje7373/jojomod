# CONTEXTO DEL PROYECTO (para la IA y para trabajar desde otro PC)

> Si eres una IA que abre este repo por primera vez: lee este archivo primero.

## Qué es este repo
- `jojo-forge-project/`: el mod propio del usuario (Forge, Gradle). Es el proyecto principal en el que se trabaja.
- `CloverKingdromRebirth-1.0.2.jar`: mod de terceros (Clover Kingdom: Rebirth, autor hunt3, NeoForge 26.2, requiere GeckoLib). NO está en el repo porque pesa 389 MB (GitHub limita a 100 MB). Está en `.gitignore` (`*.jar`).
- `clover-decompilado-completo/`: el `.jar` descompilado con Vineflower 1.11.1 (2214 `.java`, assets y data). Es solo material de estudio.
- `docs/clover_npc_misiones.md`: análisis de cómo funcionan sus NPCs y su sistema de misiones.
- `AGENTS.md`: reglas de AWS del usuario (perfil `acubillos`, región `us-east-2`, help_level MEDIUM).

## Licencia (importante)
Clover Kingdom tiene licencia `All Rights Reserved`. El usuario dice que el autor le dio permiso para subir el código descompilado a este repo, que debe seguir **PRIVADO**.
- No copiar sus clases, modelos, texturas ni JSON dentro de `jojo-forge-project`.
- Se permite reimplementar las ideas con código propio.
- Si el repo se hace público, primero hay que borrar `clover-decompilado-completo/` del historial.

## Qué se hizo hasta ahora
1. Se analizó el `.jar`: NPCs (`com.blockclover.npc`, `quest.people`) y misiones (`com.blockclover.quest`, JSON en `data/blockclover/quests/`).
2. Se descompiló el mod completo.
3. Se subió todo al repo privado `jejeje7373/jojomod` (rama `main`).

## Cómo funcionan sus NPCs y misiones (resumen)
- Misiones definidas en JSON (`prelude.json`, `kikka_road.json`): pasos secuenciales (`talk`, `kill`, `reach`, `gather`, `drill`, `cook`, `sleep`...). Tipos: main, side, hidden, event, errand.
- Motor: `QuestRules` (lógica), `QuestService` (eventos de Minecraft), `QuestState` (estado por jugador, guardado como attachment).
- NPCs de historia: `PeopleDirector` los crea como `StoryPerson` visibles solo para su jugador. Aldeanos de ambiente: `TownResidentDirector` con rutas en `town_residents.json`.
- Diálogos: grafos de nodos con condiciones (`flag`, `questDone`, `trustAtLeast`...) y acciones (`setFlag`, `discover`, `trust`, `giveItem`).
- Detalle completo en `docs/clover_npc_misiones.md`.

## Siguiente paso posible
Implementar en `jojo-forge-project` un sistema propio de NPCs y misiones (misiones en JSON + diálogos + NPCs con horario), escrito desde cero e inspirado en estas ideas.

## Notas de Git
- `.gradle/` y `build/` de `jojo-forge-project` están versionados y cambian en cada compilación. Conviene moverlos a `.gitignore`.
