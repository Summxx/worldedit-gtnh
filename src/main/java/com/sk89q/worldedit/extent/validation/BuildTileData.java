/*
 * WorldEdit, a Minecraft world manipulation toolkit
 * Copyright (C) sk89q <http://www.sk89q.com>
 * Copyright (C) WorldEdit team and contributors
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License
 * for more details.
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package com.sk89q.worldedit.extent.validation;

import static com.google.common.base.Preconditions.checkNotNull;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import com.sk89q.jnbt.ByteArrayTag;
import com.sk89q.jnbt.CompoundTag;
import com.sk89q.jnbt.IntArrayTag;
import com.sk89q.jnbt.ListTag;
import com.sk89q.jnbt.StringTag;
import com.sk89q.jnbt.Tag;

/**
 * Reads the blocks that keep their material in a tile entity: ArchitectureCraft shapes, ForgeMultipart
 * microblocks, LittleTiles and Carpenter's blocks.
 *
 * <p>
 * A tile entity passes when every material in it is a building block and it holds nothing else. Anything
 * this class doesn't know (another part, a structure, an item with a tag) makes it fail.
 * </p>
 */
public final class BuildTileData {

    private static final Set<String> POSITION = keys("id", "x", "y", "z");

    private static final Set<String> SHAPE = keys(
        "Shape",
        "BaseName",
        "BaseData",
        "Name2",
        "Data2",
        "side",
        "turn",
        "Disconnected",
        "offsetX");

    private static final Set<String> MICROBLOCK = keys("id", "material", "shape");

    private static final Pattern TILE = Pattern.compile("t[0-9]+");
    private static final Pattern TILE_KEY = Pattern
        .compile("tID|block|meta|color|bSize|disableCollision|cVec[xyz]|bBox[0-9]+(min|max)[XYZ]|cutout[A-Za-z]+");
    private static final Set<String> TILE_KINDS = keys("BlockTileBlock", "BlockTileColored");

    private static final Pattern FRAME_KEY = Pattern.compile("cbMetadata|cbDesign|cbOwner|cbChiselDesign_[0-9]+");
    private static final Set<String> FRAME_ITEM = keys("cbUniqueId", "cbAttribute", "Damage", "Count", "id");

    private static volatile Function<String, String> microMaterials = key -> null;

    private BuildTileData() {}

    /**
     * Tell how to name the block behind a ForgeMultipart material.
     *
     * @param lookup gives the registry name of a material's block, or null if it is not a plain block
     */
    public static void setMicroMaterials(Function<String, String> lookup) {
        microMaterials = checkNotNull(lookup);
    }

    /**
     * @param data        a block's tile entity
     * @param buildBlocks the registry names of the building blocks
     * @return true if the tile entity is one of the known kinds and only holds building blocks
     */
    public static boolean holdsOnly(@Nullable CompoundTag data, Set<String> buildBlocks) {
        if (data == null) {
            return false;
        }
        Map<String, Tag> tags = data.getValue();
        String id = text(tags.get("id"));
        if (id == null) {
            return false;
        }
        switch (id) {
            case "gcewing.shape":
                return shape(tags, buildBlocks);
            case "savedMultipart":
                return microblocks(tags, buildBlocks);
            case "LittleTilesTileEntity":
                return littleTiles(tags, buildBlocks);
            case "TileEntityCarpentersBlock":
                return frame(tags, buildBlocks);
            default:
                return false;
        }
    }

    private static boolean shape(Map<String, Tag> tags, Set<String> buildBlocks) {
        for (Map.Entry<String, Tag> tag : tags.entrySet()) {
            if (!(POSITION.contains(tag.getKey()) || SHAPE.contains(tag.getKey())) || !plain(tag.getValue())) {
                return false;
            }
        }
        String cladding = text(tags.get("Name2"));
        return buildBlocks.contains(text(tags.get("BaseName")))
            && (!tags.containsKey("Name2") || "".equals(cladding) || buildBlocks.contains(cladding));
    }

    private static boolean microblocks(Map<String, Tag> tags, Set<String> buildBlocks) {
        for (Map.Entry<String, Tag> tag : tags.entrySet()) {
            if (tag.getKey()
                .equals("parts")) {
                continue;
            }
            if (!POSITION.contains(tag.getKey()) || !plain(tag.getValue())) {
                return false;
            }
        }
        List<Map<String, Tag>> parts = compounds(tags.get("parts"));
        if (parts == null || parts.isEmpty()) {
            return false;
        }
        for (Map<String, Tag> part : parts) {
            if (!MICROBLOCK.containsAll(part.keySet()) || !allPlain(part)) {
                return false;
            }
            String kind = text(part.get("id"));
            String material = text(part.get("material"));
            // Cables, wires and the like are parts too, only microblocks are named mcr_
            if (kind == null || !kind.startsWith("mcr_") || material == null) {
                return false;
            }
            if (!buildBlocks.contains(microMaterials.apply(material))) {
                return false;
            }
        }
        return true;
    }

    private static boolean littleTiles(Map<String, Tag> tags, Set<String> buildBlocks) {
        int tiles = 0;
        for (Map.Entry<String, Tag> tag : tags.entrySet()) {
            String key = tag.getKey();
            if (POSITION.contains(key) || key.equals("tilesCount")) {
                if (!plain(tag.getValue())) {
                    return false;
                }
                continue;
            }
            if (!TILE.matcher(key)
                .matches() || !(tag.getValue() instanceof CompoundTag)) {
                return false;
            }
            Map<String, Tag> tile = ((CompoundTag) tag.getValue()).getValue();
            for (Map.Entry<String, Tag> value : tile.entrySet()) {
                // A structure (door, storage...) or a tile holding a tile entity has other keys
                if (!TILE_KEY.matcher(value.getKey())
                    .matches() || !plain(value.getValue())) {
                    return false;
                }
            }
            if (!TILE_KINDS.contains(text(tile.get("tID"))) || !buildBlocks.contains(text(tile.get("block")))) {
                return false;
            }
            tiles++;
        }
        return tiles > 0;
    }

    private static boolean frame(Map<String, Tag> tags, Set<String> buildBlocks) {
        for (Map.Entry<String, Tag> tag : tags.entrySet()) {
            String key = tag.getKey();
            if (key.equals("cbAttrList")) {
                continue;
            }
            if (!(POSITION.contains(key) || FRAME_KEY.matcher(key)
                .matches()) || !plain(tag.getValue())) {
                return false;
            }
        }
        if (!tags.containsKey("cbAttrList")) {
            return true;
        }
        List<Map<String, Tag>> items = compounds(tags.get("cbAttrList"));
        if (items == null) {
            return false;
        }
        // Covers, and also dyes and overlays: all of them drop when the block is broken
        for (Map<String, Tag> item : items) {
            if (!FRAME_ITEM.containsAll(item.keySet()) || !allPlain(item)
                || !buildBlocks.contains(text(item.get("cbUniqueId")))) {
                return false;
            }
        }
        return true;
    }

    private static Set<String> keys(String... keys) {
        return new HashSet<String>(Arrays.asList(keys));
    }

    @Nullable
    private static String text(@Nullable Tag tag) {
        return tag instanceof StringTag ? ((StringTag) tag).getValue() : null;
    }

    /** A number or a text: nothing that could hold an inventory. */
    private static boolean plain(Tag tag) {
        return !(tag instanceof CompoundTag || tag instanceof ListTag
            || tag instanceof ByteArrayTag
            || tag instanceof IntArrayTag);
    }

    private static boolean allPlain(Map<String, Tag> tags) {
        for (Tag tag : tags.values()) {
            if (!plain(tag)) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    private static List<Map<String, Tag>> compounds(@Nullable Tag tag) {
        if (!(tag instanceof ListTag)) {
            return null;
        }
        List<Map<String, Tag>> maps = new java.util.ArrayList<Map<String, Tag>>();
        for (Tag item : ((ListTag) tag).getValue()) {
            if (!(item instanceof CompoundTag)) {
                return null;
            }
            maps.add(((CompoundTag) item).getValue());
        }
        return maps;
    }
}
