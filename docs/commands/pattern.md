# `//pattern`

Choose the blocks that `#pattern` stands for.

Without a pattern, the block menu opens on your client: click blocks to add them, give each one a weight, and confirm. The menu only shows the blocks you may place. It needs WorldEdit on your client; without it, type the pattern.

The menu also opens when you type a command without its blocks, such as `//set`, or with `?` where the blocks go, such as `//cyl ? 5 3`. The command then runs with what you chose.

## Usage

```
//pattern [<pattern>]
```

## Arguments

| Argument | Meaning |
|---|---|
| `pattern` | The [pattern](../patterns.md) to save. |

## Examples

| Command | What it does |
|---|---|
| `//pattern` | Open the block menu. |
| `//pattern 60%stonebrick,40%cobblestone` | Save a mix without the menu. |
| `//set #pattern` | Fill the selection with the saved blocks. |

[All commands](../README.md)
