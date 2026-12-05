# WorldEdit GTNH - deco build fork

Fork of [worldedit-gtnh](https://github.com/GTNewHorizons/worldedit-gtnh) for survival servers: players can use
WorldEdit to build with deco blocks only, so it can't be used to cheat. Operators keep full WorldEdit.

## Install

This jar is the whole WorldEdit, don't add the regular one: remove any other WorldEdit jar first.
Needs GTNHLib (already in GTNH), and ServerUtilities for the ranks.

- **Server:** put the jar in `mods/`.
- **Clients:** optional, only needed for the block menu. Same jar in `mods/`.
- [WorldEditCUI Forge Edition](https://www.curseforge.com/projects/242932) works with it if
  you want to see your selection.

## Server setup

Singleplayer needs no setup: you are an operator, so you get the full WorldEdit. On a server, the server must have the
mod; a client jar alone does nothing there.

1. **Block list.** Copy the `limits` block of [examples/worldedit.cfg](examples/worldedit.cfg) into
   `config/worldedit/worldedit.cfg`. It is a GTNH 2.9 deco list (vanilla, Chisel, Ztones, ExU coloured blocks...),
   edit it as you like, then `/we reload`.
   - `buildBlocks`: blocks players can place.
   - `clearableBlocks`: blocks they can remove or replace but not place (terrain, plants).
   - `copyBlocks`: ArchitectureCraft shapes, microblocks, LittleTiles and Carpenter's blocks. They can be copied and
     pasted when everything inside them is a build block.
2. **Ranks.** GTNH ships with ServerUtilities ranks off: set `B:enabled=true` in the `ranks` block of
   `serverutilities/serverutilities.cfg`. Without ranks, only operators can use WorldEdit.
3. **Permissions.** In `serverutilities/server/ranks.txt`:
   - add [examples/ranks-player.txt](examples/ranks-player.txt) to `[player]`: players get the building commands
     (selection, set, walls, shapes, copy/paste, brushes, undo), limited to the block list. Regen, restore,
     schematics and the super pickaxe stay for operators.
   - add [examples/ranks-admin.txt](examples/ranks-admin.txt) to `[admin]`: operators also read the `[player]`
     lines, these 3 lines give them back full WorldEdit.
4. Restart the server.

Players without `worldedit.anyblock` can then only place build blocks, only replace air, build blocks or clearable
blocks, never touch a block with a tile entity, and never spawn entities. Undo and redo follow the same rules, and
copy/paste leaves out anything that isn't allowed.

## Block menu

- Type a command without blocks (`//set`, `//walls`, `//brush sphere`) and a menu opens with the blocks you can use.
- Click blocks to add them, `-` and `+` change their share (shift for steps of 1), `x` removes one. Done runs the command.
- `?` works anywhere a block list goes: `//cyl ? 5 3`.
- `//pattern` saves a mix, `#pattern` reuses it: `//replace stone #pattern`.
- Presets: name a mix and press Save preset. Click a preset to load it, shift + right click to delete it.
  They are saved on your side in `config/worldedit/menu-presets.txt`.

## AI use

This fork contains AI-generated code. I use LLMs as a tool to go faster: I don't do this full time, and it lets me
turn ideas into something usable in the time I have. Everything was tested in game, and it runs on a GTNH 2.9 server.

---

<img src="https://raw.githubusercontent.com/EngineHub/WorldEdit/master/worldedit-logo.svg" alt="WorldEdit" width="400">

[WorldEdit](https://github.com/EngineHub/WorldEdit/tree/forge-archive/1.7.10) for Minecraft 1.7.10, maintained for
[GT New Horizons](https://github.com/GTNewHorizons/GT-New-Horizons-Modpack). Select an area, then fill it, copy it,
reshape it, regenerate it or restore it from a backup.

Requires [GTNHLib](https://github.com/GTNewHorizons/GTNHLib).

## What this fork adds

**Big edits don't freeze the server.** Edits are spread over server ticks within a time budget, so the server keeps
running while a large `//set`, `//copy`, `//paste`, `//undo` or `//regen` goes through. [`//cancel`](docs/commands/cancel.md)
stops your queued edits, and whatever was already done can be undone. Schematics load on a background thread.

**Restore from ServerUtilities backups.** [`//restore`](docs/commands/restore.md) reads the backups ServerUtilities
already makes, with no extra setup: select an area, pick a backup with [`//snapshot`](docs/commands/snapshot.md), and
put that area back the way it was.

**`//regen` works with modded world generation.** It regenerates chunks with the world's own generator, RWG included,
decorates them, and leaves the blocks outside your selection untouched, chests included.

**Made for modded blocks.**
- **Tile entities:** GregTech machines, chests and other blocks with stored data are copied, pasted and undone with
  their contents, and replacing them doesn't spill their inventories on the ground.
- **EndlessIDs:** block IDs and metadata above the vanilla limits work, as in `//set 3034:824`.
- **Attached blocks:** torches, doors, ProjectRed wires and gates, AE2 cables with covers and other ForgeMultipart
  blocks are placed after the blocks they sit on and removed before them, so nothing pops off or gets duplicated.
- **Fluids, plants and terrain:** modded fluids are drained by `//drain`, brushes aim through modded plants, and
  `//smooth -n` treats modded stone and dirt as terrain.
- **Rotation:** ArchitectureCraft, Carpenter's Blocks and ForgeMultipart microblocks turn correctly with `//rotate`.

**Safe on a server.**
- **Memory:** undo history is stored compactly and capped per player, so large edits don't use up the server's memory.
- **Permissions:** permission nodes are checked through ServerUtilities ranks when it is installed. See
  [permissions](docs/permissions.md).
- **Wand:** only the wand given by [`//wand`](docs/commands/wand.md) selects, so ordinary wooden axes work as tools.

**Modern commands.** Every command has tab completion and its own documentation page, and `//pos1`, `//pos2` and
`//chunk` accept `~` relative coordinates.

## Commands

See the [command documentation](docs/README.md) for everything you can type.

## Configuration

Settings are in `config/worldedit/worldedit.cfg`, see [configuration](docs/configuration.md). An old
`worldedit.properties` is imported once on first start. Who can use what is described in
[permissions](docs/permissions.md).

## Adding or changing a command

Commands are [Brigadier](https://github.com/Mojang/brigadier) trees, registered through GTNHLib. Each group in
`com.sk89q.worldedit.command` declares its whole tree in a `register` method, with the code of the commands below it.
The helpers are in `com.sk89q.worldedit.command.brigadier`.

Every command needs a page in `docs/commands`. `CommandDocsTest` fails if a command has no page, or if its page does not
show its real usage.
