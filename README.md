![alt text](https://cdn.modrinth.com/data/cached_images/b1bab1d4848a2a7f5c8e76fc46633021efd7de66.png)

# Create Astronautics

A space exploration addon for [Create](https://modrinth.com/mod/create), built on top of Create Aeronautics and Sable. The goal is to take the contraption-building of Create off the ground and out past the atmosphere: fly through the sky with Create Aeronautics, then push further into orbit, to the Moon, and beyond using rockets and spacecraft built from Create machinery.

## Vision

- **Rockets and spacecraft** assembled from Create contraptions, using Create Aeronautics engines/propulsion as a foundation for true orbital and interplanetary travel.
- **Multiple space bodies to explore** — the Moon and Deep Space today, with more planets and moons planned, each with their own terrain, hazards, and resources.
- **Survival in a vacuum** — no breathable air, low or zero gravity, and other hazards that demand proper suits and life support to survive.
- **Space suits and life support gear** that protect players and let them work safely off-world.
- **Resources unique to space** to fuel progression once you leave Earth, tying back into Create's automation and logistics.

## Getting to space

Fly a Sable ship above Y=20000 in the Overworld and it crosses into Deep Space, taking everything connected to it and everyone aboard along with it - no loading screen, and the Earth you watched fall away beneath you on the climb is still there below when you arrive. Drop back below Y=0 in Deep Space to re-enter the Overworld sky at the same X/Z. Both heights are configurable.

## Requirements

- Minecraft 1.21.1
- [NeoForge](https://neoforged.net/) 21.1.244+
- [Create](https://modrinth.com/mod/create) 6+, [Create Aeronautics](https://modrinth.com/mod/create-aeronautics) (with Simulated), [Sable](https://modrinth.com/mod/sable) and [GeckoLib](https://modrinth.com/mod/geckolib) 4+

[Iris](https://modrinth.com/mod/iris) is optional. With it installed, shader packs are lit by the mod's own Sun and Moon (see below).

## For shader pack developers

Create Astronautics draws its own sky: a real Sun, planets, moons and a star field. The sky is drawn in the Overworld and in every dimension the mod adds. The Sun is **not** on vanilla's fixed east-west arc. Each world has its own tilt and day length, and in Deep Space the Sun is wherever it really is. When Iris is installed, the mod feeds that sky into Iris so a pack's lighting and shadows match what the player sees. This section covers what changes and how to make a pack work well with it.

The Iris integration is entirely optional (`createastronautics.iris.mixins.json`, `required: false`), and it finds Iris's classes by name at runtime. None of it applies without Iris. In the Nether and the End, Iris's own sun, moon and shadow values are left as they are.

### Dimensions

| Dimension ID | Sky / effects ID | Air | Notes |
|---|---|---|---|
| `minecraft:overworld` | `minecraft:overworld` (replaced) | Yes, thinning toward space | Real Sun and Moon; the Moon isn't always opposite the Sun |
| `astronautics:moon` | `createastronautics:moon` | None | Black sky; the Earth lights the night |
| `astronautics:mercury` | `createastronautics:mercury` | None | Black sky |
| `astronautics:venus` | `createastronautics:venus` | Thick | |
| `astronautics:mars` | `createastronautics:mars` | Thin | Butterscotch sky |
| `astronautics:deep_space` | `createastronautics:deep_space` | None | Always day; no floor (see below) |

Unmapped dimensions normally fall back to your pack's Overworld programs. To give them their own, map them in `shaders/dimension.properties`:

```properties
dimension.world_moon = astronautics:moon
dimension.world_mars = astronautics:mars
dimension.world_space = astronautics:deep_space
```

Each world's fog and sky colour is set per dimension (black on the Moon, butterscotch on Mars). Reading `fogColor` / `skyColor` instead of a hard-coded blue gets you the right sky for free.

### Iris values the mod replaces

In the skies the mod draws (the Overworld and its own dimensions), these come from the real Sun rather than from the time of day:

- **`sunPosition`** points at the Sun the player can see.
- **`moonPosition`** points at whatever lights the night: the Moon over the Earth, the Earth over the Moon. On other worlds, or when that body is below the horizon, it's the point opposite the Sun. It is **not** always opposite the Sun.
- **`shadowLightPosition`** points at whichever of those two is currently lighting the world. The switch happens when the Sun drops below the horizon, not at a fixed time.
- **The shadow map** is cast from that same light, so shadows fall away from the Sun you can see.
- **`sunAngle`** is remapped so that a pack building its own sun from `sunAngle` and `sunPathRotation` gets one at the same height and on the same side of the sky as the real Sun. At night it tracks the night light instead. In Deep Space it never goes below a slight positive elevation, because it's always day there.

**The most important thing for compatibility: build lighting from `sunPosition` / `shadowLightPosition`, not from `worldTime`, `sunAngle` or an assumed east-west arc.** Packs that do this work as they are. Packs that derive the sun from the time of day get the right brightness, but their sun direction will be off.

### Extra uniforms

The mod adds four per-frame `float` uniforms to every program:

| Uniform | Range | Meaning |
|---|---|---|
| `createastronautics_air` | 0 – 1 | How much atmosphere is between the camera and space. 1 in the Overworld near the ground and anywhere the mod doesn't draw the sky; thins to 0 climbing out to space; 0 on the Moon, Mercury and in Deep Space. Scale sky colour, sun glow, light shafts, aerial fog and sky-coloured ambient light by this. |
| `createastronautics_nightTint` | 0 – 1 | How much of the pack's own night-light colour to keep. 1 in the Overworld (moonlight); 0.2 elsewhere, so a teal "moonlight" doesn't turn red sand olive. |
| `createastronautics_sunShows` | 0 or 1 | 0 when a planet or moon is in front of the Sun (only possible in Deep Space). Multiply lens flare and sun glare by it: the planets aren't solid geometry, so depth tests won't hide the Sun behind them. |
| `createastronautics_noFloor` | 0 or 1e7 | Blocks to add below the world's bottom. 0 everywhere except Deep Space, which has no floor: its planets reach thousands of blocks below the lowest block. Add it wherever you fade to black near `bedrockLevel` or the void. |

Declare them like any other uniform:

```glsl
uniform float createastronautics_air;
uniform float createastronautics_sunShows;
```

Iris leaves a uniform nobody sets at **0**. Without the mod installed, `createastronautics_air` would read as "no air anywhere" and remove your atmosphere. Gate its use behind a pack option (for example `#define CREATE_ASTRONAUTICS`) so the pack still looks right without the mod.

### How the sky is drawn

The Sun, planets and stars are drawn as textured sky geometry, so they go through your `gbuffers_skytextured` program. To keep them looking right:

- Don't draw your own stars or sun/moon disc in these dimensions; the mod's are already there. Drawing them would put stars in front of planets.
- Don't fade the sky out below the horizon. In space there is no horizon, and a fade leaves a black band in the sky.
- Don't grey out, desaturate or half-blend textured sky objects at night. Planets and stars stay visible.

### What the mod patches in packs automatically

So that packs written before this mod existed still look reasonable, Iris's copy of a pack is adjusted as it loads. Nothing on disk changes.

- **Default options.** In a `settings.glsl` that has them, these start as: `DESATURATION` off, `SKY_VANILLA` on, `USE_FOG_COLOR` on, `STARS` off, `SUN_MOON_GROUND` off. They are only defaults; anything the player set in the pack's menu still wins.
- **BSL-style code.** A few code patterns from BSL (and packs based on it) are rewritten: building the sun from the time of day is swapped for `sunPosition` / `shadowLightPosition`, and the extra uniforms are multiplied into its sky colour, sun glow, light shafts, lens flare, bedrock fade, and day/night light colours. Programs containing `#define END` are skipped. A pack that already uses `sunPosition` and doesn't contain those exact patterns is left alone.
- **Sky phase.** In packs that look like BSL, the mod draws its sky objects in Iris's `SUN` phase, so the pack doesn't dim or blend them away.

If your pack is being patched in a way you don't want, or you'd like it recognised the way BSL is, please open an issue.

## License

All Rights Reserved.
