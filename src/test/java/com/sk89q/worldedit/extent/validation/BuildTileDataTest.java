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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.sk89q.jnbt.CompoundTag;
import com.sk89q.jnbt.CompoundTagBuilder;
import com.sk89q.jnbt.ListTag;

public class BuildTileDataTest {

    private static final String DECO = "Ztones:tile.laveBlock";
    private static final String DIAMOND = "minecraft:diamond_block";

    private final Set<String> buildBlocks = new HashSet<String>(Arrays.asList(DECO, "chisel:cubit"));

    @Before
    public void nameTheMicroMaterials() {
        final Map<String, String> materials = new HashMap<String, String>();
        materials.put("Ztones:tile.laveBlock_12", DECO);
        materials.put("tile.chisel.cubit_3", "chisel:cubit");
        materials.put("tile.blockDiamond", DIAMOND);
        BuildTileData.setMicroMaterials(materials::get);
    }

    @After
    public void clear() {
        BuildTileData.setMicroMaterials(key -> null);
    }

    private static CompoundTagBuilder at(String id) {
        return CompoundTagBuilder.create()
            .putString("id", id)
            .putInt("x", -331)
            .putInt("y", 23)
            .putInt("z", 10);
    }

    private boolean passes(CompoundTagBuilder data) {
        return BuildTileData.holdsOnly(data.build(), buildBlocks);
    }

    private static CompoundTagBuilder shape(String base) {
        return at("gcewing.shape").putInt("Shape", 0)
            .putString("BaseName", base)
            .putInt("BaseData", 12)
            .putByte("side", (byte) 3)
            .putByte("turn", (byte) 3);
    }

    @Test
    public void aShapeOfABuildingBlockPasses() {
        assertTrue(passes(shape(DECO)));
        assertTrue(
            passes(
                shape(DECO).putInt("Disconnected", 5)
                    .putByte("offsetX", (byte) 1)));
        assertTrue(
            passes(
                shape(DECO).putString("Name2", "chisel:cubit")
                    .putInt("Data2", 3)));
    }

    @Test
    public void aShapeOfAnotherBlockFails() {
        assertFalse(passes(shape(DIAMOND)));
        assertFalse(passes(shape(DECO).putString("Name2", DIAMOND)));
        assertFalse(passes(at("gcewing.shape").putInt("Shape", 0)));
        assertFalse(
            passes(
                shape(DECO).put(
                    "Items",
                    CompoundTagBuilder.create()
                        .build())));
    }

    private static CompoundTag part(String id, String material) {
        return CompoundTagBuilder.create()
            .putString("id", id)
            .putString("material", material)
            .putByte("shape", (byte) 16)
            .build();
    }

    private static CompoundTagBuilder multipart(CompoundTag... parts) {
        return at("savedMultipart").put("parts", new ListTag(CompoundTag.class, Arrays.asList(parts)));
    }

    @Test
    public void microblocksOfBuildingBlocksPass() {
        assertTrue(
            passes(multipart(part("mcr_edge", "tile.chisel.cubit_3"), part("mcr_face", "Ztones:tile.laveBlock_12"))));
    }

    @Test
    public void otherPartsAndMaterialsFail() {
        assertFalse(passes(multipart(part("mcr_face", "tile.blockDiamond"))));
        assertFalse(passes(multipart(part("mcr_face", "unknown"))));
        assertFalse(passes(multipart(part("mcr_face", "tile.chisel.cubit_3"), part("ae2_cablebus", "x"))));
        assertFalse(passes(multipart()));
        assertFalse(
            passes(
                multipart(
                    CompoundTagBuilder.create()
                        .putString("id", "mcr_face")
                        .putString("material", "tile.chisel.cubit_3")
                        .put(
                            "extra",
                            CompoundTagBuilder.create()
                                .build())
                        .build())));
    }

    private static CompoundTagBuilder tile(String kind, String block) {
        return CompoundTagBuilder.create()
            .putString("tID", kind)
            .putString("block", block)
            .putInt("meta", 12)
            .putInt("bSize", 1)
            .putInt("cVecx", 14)
            .putInt("cVecy", 14)
            .putInt("cVecz", 1)
            .putInt("bBox0minX", 14)
            .putInt("bBox0minY", 14)
            .putInt("bBox0minZ", 1)
            .putInt("bBox0maxX", 16)
            .putInt("bBox0maxY", 16)
            .putInt("bBox0maxZ", 2);
    }

    private static CompoundTagBuilder tiles(CompoundTagBuilder... tiles) {
        CompoundTagBuilder data = at("LittleTilesTileEntity").putInt("tilesCount", tiles.length);
        for (int i = 0; i < tiles.length; i++) {
            data.put("t" + i, tiles[i].build());
        }
        return data;
    }

    @Test
    public void littleTilesOfBuildingBlocksPass() {
        assertTrue(
            passes(
                tiles(
                    tile("BlockTileBlock", DECO),
                    tile("BlockTileColored", "chisel:cubit").putInt("color", 0xFF00FF))));
        assertTrue(passes(tiles(tile("BlockTileBlock", DECO).putInt("cutoutType", 2))));
    }

    @Test
    public void otherTilesFail() {
        assertFalse(passes(tiles(tile("BlockTileBlock", DECO), tile("BlockTileBlock", DIAMOND))));
        assertFalse(passes(tiles(tile("BlockTileTE", DECO))));
        assertFalse(passes(tiles(tile("BlockTileBlock", DECO).putByte("isStructure", (byte) 1))));
        assertFalse(
            passes(
                tiles(
                    tile("BlockTileBlock", DECO).put(
                        "tileEntity",
                        CompoundTagBuilder.create()
                            .build()))));
        assertFalse(passes(tiles()));
    }

    private static CompoundTag cover(String name) {
        return CompoundTagBuilder.create()
            .putString("cbUniqueId", name)
            .putByte("cbAttribute", (byte) 6)
            .putShort("Damage", (short) 15)
            .putByte("Count", (byte) 1)
            .putShort("id", (short) 2441)
            .build();
    }

    private static CompoundTagBuilder frame(CompoundTag... items) {
        List<CompoundTag> list = new ArrayList<CompoundTag>(Arrays.asList(items));
        return at("TileEntityCarpentersBlock").putInt("cbMetadata", 3)
            .putString("cbDesign", "")
            .putString("cbOwner", "e2fb4230-b4d7-4244-a634-36b2673c832f")
            .putString("cbChiselDesign_0", "")
            .put("cbAttrList", new ListTag(CompoundTag.class, list));
    }

    @Test
    public void aFrameCoveredWithBuildingBlocksPasses() {
        assertTrue(passes(frame()));
        assertTrue(passes(frame(cover(DECO))));
    }

    @Test
    public void aFrameWithAnythingElseFails() {
        assertFalse(passes(frame(cover(DECO), cover(DIAMOND))));
        assertFalse(passes(frame(cover("minecraft:dye"))));
        assertFalse(
            passes(
                frame(
                    cover(DECO).createBuilder()
                        .put(
                            "tag",
                            CompoundTagBuilder.create()
                                .build())
                        .build())));
        assertFalse(passes(frame().put("Items", new ListTag(CompoundTag.class, new ArrayList<CompoundTag>()))));
    }

    @Test
    public void otherTileEntitiesFail() {
        assertFalse(passes(at("Chest")));
        assertFalse(passes(at("TileEntityCarpentersSafe")));
        assertFalse(passes(CompoundTagBuilder.create()));
        assertFalse(BuildTileData.holdsOnly(null, buildBlocks));
    }
}
