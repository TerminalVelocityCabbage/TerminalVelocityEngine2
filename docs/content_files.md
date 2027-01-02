# Terminal Velocity Engine 2 Content Files

`engine.content` reads the TOML files that games and mods make content from. Mistakes name the file, the key, what was written and what
can be there instead, and a key that nothing reads is a mistake too, so misspellings don't pass silently.

## Reading a kind of file

`ContentFiles.read` gives every file of a `ResourceCategory`, of any namespace. What the reader throws as an `IllegalArgumentException` is
listed with the mistakes of all other files, and then the game stops:

```java
ContentFiles.read(fileSystem, SONG, (identifier, config) -> {
    var table = new Table(config, "at the top");
    songs.register(identifier, new Song(table.strings("notes", null), table.number("volume", new Property(1, 0, 2, false))));
    table.finish(); // any key left is a mistake
});
```

A `Table` takes each key once. A null default makes it required. A `Property` is a number's default and limits, and a `Range` is read from
`[min, max]` or one number. `registered` finds what a name is in a registry, and `named` also takes `*` for any letters, `#` for a tag and
a `?` at the end for what may not exist.

Call `GameFileSystem.setMainNamespace` with the game's own namespace to read its files before those of mods.

## Tags

Content that implements `Tagged` can be grouped by `tags/<name>.tag.toml` files. The game names the keys they can have and applies each once
its registry is filled:

```java
var tags = new TagFiles(fileSystem, "songs", "instruments");
tags.apply("songs", "song", songs, Song::tag);
```

Set the override rule of `ResourceCategory.TAG` to `MERGE` to let mods add to the tags of others.

## Templates

One file can stand for many, such as one for the logs of every wood. What that means is up to the game: it implements `FileTemplates`, which
tells templates from other files and makes files of them, and sets it with `GameFileSystem.setFileTemplates`. A file written by hand is used
instead of one a template would make under the same name.

## Entity files

An entity file can start from `entity_templates/<name>.entity_template.toml` with `parent`, and replace any part of it. A `{name}` in
either is filled in from `[settings]`, and `{mod}` and `{name}` are the file's own namespace and name:

```toml
parent = "mymod:fish"

[settings]
roam = 10
```

`EntityTemplateRegistrationEvent.createEntityTemplateFromFile` reads them this way, and `EntityTemplates.resolve` does for other uses.
