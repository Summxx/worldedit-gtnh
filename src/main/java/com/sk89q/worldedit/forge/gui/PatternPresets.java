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

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * The named block mixes a player keeps in the block menu. One per line of a text file, with the blocks by registry
 * name so a preset stays right on another world.
 */
final class PatternPresets {

    static final int MAX_NAME = 24;

    static final class Item {

        final int weight;
        final String name;
        final int data;

        Item(int weight, String name, int data) {
            this.weight = weight;
            this.name = name;
            this.data = data;
        }
    }

    static final class Preset {

        String name;
        List<Item> items;

        Preset(String name, List<Item> items) {
            this.name = name;
            this.items = items;
        }
    }

    private PatternPresets() {}

    /** A name as it can be shown and stored: on one line, without colour codes, not too long. */
    static String cleanName(String name) {
        StringBuilder clean = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (c >= ' ' && c != '§' && c != 127) {
                clean.append(c);
            }
        }
        String trimmed = clean.toString()
            .trim();
        return trimmed.length() > MAX_NAME ? trimmed.substring(0, MAX_NAME)
            .trim() : trimmed;
    }

    static List<Preset> read(File file) {
        List<Preset> presets = new ArrayList<Preset>();
        if (!file.isFile()) {
            return presets;
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return presets;
        }
        for (String line : lines) {
            // The name, a tab, the blocks. Without a tab the preset has no name yet.
            int tab = line.indexOf('\t');
            List<Item> items = parse(
                line.substring(tab + 1)
                    .trim());
            if (!items.isEmpty()) {
                presets.add(new Preset(tab < 0 ? "" : cleanName(line.substring(0, tab)), items));
            }
        }
        return presets;
    }

    /** The blocks are like {@code 50%minecraft:stonebrick:0,10%minecraft:stonebrick:2}. A mistake drops the line. */
    private static List<Item> parse(String blocks) {
        List<Item> items = new ArrayList<Item>();
        if (blocks.isEmpty()) {
            return items;
        }
        for (String part : blocks.split(",")) {
            int percent = part.indexOf('%');
            int colon = part.lastIndexOf(':');
            if (percent < 1 || colon < percent + 2) {
                return new ArrayList<Item>();
            }
            try {
                int weight = Integer.parseInt(part.substring(0, percent));
                int data = Integer.parseInt(part.substring(colon + 1));
                items.add(new Item(Math.max(1, weight), part.substring(percent + 1, colon), Math.max(0, data)));
            } catch (NumberFormatException e) {
                return new ArrayList<Item>();
            }
        }
        return items;
    }

    static void write(File file, List<Preset> presets) throws IOException {
        List<String> lines = new ArrayList<String>();
        for (Preset preset : presets) {
            StringBuilder line = new StringBuilder(cleanName(preset.name)).append('\t');
            for (int i = 0; i < preset.items.size(); i++) {
                Item item = preset.items.get(i);
                if (i > 0) {
                    line.append(',');
                }
                line.append(item.weight)
                    .append('%')
                    .append(item.name)
                    .append(':')
                    .append(item.data);
            }
            lines.add(line.toString());
        }
        File folder = file.getParentFile();
        if (folder != null) {
            folder.mkdirs();
        }
        Files.write(file.toPath(), lines, StandardCharsets.UTF_8);
    }
}
