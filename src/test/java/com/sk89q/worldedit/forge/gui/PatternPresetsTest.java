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

package com.sk89q.worldedit.forge.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PatternPresetsTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void presetsComeBackAsTheyWereSaved() throws Exception {
        File file = new File(folder.getRoot(), "config/worldedit/menu-presets.txt");
        List<PatternPresets.Preset> saved = new ArrayList<PatternPresets.Preset>();
        saved.add(
            new PatternPresets.Preset(
                "Old wall, 2 stones",
                Arrays.asList(
                    new PatternPresets.Item(50, "minecraft:stonebrick", 0),
                    new PatternPresets.Item(10, "minecraft:stonebrick", 2))));
        saved.add(
            new PatternPresets.Preset(
                "Lave",
                Arrays.asList(new PatternPresets.Item(100, "Ztones:tile.laveBlock", 15))));

        PatternPresets.write(file, saved);
        List<PatternPresets.Preset> read = PatternPresets.read(file);

        assertEquals(2, read.size());
        assertEquals("Old wall, 2 stones", read.get(0).name);
        assertEquals(2, read.get(0).items.size());
        assertEquals(10, read.get(0).items.get(1).weight);
        assertEquals("minecraft:stonebrick", read.get(0).items.get(1).name);
        assertEquals(2, read.get(0).items.get(1).data);
        assertEquals("Lave", read.get(1).name);
        assertEquals("Ztones:tile.laveBlock", read.get(1).items.get(0).name);
        assertEquals(15, read.get(1).items.get(0).data);
    }

    @Test
    public void aMissingFileGivesNoPreset() {
        assertTrue(
            PatternPresets.read(new File(folder.getRoot(), "nothing.txt"))
                .isEmpty());
    }

    @Test
    public void aLineWithAMistakeIsLeftOut() throws Exception {
        File file = folder.newFile("menu-presets.txt");
        Files.write(
            file.toPath(),
            Arrays.asList(
                "Stone\t50%minecraft:stone:0",
                "",
                "Only a name\t",
                "No weight\tminecraft:stone:0",
                "No data\t50%minecraft:stone",
                "Bad weight\tx%minecraft:stone:0",
                "Half right\t50%minecraft:stone:0,oops",
                "50%minecraft:glass:0",
                "Out of range\t0%minecraft:dirt:-3"),
            StandardCharsets.UTF_8);

        List<PatternPresets.Preset> read = PatternPresets.read(file);

        assertEquals(3, read.size());
        assertEquals("Stone", read.get(0).name);
        // A line from before presets had names
        assertEquals("", read.get(1).name);
        assertEquals("minecraft:glass", read.get(1).items.get(0).name);
        // A weight or a data value that makes no sense is brought back in range
        assertEquals(1, read.get(2).items.get(0).weight);
        assertEquals(0, read.get(2).items.get(0).data);
    }

    @Test
    public void aNameStaysOnOneShortLine() {
        assertEquals("Wall", PatternPresets.cleanName("  Wa\tll\n "));
        assertEquals("Red", PatternPresets.cleanName("§Red"));
        assertEquals(
            PatternPresets.MAX_NAME,
            PatternPresets.cleanName("a very long name that would not fit in the menu")
                .length());
    }
}
