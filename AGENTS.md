# essence

Paper plugin (1.21.5 / Paper API 26.1.2), Kotlin 2.4.20-Beta1, JVM toolchain 25.

## Build & dev

```sh
./gradlew build          # shadow JAR; depends on shadowJar + copies to run/plugins/
./gradlew runServer      # starts local Paper server (run/ dir), shuts down with /stop
```

- `build` → `shadowJar` → `copyToRunPlugins` — output is a **shadow jar**, not the slim jar.
- Config cache, parallel, build caching enabled (see `gradle.properties`).
- No test source set — no test dependencies.
- Plugin version interpolated from `gradle.properties` (`${version}` → `0.1`).

## Architecture

All state is in-memory (`ConcurrentHashMap`). No persistence, no database, no dependency injection.

### Item identification

Every custom item is identified by `Material` + string `CustomModelData` (`DataComponentTypes.CUSTOM_MODEL_DATA`). Never by display name or lore. Helper pattern:

```kotlin
item.type == Material.XXX && item.getData(CUSTOM_MODEL_DATA)?.strings()?.any { it == MODEL_KEY } == true
```

Essences use `Material.PAPER`. Weapons use PAPER, STONE_SWORD, IRON_SWORD, or NETHERITE_SWORD.

### Listener dispatch

`EssenceListener` checks weapons **first** (ordered dispatch chain), then falls back to `EssenceType.fromPlayer()`. Weapon skill activation explicitly skips when the held item is an essence. The right-click/left-click handlers carefully guard on action/hand.

### Cooldowns

Two parallel systems:
- **Essences** use `CooldownManager` (centralized, whole-second granularity).
- **Weapons** duplicate cooldown logic per-file (millisecond granularity, concurrent maps + display tasks).
``

### Damage guard pattern

Weapons that deal damage via `entity.damage()` use `damageGuard[entityUuid] = playerUuid` to prevent their own `onEntityDamage` handler from re-triggering. Check via `isGuardedDamage()` before dispatching in the listener.

### Summon ownership

Minions are tagged with `owner_uuid` PDC. `onEntityTarget` + `onSummonDamage` prevent minions targeting/damaging their owner or same-owner summons.

### Hopper pickup

`onInventoryPickup` cancels hopper pickup for all custom items **except** `health_stimpack`.

### Hitbox visualization

`/essence hitbox [player]` toggles debug indicator particles (cone boundaries, arc edges, beam paths). Used by Lunaris, Card, EndOfDoom, and config weapons via `player.uniqueId in Essence.hitboxPlayers`.

### Config

Dual-path structure in `config.yml`: legacy flat keys (e.g. `cooldowns.red`, `red.dash_speed`) and newer `essences.*` hierarchy. `ConfigManager` reads new → old → hardcoded default. Uses `Int.MIN_VALUE` sentinel for missing ints.

### Recipes

Shaped recipes. Some weapons use `RecipeChoice.ExactChoice` requiring custom items (e.g. WardenHeart → WardenHeartStaff, EndOfDoom → DoomBlade/EndOfDoomStaff).

### Essence evolution (강화의 제단)

Three corrupted essences: `RED_CORRUPTED`, `GOLD_CORRUPTED`, `BLUE_CORRUPTED`. Obtained via the Void Altar GUI, not crafted. Corrupted entries have `hasRecipe = false` so recipe registration is skipped. Their defaults live in `ConfigManager.default*()` helpers — add config.yml entries under `essences.red_corrupted.*` etc. to override.

**Void Altar**: spawned via `/essence altar`. Uses invisible `ItemFrame` (floor/UP) + `Interaction` entity. Right-click opens `AltarGUI` (27-slot inventory: essence / void orb / material / result). Left-click (via `EntityDamageByEntityEvent`) destroys it.

**Evolution recipes** (defined in `AltarGUI.kt`):
- RED + void_orb + BLAZE_POWDER → RED_CORRUPTED
- GOLD + void_orb + SHIELD → GOLD_CORRUPTED
- BLUE + void_orb + DIAMOND → BLUE_CORRUPTED

**Void Orb** (`PAPER` + CMD `"void_orb"`): `/essence give void_orb`. GUI material, not an essence.

### Custom projectiles

Three approaches: `ItemDisplay` entities with runnable tick loop (Card, EndOfDoomStaff ultimate), vanilla entities with PDC tagging (WitherStaff skull, WitherSword fireball), or pure `BukkitRunnable` positional stepping (DoomBlade slash).

## Source map

| Path | Role |
|------|------|
| `.../Essence.kt` | Plugin entrypoint — `/essence` command, recipes, `onEnable` |
| `.../ConfigManager.kt` | Config overrides via dual-path YAML |
| `.../essence/EssenceType.kt` | Enum: RED / GOLD / BLUE / HEALTH_STIMPACK + RED_CORRUPTED / GOLD_CORRUPTED / BLUE_CORRUPTED — items, recipes, passives, skills |
| `.../essence/PassiveTask.kt` | 3s repeating passive potion effect application |
| `.../essence/CooldownManager.kt` | Per-player per-essence cooldown + action-bar countdown |
| `.../listener/EssenceListener.kt` | All event handlers — right/left click, damage, consume, join/quit, swap, explode, target, pickup, altar interact |
| `.../altar/AltarManager.kt` | Void Altar entity lifecycle — spawn ItemFrame+Interaction, track, remove, cleanup |
| `.../altar/AltarGUI.kt` | Evolution GUI — inventory slots, recipe matching, ingredient consumption, item-return on close |
| `.../weapon/Lunaris.kt` | Stone sword, 4-skill dual-wield weapon (spiral beam / moon slash / area burst / guard) |
| `.../weapon/Card.kt` | Paper, homing card projectiles + barrage + buff |
| `.../weapon/WardenHeart.kt` | Paper, sonic boom beam |
| `.../weapon/WardenHeartStaff.kt` | Paper, sonic burst + beam + blessing (requires WardenHeart) |
| `.../weapon/WitherStaff.kt` | Paper, skull + slow aura + summon + homing shadows |
| `.../weapon/EndOfDoom.kt` | Paper, dragon breath beam |
| `.../weapon/DoomBlade.kt` | Netherite sword, slash + chain + jump beam + pull + execute (requires EndOfDoom) |
| `.../weapon/EndOfDoomStaff.kt` | Paper, breath + curse + enhanced beam + flight + ultimate (requires EndOfDoom) |
| `.../weapon/HeartCrusher.kt` | Iron sword, slash + pulse + rupture + armor + echo (requires WardenHeart) |
| `.../weapon/WitherSword.kt` | Netherite sword, skull + soul slice + dark rush + fury |
| `src/main/resources/plugin.yml` | `name: essence`, `api-version: '26.1.2'`, `essence.admin` permission (default: op) |
| `src/main/resources/config.yml` | Particles toggle, cooldowns, skill durations, per-weapon config |
| `run/` | Local server (auto-populated by `runServer`) |

All user-facing strings are in Korean.

## Commands

`/essence` (permission `essence.admin`, default op):
- `/essence` — help
- `/essence reload` — reload config
- `/essence hitbox [player]` — toggle hitbox visualization
- `/essence give <name> [player]` — give essence or weapon item
- `/essence altar` — spawn Void Altar at feet (item frame + interaction entity)

See `plugin.yml` for the declared usage (stale — actual subcommands are broader).
