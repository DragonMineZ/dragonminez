# AI Memory: DragonMineZ

Durable memory for future AI agents working in DragonMineZ.

This file records instructions, preferences, prohibitions, decisions, and durable facts learned after reading `AI/Agents.md`. It is not a task log, changelog, scratchpad, or replacement for source inspection.

## Relationship To Other AI Docs

- `AI/Agents.md` is the local AI onboarding entry point. Always read it first.
- `AI/Skills.md` describes how to package repeatable workflows.
- `AI/Memory.md` stores durable behavior guidance that remains useful across future sessions.
- If information belongs only to the current task, put it in a task note, not here.
- Do not duplicate broad architecture already documented elsewhere unless the memory changes future behavior.

## What To Record

Record an entry when the information is likely to affect future AI behavior across sessions.

Good candidates:

- User preferences that are stable and repo-specific.
- Explicit prohibitions or required workflows not already covered by `AI/Agents.md`.
- Durable project decisions, especially decisions that explain why code or data should be handled a certain way.
- Conventions discovered from the repo that are not obvious and not already documented elsewhere.
- Compatibility decisions that future edits must respect.
- Known pitfalls that caused bugs, failed builds, broken generated data, or user-visible regressions.
- Important repo facts that are stable and hard to rediscover quickly.

## What Not To Record

Do not record:

- Secrets, tokens, passwords, private keys, credentials, or personal data.
- Temporary task status, TODOs, command output, build logs, or debugging traces.
- Speculation, guesses, or unverified assumptions.
- Information that is already clear from `AI/Agents.md`, README files, Gradle files, or nearby source code.
- Generic coding advice that is not specific to DragonMineZ.
- One-off user requests unless the user says they should apply in the future.
- Large pasted snippets of source code.
- Sensitive details from local runtime folders such as `run/`, world saves, configs containing private server data, or database settings.
- Instructions that conflict with higher-priority system, developer, or user instructions.

## Entry Rules

- Add new entries at the top of the `Entries` section.
- Keep each entry concise and actionable.
- Prefer durable rules over narrative history.
- Include the source of the memory: user instruction, repo inspection, bug investigation, PR review, or decision.
- Include a date in `YYYY-MM-DD` format.
- Mark uncertain information as `Status: provisional` and include what would verify it.
- Remove or update stale entries when they become wrong.
- If a memory conflicts with `AI/Agents.md`, do not silently override it. Record the conflict and ask the user before relying on it.
- If an entry affects JSON formats editable by players or addon authors, explicitly call out compatibility and user-editability impact.

## Entry Template

Use this schema for each memory entry:

```markdown
### YYYY-MM-DD - Short Title

- Type: preference | prohibition | decision | durable-fact | pitfall | workflow
- Status: active | provisional | superseded
- Source: user | repo-inspection | implementation | review | debugging
- Scope: repo-wide | subsystem/path | file/path
- Summary: One sentence describing the memory.
- Guidance: What future AI agents should do because of this.
- Do Not: Optional. What future AI agents should avoid.
- Verification: Optional. How to confirm the memory is still true.
- Related: Optional. Link to `AI/Agents.md`, source files, issues, or PRs.
```

## Seed Entries

### 2026-05-05 - Player-Editable JSON Is A Compatibility Boundary

- Type: durable-fact
- Status: active
- Source: user
- Scope: repo-wide
- Summary: Many DragonMineZ JSON files are intended to be edited by players and addon authors.
- Guidance: Preserve readability, clear field names, lenient loading where appropriate, useful errors, and migration/backfill paths for JSON-backed user data.
- Do Not: Do not replace user-facing JSON formats with opaque or generated-only structures unless the user explicitly approves the break.

### 2026-05-05 - Prefer Replacing Old Code Over Compatibility Branching

- Type: preference
- Status: active
- Source: user
- Scope: repo-wide
- Summary: If backward compatibility was not requested, prefer editing old code into the new behavior instead of adding parallel old/new paths.
- Guidance: Ask only when compatibility expectations are ambiguous or the change could affect users, addons, configs, saves, or public data.
- Do Not: Do not preserve old behavior by default when the user requested a direct change.
- Related: `AI/Agents.md`

### 2026-05-05 - Stage Changed Tracked Files Before Finishing

- Type: workflow
- Status: active
- Source: user
- Scope: repo-wide
- Summary: When files are edited, added, deleted, or regenerated, stage changed tracked files before finishing.
- Guidance: Use `git status --short` and stage relevant tracked changes. Respect explicit user exclusions such as "do not stage this file."
- Do Not: Do not stage unrelated dirty user changes.
- Related: `AI/Agents.md`

## Entries

Add durable memories below this line, newest first.

### 2026-12-03 - Better Combat Coexistence: Prefix The Shared Duck Surface, Never Redirect Shared Nodes

- Type: decision
- Status: active
- Source: implementation
- Scope: `mixin/common/PlayerMixin`, `mixin/client/MinecraftMixin`, `mixin/common/ItemStackMixin`, duck interfaces `PlayerAttackProperties` / `Minecraft_DMZ` / `ItemStackNBTWeaponAttributes`, `common/compat/BetterCombatCompat`
- Summary: DragonMineZ and Better Combat merge members into the same vanilla classes (`Player`, `Minecraft`, `ItemStack`, `DebugRenderer`). Mixin keeps only the first writer of a same-signature method, and a `@Redirect` consumes its target instruction, so unprefixed duck methods and `@Redirect`s on `Player#attack`'s `getMainHandItem`/`setItemInHand` either crash at load or silently route one mod's combo state through the other's field. The fix prefixes every colliding member with `dragonminez$`, moves DragonMineZ's hand-resolution hooks onto instructions Better Combat never touches (`EnchantmentHelper.getDamageBonus`, the `itemstack1` store, `ItemStack.copy`, the inner `ItemStack.isEmpty`), and puts the runtime policy in `common/compat/BetterCombatCompat` (Better Combat owns weapon melee for held items; empty-hand combat and all damage stay DragonMineZ's).
- Guidance: Any new member merged into a class that Better Combat also mixins (`Player`, `LivingEntity`, `ItemStack`, `Enchantment`, `SweepingEdgeEnchantment`, `Minecraft`, `AbstractClientPlayer`, `Gui`, `DebugRenderer`, `LocalPlayer`, `MultiPlayerGameMode`) must carry the `dragonminez$` prefix. Check `BetterCombatCompat` before adding melee input hooks.
- Do Not: Do not `@Redirect` instructions inside `Player#attack` that Better Combat redirects (`getMainHandItem`, `setItemInHand`), and do not reintroduce unprefixed `getComboCount`/`setComboCount`/`hasTargetsInReach`/`getSwingProgress`/`getUpswingTicks`/`cancelUpswing`/`hasInvalidAttributes` members.
- Verification: mixin collision audit across the 11 shared targets (19 collisions found) and `Player.attack` bytecode ordinals from the 1.20.1 mapped jar; `gradlew build`.
- Related: `AI/Agents.md`, `common/compat/BetterCombatCompat.java`, `mixin/common/PlayerMixin`

### 2026-10-05 - Player Cooldowns Tick Once, Only In TickHandler

- Type: decision
- Status: active
- Source: user
- Scope: `common/stats/character/Cooldowns`, `server/events/players/TickHandler`
- Summary: From 2026-01-19 (5b938e478) to 2026-10-05 `StatsCapability.onPlayerTick` and `TickHandler.onPlayerTick` both called `Cooldowns.tick()`, so every `StatsData` cooldown and duration (dash, techniques, knockdowns, Senzu gift, Kami, Baba revive, racial abilities...) lasted half its configured value, released 2.1.x included. The user chose to keep every configured value and remove the extra tick, so from 2.2 they all last their full written length.
- Guidance: Treat cooldown values as real ticks (`xxxSeconds * 20` = real seconds). Before adding a `PlayerTickEvent` subscriber that advances player state, check that nothing else already advances it.
- Do Not: Do not tick `Cooldowns` from a second place, and do not halve config values or constants to "restore" the old 2.1 timing without asking.
- Verification: `grep -rn "getCooldowns().tick()" src/main/java` has exactly one hit, in `TickHandler`.
- Related: `client/gui/dialogue/CooldownClock`

### 2026-10-01 - Client Code Must Not Recompute Server-Only Gameplay State

- Type: pitfall
- Status: active
- Source: debugging
- Scope: client code and common code reachable from the logical client (`StatsData` getters, client events, mixins)
- Summary: `server/util/GravityLogic` (device zones in `GravityDeviceManager`, WorldGuard, NPC gravity cache) only has real data on the server; client callers saw 0 machine gravity on dedicated servers and raced the server thread on its static maps in singleplayer. The same applied to client-side fly-ki checks that used a different formula than `FlyStatusHandler`.
- Guidance: On the client read the server-synced value instead (`ClientGravityState` from `GravityZoneSyncS2C`, synced `StatsData`), and route common code through `DistExecutor` when it needs a client holder. Mirror server formulas exactly or let the server decide and sync.
- Do Not: Do not call `GravityLogic` or other server managers from client code; do not let a singleplayer host test stand in for a dedicated-server test of client/server agreement.
- Related: `StatsData.getSyncedTrainingZone`, `ConfigManager.useServerSync`

### 2026-10-01 - Validate Every C2S Packet Against Server State

- Type: prohibition
- Status: active
- Source: review
- Scope: `common/network/C2S/*`
- Summary: An audit found packets that trusted the client for gating it only enforced in the GUI: recustomize (class swap + full heal), space pod travel without a pod, master-only skill purchase from anywhere, remote quest turn-in, uncapped `readUtf`/collection sizes, NaN floats passing `Mth.clamp`, and unthrottled handlers that broadcast a full `StatsSyncS2C`.
- Guidance: Re-check on the server what the screen assumes (nearby NPC/entity, vehicle, pending wish token, skill/offering, alive/spectator), cap every decoded string and collection, reject non-finite floats before clamping, and throttle spammable handlers with `PacketRateLimiter` (use `StatsSyncS2C.sendRequested` for immediate syncs; the 10-tick periodic sync covers drops).
- Do Not: Do not rely on a client-side button condition as the only gate.

### 2026-09-26 - Never Cache Framebuffer Attachments By Texture Id

- Type: pitfall
- Status: active
- Source: debugging
- Scope: `client/render/shader/BloomPipeline.java`, and any raw framebuffer built on another `RenderTarget`'s textures
- Summary: `RenderTarget.resize` deletes and recreates its textures and NVIDIA returns the same texture names, so a raw framebuffer whose attachments were cached by id kept pointing at the deleted textures, still reported `GL_FRAMEBUFFER_COMPLETE`, and drew nowhere. Every bloom (ki attacks and auras) vanished after the first maximise or fullscreen switch until a restart.
- Guidance: Re-attach such framebuffers once per frame. To verify, make the effect render once, then resize the window (GLFW maximise/restore, `Window.toggleFullScreen`) and read the target texture back.
- Do Not: Do not treat an unchanged texture id or a complete framebuffer status as proof that an attachment is still the live texture.

### 2026-09-26 - RenderType Clear State Leaks Into Manual Draw Passes

- Type: pitfall
- Status: active
- Source: debugging
- Scope: effects drawn manually in `PlayerEffectsRenderHandler` / `EffectBloomRenderer` (ki tasks)
- Summary: `RenderType.clearRenderState()` (and `BufferSource.endBatch()`, which calls it) leaves blending and the depth test off, depth writes on and culling on. Inside the ki pass this made everything drawn after the Final Flash/Galick Gun lightning opaque, visible through walls, and written at full strength into the bloom mask.
- Guidance: After flushing a RenderType in the middle of a manual pass, put the pass state back (`EffectBloomRenderer.restoreKiState` for ki tasks).
- Related: `KiWaveRenderer#renderGalickLightning`, `KiProjectileRenderer`

### 2026-09-23 - LevelTickEvent Fires Once Per Loaded Dimension

- Type: pitfall
- Status: active
- Source: debugging
- Scope: repo-wide (`TickEvent.LevelTickEvent` subscribers)
- Summary: `LevelTickEvent` fires for every loaded `ServerLevel` each server tick; global per-tick state advanced inside it runs N times per tick (6+ with DMZ's dimensions). The beam clash tug-of-war and meter ran 6× too fast this way until 2026-09-23.
- Guidance: In a `LevelTickEvent` handler only advance state that belongs to `event.level` (compare the entity/level reference), or move per-tick global work to `TickEvent.ServerTickEvent`.
- Do Not: Do not keep a static list of world objects and tick all of it from a level tick handler.
- Related: `BeamClashManager.advanceActiveClashes(ServerLevel)`, `BeamClash.level()`

### 2026-09-23 - ClashMeter Is A Shared Deterministic Simulation

- Type: durable-fact
- Status: active
- Source: implementation
- Scope: `common/combat/clash/ClashMeter.java`, `ClashParticipant`, `client/clash/ClientBeamClashState`
- Summary: The beam clash timing meter is simulated identically on client and server from `(seed, ticks since clash start)`; the client stamps presses with the meter time it rendered and the server re-simulates that instant and checks plausibility (latency window bounded by real time, marker consistency, monotonic claims, one press per cycle).
- Guidance: Any change to `ClashMeter` (cycle lengths, window placement, grading) changes both sides at once; keep it free of `Random`, side effects and platform-dependent math. Tune feel in `BeamClash` (`DRIFT_PER_TICK`, `MOMENTUM_DECAY`, `BURST_PER_PERFECT_PRESS`) rather than by sending meter state over the network.
- Do Not: Do not reintroduce a server-ticked meter phase in `BeamClashStateS2C`, and do not score from the client's claimed marker — it is only a consistency check against the re-simulation.

### 2026-07-12 - Post Shaders Must Output Alpha 1.0 Before The Vanilla Blit Pass

- Type: pitfall
- Status: active
- Source: debugging
- Scope: `src/main/resources/assets/dragonminez/shaders/`
- Summary: Vanilla's `blit` post program blends with `srcalpha`/`1-srcalpha` (it is not an overwrite), and undrawn horizon/fog pixels in the main buffer carry alpha 0, so a post pass that forwards `color.a` makes the swap-back blit drop those pixels and show the render target's clear color (black horizon, hardware/scene dependent).
- Guidance: Any `.fsh` used in a `shaders/post` chain whose result is blitted back to `minecraft:main` via the vanilla `blit` pass must write `fragColor` with alpha `1.0` (see `gravity_red.fsh`, `kisense_grayscale.fsh`, `impact_frame.fsh`, `taiyoken_flash.fsh`).
- Do Not: Do not propagate the sampled framebuffer alpha (`color.a`) through a post pass that feeds the vanilla `blit`.
- Verification: Stand in an active Gravity Device zone at high gravity and look at the horizon; it must tint red instead of turning black.

### 2026-05-27 - Contiguous Kill Objectives Track Together

- Type: pitfall
- Status: active
- Source: debugging
- Scope: `src/main/java/com/dragonminez/server/events/QuestEvents.java`
- Summary: Sequential quests may still present multiple kill objectives at once because quest-spawned enemies are spawned for all kill objectives when the quest starts, and natural mixed-kill quests expect simultaneous counting.
- Guidance: Treat contiguous kill objectives as one tracking block; preserve sequencing between blocks with intervening non-kill objectives instead of gating each kill objective behind earlier kill progress.
- Related: `QuestEvents.isKillObjectiveUnlocked`
