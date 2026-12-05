package com.sk89q.worldedit.extent.validation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.sk89q.jnbt.CompoundTag;
import com.sk89q.jnbt.CompoundTagBuilder;
import com.sk89q.worldedit.BlockVector;
import com.sk89q.worldedit.LocalConfiguration;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.blocks.BlockType;
import com.sk89q.worldedit.blocks.ModdedBlockProperties;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.extent.NullExtent;

public class BuildBlocksExtentTest {

    private static final int AIR = 0;
    private static final int STONE_BRICK = 98;
    private static final int DIAMOND_BLOCK = 57;
    private static final int TALL_GRASS = 31;
    private static final int FRAME = 2000;
    private static final int MACHINE = 2001;
    private static final int SHAPE = 2002;

    private static final Vector HERE = new Vector(1, 2, 3);

    private final Map<BlockVector, BaseBlock> world = new HashMap<BlockVector, BaseBlock>();

    private final Extent ground = new NullExtent() {

        @Override
        public BaseBlock getBlock(Vector position) {
            BaseBlock block = world.get(position.toBlockVector());
            return block != null ? block : new BaseBlock(AIR);
        }

        @Override
        public BaseBlock getLazyBlock(Vector position) {
            return getBlock(position);
        }

        @Override
        public boolean setBlock(Vector position, BaseBlock block) {
            world.put(position.toBlockVector(), block);
            return true;
        }
    };

    private final Set<String> buildBlocks = new HashSet<String>(
        Arrays.asList("minecraft:stonebrick", "CarpentersBlocks:blockCarpentersBlock"));
    private final Set<String> clearableBlocks = Collections.singleton("minecraft:tallgrass");
    private final Set<String> copyBlocks = Collections.singleton("ArchitectureCraft:shape");
    private final BuildBlocksExtent extent = new BuildBlocksExtent(ground, buildBlocks, clearableBlocks, copyBlocks);

    @Before
    public void nameTheBlocks() {
        final Map<Integer, String> names = new HashMap<Integer, String>();
        names.put(STONE_BRICK, "minecraft:stonebrick");
        names.put(DIAMOND_BLOCK, "minecraft:diamond_block");
        names.put(TALL_GRASS, "minecraft:tallgrass");
        names.put(FRAME, "CarpentersBlocks:blockCarpentersBlock");
        names.put(MACHINE, "gregtech:gt.blockmachines");
        names.put(SHAPE, "ArchitectureCraft:shape");
        BlockType.setModdedProperties(new ModdedBlockProperties() {

            @Override
            public boolean canPassThrough(int id) {
                return false;
            }

            @Override
            public boolean isLiquid(int id) {
                return false;
            }

            @Override
            public boolean isTranslucent(int id) {
                return false;
            }

            @Override
            public boolean isNaturalTerrain(int id) {
                return false;
            }

            @Override
            public String getName(int id) {
                return names.get(id);
            }
        });
    }

    @After
    public void clear() {
        BlockType.setModdedProperties(null);
    }

    private static CompoundTag data() {
        return CompoundTagBuilder.create()
            .putString("cover", "minecraft:diamond_block")
            .build();
    }

    private int typeHere() {
        return ground.getBlock(HERE)
            .getType();
    }

    @Test
    public void aBuildingBlockIsPlacedInAirAndRemovedAgain() throws Exception {
        assertTrue(extent.setBlock(HERE, new BaseBlock(STONE_BRICK)));
        assertEquals(STONE_BRICK, typeHere());

        assertTrue(extent.setBlock(HERE, new BaseBlock(AIR)));
        assertEquals(AIR, typeHere());
    }

    @Test
    public void anotherBlockIsNotPlaced() throws Exception {
        assertFalse(extent.setBlock(HERE, new BaseBlock(DIAMOND_BLOCK)));
        assertFalse(extent.setBlock(HERE, new BaseBlock(TALL_GRASS)));
        assertFalse("a block without a name", extent.setBlock(HERE, new BaseBlock(3000)));
        assertEquals(AIR, typeHere());
    }

    @Test
    public void anotherBlockIsNotReplacedOrRemoved() throws Exception {
        world.put(HERE.toBlockVector(), new BaseBlock(DIAMOND_BLOCK));

        assertFalse(extent.setBlock(HERE, new BaseBlock(STONE_BRICK)));
        assertFalse(extent.setBlock(HERE, new BaseBlock(AIR)));
        assertEquals(DIAMOND_BLOCK, typeHere());
    }

    @Test
    public void aClearableBlockIsReplacedAndRemoved() throws Exception {
        world.put(HERE.toBlockVector(), new BaseBlock(TALL_GRASS));
        assertTrue(extent.setBlock(HERE, new BaseBlock(STONE_BRICK)));

        world.put(HERE.toBlockVector(), new BaseBlock(TALL_GRASS));
        assertTrue(extent.setBlock(HERE, new BaseBlock(AIR)));
    }

    @Test
    public void aBuildingBlockWithATileEntityIsNeitherPlacedNorReplaced() throws Exception {
        assertTrue("a bare one is placed", extent.setBlock(HERE, new BaseBlock(FRAME)));
        assertTrue(extent.setBlock(HERE, new BaseBlock(AIR)));

        assertFalse(extent.setBlock(HERE, new BaseBlock(FRAME, 0, data())));
        assertEquals(AIR, typeHere());

        world.put(HERE.toBlockVector(), new BaseBlock(FRAME, 0, data()));
        assertFalse(extent.setBlock(HERE, new BaseBlock(STONE_BRICK)));
        assertFalse(extent.setBlock(HERE, new BaseBlock(AIR)));
        assertEquals(FRAME, typeHere());
    }

    @Test
    public void undoDoesNotBringBackABlockThatWasMined() throws Exception {
        // The edit over a machine changes nothing, the player mines the machine, then undoes the edit
        world.put(HERE.toBlockVector(), new BaseBlock(MACHINE, 0, data()));
        BaseBlock before = ground.getBlock(HERE);
        assertFalse(extent.setBlock(HERE, new BaseBlock(STONE_BRICK)));
        world.remove(HERE.toBlockVector());

        assertFalse(extent.setBlock(HERE, before));
        assertEquals(AIR, typeHere());
    }

    private static CompoundTag shapeOf(String base) {
        return CompoundTagBuilder.create()
            .putString("id", "gcewing.shape")
            .putInt("Shape", 0)
            .putString("BaseName", base)
            .putInt("BaseData", 0)
            .build();
    }

    @Test
    public void aShapeOfABuildingBlockIsCopiedAndRemoved() throws Exception {
        assertTrue(extent.setBlock(HERE, new BaseBlock(SHAPE, 0, shapeOf("minecraft:stonebrick"))));
        assertEquals(SHAPE, typeHere());
        assertTrue(extent.setBlock(HERE, new BaseBlock(STONE_BRICK)));
        assertEquals(STONE_BRICK, typeHere());
    }

    @Test
    public void aShapeOfAnotherBlockIsLeftAlone() throws Exception {
        assertFalse(extent.setBlock(HERE, new BaseBlock(SHAPE, 0, shapeOf("minecraft:diamond_block"))));
        assertFalse(extent.setBlock(HERE, new BaseBlock(SHAPE)));
        assertEquals(AIR, typeHere());

        world.put(HERE.toBlockVector(), new BaseBlock(SHAPE, 0, shapeOf("minecraft:diamond_block")));
        assertFalse(extent.setBlock(HERE, new BaseBlock(AIR)));
        assertFalse(extent.setBlock(HERE, new BaseBlock(STONE_BRICK)));
        assertEquals(SHAPE, typeHere());
    }

    @Test
    public void entitiesAreNotCreated() {
        assertNull(extent.createEntity(null, null));
    }

    @Test
    public void onlyPlayersWithoutThePermissionAreKeptToTheList() {
        LocalConfiguration config = mock(LocalConfiguration.class);
        config.buildBlocks = new HashSet<String>();
        Actor builder = mock(Actor.class);
        Actor operator = mock(Actor.class);
        when(operator.hasPermission("worldedit.anyblock")).thenReturn(true);

        assertFalse("an empty list restricts nobody", BuildBlocksExtent.appliesTo(builder, config));

        config.buildBlocks = buildBlocks;
        assertTrue(BuildBlocksExtent.appliesTo(builder, config));
        assertFalse(BuildBlocksExtent.appliesTo(operator, config));
        assertFalse("an edit nobody asked for", BuildBlocksExtent.appliesTo(null, config));
    }
}
