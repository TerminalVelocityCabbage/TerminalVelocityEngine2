# Terminal Velocity Engine 2 Model and Animation Technical Writeup

The purpose of this document is to provide a technical overview of how models and animations are defined and implemented in games made with 
Terminal Velocity Engine 2.

## Files and Their Purposes
All files are stored in the `assets` folder of the game, and are stored in toml files with a standard file extension and store some specific data related to that type of element:
- `xxx.model.toml` Stores geometry and variant information to generate models ingame from.
- `xxx.animation.toml` Stores transformations for a given bone over time.
- `xxx.animation_controller.toml` Configures how and when animations are played.

## The Model Format

A model is a list of cubes in a TOML file. They can hang from bones, which animations move, and a file can have several variants that look different.

```toml
# models/pig.model.toml
texture_size = [64, 32]

# the first is the default
[variants]
pink = "my_game:pig/pink"
spotted = "my_game:pig/spotted"
tailless = { parent = "pink", exclude_bones = ["tail"] }

[bone.body]
position = [0, 8, 0]
cube = { from = [-4, -3, -6], to = [4, 4, 6], uv = [0, 0] }

[bone.tail]
parent = "body"
position = [0, 2, 6]
rotation = [30, 0, 0]
cube = { from = [-0.5, -0.5, 0], to = [0.5, 0.5, 3], uv = [40, 0] }
```

Everything is in pixels. Rotations are in degrees, `[x, y, z]`, turned around x, then y, then z. A mistake in a file is an `IllegalArgumentException` that says where it is and what belongs there.

| key | default | meaning |
|---|---|---|
| `texture` | required, unless every variant has one | the texture every cube shows, with its namespace |
| `[textures]` | none | instead of `texture`, several by names of their own. Each cube then says which it shows |
| `texture_size` | `[16, 16]` | `[width, height]` that uvs count in, or a table of the size of each of `[textures]` |
| `[variants]` | one, `default` | see [Variants](#variants) |
| `cube` | none | a cube or a list of them, that hang from no bone |
| `[bone.<name>]` | none | see [Bones](#bones) |

### Cubes

| key | default | meaning |
|---|---|---|
| `from`, `to` | required | its lowest and highest corner. Level on one axis makes a plane |
| `grow` | `0` | how much thicker it is on every side, or `[x, y, z]`. The texture stays as it was |
| `rotation` | `[0, 0, 0]` | |
| `pivot` | its middle | the point it turns around |
| `name` | `<bone>_cube` and a number | |
| `texture` | the model's | one of `[textures]` |
| `uv` | each face from the texture's top left | `[u, v]`, the corner of the layout below, or `[u1, v1, u2, v2]`, what every face shows |
| `mirror` | `false` | mirrors the layout, for the other one of two legs |
| `east`, `west`, `top`, `bottom`, `south`, `north` | as `uv` says | the face toward +x, -x, +y, -y, +z or -z: `false` leaves it out, `[u, v]` is the top left corner of what it shows, and `[u1, v1, u2, v2]` all of it. `{ uv, rotate }` also turns that by `90`, `180` or `270` |

`uv = [u, v]` lays the six faces out around that corner as Blockbench's box UV does, for a cube `w` wide, `h` high and `d` deep:

| | `d` | `w` | `d` | `w` |
|---|---|---|---|---|
| `d` high | | top | bottom starts here, `w` wide | |
| `h` high | west | south | east | north |

A cube in any other file of a game can be written the same way: `ModelCube.of` reads one.

### Traits

A key that isn't in these tables isn't an error to the engine. It is kept as a trait of the model, bone, cube or face it is on, for the game to give a meaning to, such as leaves that sway or faces a biome colors. Check the traits you get against those you know, so that a misspelled key doesn't pass silently: `TVModel.KEYS`, `TVModel.BONE_KEYS`, `ModelCube.KEYS` and `ModelCube.FACE_KEYS` are the engine's own.

### Bones

Bones move, turn and grow with everything on them.

| key | default | meaning |
|---|---|---|
| `parent` | none | the bone it hangs from |
| `position` | `[0, 0, 0]` | where its origin is, from its parent's |
| `offset` | `[0, 0, 0]` | moves what is on it from its origin |
| `rotation` | `[0, 0, 0]` | |
| `cube` | none | a cube or a list of them, from its origin |
| `size` | the box around its cubes | what animations that grow it start from |
| `anchors` | none | points for the game to put things at, such as particles, a sound or what a hand holds: `{ mouth = [0, 1, -4] }`, or `{ position, rotation }` for each |

### Variants

Each is a model of its own in the game, `<file>_<variant>`: the texture it shows, or a table:

| key | default | meaning |
|---|---|---|
| `texture`, `textures` | the parent's | what it shows. With `textures`, only those that differ |
| `parent` | the model itself | the variant it starts from |
| `exclude_bones` | the parent's | bones it is without, and all that hangs from them. They add to the parent's |

### From Blockbench

`BlockbenchModelConverter` turns a Bedrock geometry file (`.geo.json`) into a model file, and `BlockbenchAnimationConverter` its animations. Both ask for the file when run. The model's texture is `missing:texture` until you fill it in.

## The Animation Format

Animations are TOML files in subfolders of `animations`, one for each model: `animations/<model>/<animation>.animation.toml`.

```toml
duration = 1.5
looping = true

[default.body.rotation]
"0" = [0, 0, 0]
"0.75" = { to = [0, 0, 4], interpolation = ["both", "sin"] }
"1.5" = [0, 0, 0]
```

| key | default | meaning |
|---|---|---|
| `duration` | required | seconds |
| `looping` | `false` | |
| `[layers]` | every layer at `1` | how strongly each layer shows, such as `tail = 0.5` |
| `[<layer>.<bone>.<transformation>]` | | the keyframes of a bone's `position`, `rotation`, `offset` or `grow` |
| `[[event]]` | none | see [Events](#events) |

Layers group the keyframes of parts of a movement, so that a controller can turn them up and down. One is enough for most animations.

### Keyframes

Each is the second it is reached at and the value it reaches: `[x, y, z]` for a straight line to it, or `{ to, interpolation }` for another way there. `interpolation` is when it eases, `"in"`, `"out"` or `"both"`, and how: `none`, `linear`, `step`, `sin`, `quadratic`, `cubic`, `quartic`, `quintic`, `exponential`, `circular`, `back`, `elastic`, `bounce` or `catmulrom`.

### Events
Events are actions that an artist can use to trigger actions in game timed perfectly with animations.
Events are defined by the following properties:
- name: The name of the event
- layer: The layer of the animation this event applies to. (optional)
- type: The type of event that this should execute (sound, generic)
- at: when this event should be triggered (in seconds). (you must have this OR from defined)
- from: The start and end in seconds that this animation event will evaluate as "active" (you must have this OR at defined)
- anchor: The anchor that this event should be triggered at. (optional)

An example of an event definition:
```toml
[[event]]
name = "roar"
layer = "layer_1"
type = "sound"
at = 10.0 #plays this sound 10 seconds into the animation.
anchor = "back_of_throat"

[[event]]
name = "spawn_fire"
type = "generic"
from = [0.0, 10.0] #between 0 and 10 seconds into this animation spawn_fire will be "active"
anchor = "back_of_throat"
```

## The Animation Controller Format
Animation controllers define how and when animations are played. These take in some context for the entity being animated 
and process it into variables that animations may or may not use to determine how to play their animations.
Animation controllers should be able to toggle animation layers and their influence.

Animation controllers are defined by the following properties:
- variables: The variables that are used to evaluate context and determine how animations are played.
- animations: The actual evaluation functions that determine when and how animations are played.

Some built-in variables are:
- time: The time in seconds since this animation started playing. (shorthand for anim_time("this_animation_identifier"))
- delta: The time in seconds since the last frame.
- anim_time(animation_identifier): The time in seconds since the specified animation started playing.

An example of an animation controller definition:
```toml
[variables]
speed = "float" #name = type
on_ground = "bool"
above_water = "bool"
height = "float"
position = "vector3" #Exposes position.x, position.y, position.z, position.length
```

### Built-in Functions
- `if(condition, true_value, false_value)`: Returns `true_value` if `condition` is non-zero, otherwise returns `false_value`.
- `clamp(value, min, max)`: Clamps `value` between `min` and `max`.
- `dot(x1, y1, z1, x2, y2, z2)`: Returns the dot product of two 3D vectors defined by their components.

Animations are defined by the following properties:
- animation: The identifier of the animation. (e.g. `namespace:model_name/animation_name`)
- influence: An expression that determines the weight of this animation based on some context usually expected to evaluate
to a float between 0 and 1.
- trigger: Allows the user to define the trigger for this animation (when no influence expression is defined), and what happens
after the animation is finished. Acceptable post-actions are: reset and hold. A trigger and an influence expression cannot be defined at the same time.
- layers: Allow you to control the influence of specific layers of an animation here similarly to the influence property.
- priority: An optional integer that determines the priority of this animation relative to other animations. Default: 1
- blend: An optional string that determines how this animation should blend with other animations. Particularly useful 
for animations with conflicting priorities. (override, additive) Default: additive
- ease: How to ease the animation in and out. (linear, step, sin, quadratic, cubic, quartic, quintic, exponential, 
circular, back, elastic, bounce, catmulrom) Default: linear
- fade_in: An optional float that determines how long in seconds this animation should take to fade in.
- fade_out: An optional float that determines how long in seconds this animation should take to fade out. A fade out is 
triggered when the animation is finished playing or when it is interrupted.
- speed: An optional expression that determines the speed of this animation. Default: 1.0
- progress: An optional expression that determines the progress of this animation as a float between 0 and 1. If this is 
defined, the animation's time is set to `progress * duration`.

```toml
[[animations]]
animation = "game:tyrannosaurus_adult_v2/idle" #must match an actual identifier of an animation
influence = "1.0 - clamp(speed / 5.0, 0.0, if(on_ground, 1.0, 0.0))" #expression that determines the weight of this animation based on some context.
speed = "speed / 5.0" #modulate the speed of the animation based on the speed of the entity.

[[animations]]
animation = "game:tyrannosaurus_adult_v2/look_left"
progress = "clamp(angular_velocity / 10.0, 0.0, 1.0)" #directly set the progress of this animation based on angular velocity.

[[animations]]
animation = "game:tyrannosaurus_adult_v2/fall"
influence = "if(!on_ground && !above_water, 1.0, 0.0)"

[[animations]]
animation = "game:tyrannosaurus_adult_v2/dive"
influence = "if(!on_ground && !above_water, 1.0, 0.0)"
ease = "sin" #This animation will have its influence scaled by a sin curve during the fade in and out periods.
fade_in = 0.5 #This animation will take 0.5 seconds to fade in.
fade_out = 0.5 #This animation will take 0.5 seconds to fade out.
[animation.layers]
arm_swinging = "if(height > 10, 1.0, 0.0)" #you can control influence of specific layers of an animation here.

[[animations]]
animation = "game:tyrannosaurus_adult_v2/attack"
trigger = ["initiate_attack", "reset"] #triggers this animation to play when the specified trigger is called.
priority = 2 #set this value to control the priority of this animation relative to other animations.
blend = "override" #means that this animation will prevent any animations with a lower priority from playing.
```