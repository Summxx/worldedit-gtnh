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

import java.util.Collections;
import java.util.Set;

import javax.annotation.Nullable;

import com.sk89q.worldedit.LocalConfiguration;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.blocks.BlockType;
import com.sk89q.worldedit.entity.BaseEntity;
import com.sk89q.worldedit.entity.Entity;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.extent.AbstractDelegateExtent;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.util.Location;

/**
 * Keeps the edits of players without the {@code worldedit.anyblock} permission to the building blocks of
 * the configuration.
 *
 * <p>
 * Such a player places building blocks only, and only over air, building blocks and clearable blocks.
 * Blocks with a tile entity and entities are left alone, except the copy blocks (shapes, microblocks)
 * whose materials are all building blocks. Undo and redo go through here too, so they can't bring back
 * a block the player has since mined.
 * </p>
 */
public class BuildBlocksExtent extends AbstractDelegateExtent {

    private final Set<String> buildBlocks;
    private final Set<String> clearableBlocks;
    private final Set<String> copyBlocks;

    /**
     * Create a new instance.
     *
     * @param extent          the extent
     * @param buildBlocks     the registry names of the blocks that can be placed and replaced
     * @param clearableBlocks the registry names of the blocks that can only be replaced
     */
    public BuildBlocksExtent(Extent extent, Set<String> buildBlocks, Set<String> clearableBlocks) {
        this(extent, buildBlocks, clearableBlocks, Collections.<String>emptySet());
    }

    /**
     * Create a new instance.
     *
     * @param extent          the extent
     * @param buildBlocks     the registry names of the blocks that can be placed and replaced
     * @param clearableBlocks the registry names of the blocks that can only be replaced
     * @param copyBlocks      the registry names of the blocks with a tile entity that can be copied when
     *                        they only hold building blocks
     */
    public BuildBlocksExtent(Extent extent, Set<String> buildBlocks, Set<String> clearableBlocks,
        Set<String> copyBlocks) {
        super(extent);
        this.buildBlocks = checkNotNull(buildBlocks);
        this.clearableBlocks = checkNotNull(clearableBlocks);
        this.copyBlocks = checkNotNull(copyBlocks);
    }

    /**
     * Create the rules of a configuration.
     *
     * @param extent the extent
     * @param config the configuration
     * @return the extent
     */
    public static BuildBlocksExtent of(Extent extent, LocalConfiguration config) {
        return new BuildBlocksExtent(extent, config.buildBlocks, config.clearableBlocks, config.copyBlocks);
    }

    /**
     * Whether an actor's edits are kept to the building blocks.
     *
     * @param actor  who edits, or null for an edit nobody asked for
     * @param config the configuration
     * @return true if only building blocks may be placed
     */
    public static boolean appliesTo(@Nullable Actor actor, @Nullable LocalConfiguration config) {
        return actor != null && config != null
            && !config.buildBlocks.isEmpty()
            && !actor.hasPermission("worldedit.anyblock");
    }

    /**
     * Whether a block is one of the building blocks.
     *
     * @param id          the block ID
     * @param buildBlocks the registry names of the building blocks
     * @return true if it can be placed
     */
    public static boolean isBuildBlock(int id, Set<String> buildBlocks) {
        String name = BlockType.registryName(id);
        return name != null && buildBlocks.contains(name);
    }

    /**
     * @param block a block
     * @return true for air, a building block without data, and a copy block that only holds building blocks
     */
    public boolean canPlace(BaseBlock block) {
        if (block.isAir()) {
            return true;
        }
        String name = BlockType.registryName(block.getId());
        if (name == null) {
            return false;
        }
        if (!block.hasNbtData()) {
            return buildBlocks.contains(name);
        }
        return copyBlocks.contains(name) && BuildTileData.holdsOnly(block.getNbtData(), buildBlocks);
    }

    private boolean canReplace(BaseBlock old) {
        if (old.isAir()) {
            return true;
        }
        String name = BlockType.registryName(old.getId());
        if (name == null) {
            return false;
        }
        if (copyBlocks.contains(name)) {
            return old.hasNbtData() && BuildTileData.holdsOnly(old.getNbtData(), buildBlocks);
        }
        if (!(buildBlocks.contains(name) || clearableBlocks.contains(name))) {
            return false;
        }
        // Asked last: this reads the tile entity
        return !old.hasNbtData();
    }

    @Override
    public boolean setBlock(Vector location, BaseBlock block) throws WorldEditException {
        if (!canPlace(block) || !canReplace(getLazyBlock(location))) {
            return false;
        }
        return super.setBlock(location, block);
    }

    @Override
    public @Nullable Entity createEntity(Location location, BaseEntity entity) {
        return null;
    }
}
