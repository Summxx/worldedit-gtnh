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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.sk89q.worldedit.forge.PatternMenu;

/**
 * The block menu: the blocks the player may place, a search box, the chosen blocks with their weights, and the
 * named presets the player saved.
 */
public class GuiPattern extends GuiScreen {

    private static final int CELL = 18;
    private static final int LIST_WIDTH = 150;
    private static final int MAX_PICKS = 16;
    private static final int DEFAULT_WEIGHT = 50;
    private static final int MAX_WEIGHT = 100;
    private static final int MAX_PRESETS = 60;
    private static final int PRESET_ROWS = 2;
    private static final int PRESET_WIDTH = 88;

    private static final int DONE = 0;
    private static final int CLEAR = 1;
    private static final int CANCEL = 2;
    private static final int SAVE = 3;
    private static final int RENAME = 4;

    private static final class Entry {

        final ItemStack stack;
        final int id;
        final int data;
        final String name;
        final String label;
        final String search;

        Entry(ItemStack stack, int id, int data, String name, String label) {
            this.stack = stack;
            this.id = id;
            this.data = data;
            this.name = name;
            this.label = label;
            this.search = (label + " " + name).toLowerCase(Locale.ROOT);
        }
    }

    private static final class Pick {

        final Entry entry;
        int weight;

        Pick(Entry entry, int weight) {
            this.entry = entry;
            this.weight = weight;
        }
    }

    private final int request;
    private final String command;
    private final String saved;
    private final List<String> names;

    private final List<Entry> all = new ArrayList<Entry>();
    private final List<Pick> picks = new ArrayList<Pick>();
    private final Map<String, Entry> byName = new HashMap<String, Entry>();
    private List<PatternPresets.Preset> presets = new ArrayList<PatternPresets.Preset>();
    private List<Entry> shown = all;
    private boolean loaded;
    private File presetFile;
    /** The preset the chosen blocks came from or went to, or -1. */
    private int selected = -1;
    private String notice = "";

    private GuiTextField search;
    private GuiTextField name;
    private GuiButton rename;
    private String typed = "";
    private String presetName = "";
    private int scroll;
    private int columns;
    private int rows;
    private int gridX;
    private int gridY;
    private int listX;
    private int presetColumns;
    private int presetWidth;
    private int presetY;
    private int presetScroll;

    /**
     * @param request the number the answer must carry
     * @param command the command that runs with the answer, or empty when the answer is only saved
     * @param saved   the pattern chosen last time, or empty
     * @param names   the registry names of the blocks to show, or only {@code *} for every block
     */
    public GuiPattern(int request, String command, String saved, List<String> names) {
        this.request = request;
        this.command = command;
        this.saved = saved;
        this.names = names;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        if (!loaded) {
            loaded = true;
            load();
            restore();
            loadPresets();
        }

        columns = Math.max(6, Math.min(16, (width - LIST_WIDTH - 28) / CELL));
        rows = Math.max(3, (height - 100 - PRESET_ROWS * CELL) / CELL);
        gridX = (width - (columns * CELL + 8 + LIST_WIDTH)) / 2;
        gridY = 42;
        listX = gridX + columns * CELL + 8;
        presetY = gridY + rows * CELL + 6;
        presetColumns = Math.max(1, (stripWidth() - 4) / PRESET_WIDTH);
        presetWidth = (stripWidth() - 4) / presetColumns;

        search = new GuiTextField(fontRendererObj, gridX, 24, columns * CELL - 2, 12);
        search.setMaxStringLength(40);
        search.setText(typed);
        search.setCanLoseFocus(false);
        search.setFocused(true);

        name = new GuiTextField(fontRendererObj, listX, 24, LIST_WIDTH - 2, 12);
        name.setMaxStringLength(PatternPresets.MAX_NAME);
        name.setText(presetName);

        int y = height - 28;
        int x = width / 2 - 153;
        rename = new GuiButton(RENAME, x + 188, y, 60, 20, "Rename");
        buttonList.clear();
        buttonList.add(new GuiButton(DONE, x, y, 50, 20, "Done"));
        buttonList.add(new GuiButton(CLEAR, x + 54, y, 50, 20, "Clear"));
        buttonList.add(new GuiButton(SAVE, x + 108, y, 76, 20, "Save preset"));
        buttonList.add(rename);
        buttonList.add(new GuiButton(CANCEL, x + 252, y, 54, 20, "Cancel"));
        filter();
        presetScroll = Math.max(0, Math.min(presetScroll, lastPresetScroll()));
    }

    private void load() {
        List<Block> blocks = new ArrayList<Block>();
        if (names.size() == 1 && names.get(0)
            .equals(PatternMenu.ANY_BLOCK)) {
            for (Object block : Block.blockRegistry) {
                blocks.add((Block) block);
            }
        } else {
            for (String name : names) {
                Block block = Block.getBlockFromName(name);
                if (block != null) {
                    blocks.add(block);
                }
            }
        }
        Collections.sort(blocks, new Comparator<Block>() {

            @Override
            public int compare(Block a, Block b) {
                return Block.getIdFromBlock(a) - Block.getIdFromBlock(b);
            }
        });

        Set<Long> seen = new HashSet<Long>();
        for (Block block : blocks) {
            int id = Block.getIdFromBlock(block);
            Item item = Item.getItemFromBlock(block);
            if (id <= 0 || item == null) {
                continue;
            }
            List<ItemStack> stacks = new ArrayList<ItemStack>();
            try {
                item.getSubItems(item, null, stacks);
            } catch (Throwable e) {
                stacks.clear();
            }
            if (stacks.isEmpty()) {
                stacks.add(new ItemStack(item, 1, 0));
            }
            String name = String.valueOf(Block.blockRegistry.getNameForObject(block));
            for (ItemStack stack : stacks) {
                if (stack == null || stack.getItem() != item) {
                    continue;
                }
                int data;
                String label;
                try {
                    data = item.getMetadata(stack.getItemDamage());
                    label = stack.getDisplayName();
                } catch (Throwable e) {
                    continue;
                }
                if (data < 0 || !seen.add(((long) id << 32) | data)) {
                    continue;
                }
                Entry entry = new Entry(stack, id, data, name, label);
                all.add(entry);
                byName.put(name + ":" + data, entry);
            }
        }
    }

    private void loadPresets() {
        presetFile = new File(new File(mc.mcDataDir, "config/worldedit"), "menu-presets.txt");
        presets = PatternPresets.read(presetFile);
        while (presets.size() > MAX_PRESETS) {
            presets.remove(presets.size() - 1);
        }
        for (PatternPresets.Preset preset : presets) {
            if (preset.name.isEmpty()) {
                preset.name = freeName();
            }
        }
    }

    private String freeName() {
        int number = 1;
        while (findPreset("Preset " + number) >= 0) {
            number++;
        }
        return "Preset " + number;
    }

    private int findPreset(String wanted) {
        for (int i = 0; i < presets.size(); i++) {
            if (presets.get(i).name.equalsIgnoreCase(wanted)) {
                return i;
            }
        }
        return -1;
    }

    /** The blocks of a preset that this menu offers: one saved on another server may name others. */
    private List<Pick> picksOf(PatternPresets.Preset preset) {
        List<Pick> found = new ArrayList<Pick>();
        for (PatternPresets.Item item : preset.items) {
            Entry entry = byName.get(item.name + ":" + item.data);
            if (entry != null && found.size() < MAX_PICKS) {
                found.add(new Pick(entry, clampWeight(item.weight)));
            }
        }
        return found;
    }

    private void select(int index) {
        selected = index;
        presetName = index < 0 ? "" : presets.get(index).name;
        name.setText(presetName);
        if (index >= 0) {
            // Keep it in view
            int row = index / presetColumns;
            presetScroll = Math.max(row - PRESET_ROWS + 1, Math.min(presetScroll, row));
        }
    }

    /** Keep the chosen blocks under the typed name. A preset that already has this name is replaced. */
    private void savePreset() {
        if (picks.isEmpty()) {
            notice = "Choose blocks first.";
            return;
        }
        List<PatternPresets.Item> items = new ArrayList<PatternPresets.Item>();
        for (Pick pick : picks) {
            items.add(new PatternPresets.Item(pick.weight, pick.entry.name, pick.entry.data));
        }
        String wanted = PatternPresets.cleanName(name.getText());
        int index = wanted.isEmpty() ? -1 : findPreset(wanted);
        String done;
        if (index >= 0) {
            presets.get(index).items = items;
            done = "Preset updated.";
        } else if (presets.size() >= MAX_PRESETS) {
            notice = "No room for another preset, delete one first.";
            return;
        } else {
            presets.add(new PatternPresets.Preset(wanted.isEmpty() ? freeName() : wanted, items));
            index = presets.size() - 1;
            done = "Preset saved.";
        }
        select(index);
        if (writePresets()) {
            notice = done;
        }
    }

    private void renamePreset() {
        String wanted = PatternPresets.cleanName(name.getText());
        int other = findPreset(wanted);
        if (selected < 0) {
            notice = "Click a preset first.";
        } else if (wanted.isEmpty()) {
            notice = "Type a name first.";
        } else if (other >= 0 && other != selected) {
            notice = "Another preset has this name.";
        } else {
            presets.get(selected).name = wanted;
            select(selected);
            if (writePresets()) {
                notice = "Preset renamed.";
            }
        }
    }

    private boolean writePresets() {
        try {
            PatternPresets.write(presetFile, presets);
            return true;
        } catch (IOException e) {
            notice = "Could not write the presets file.";
            return false;
        }
    }

    private void clickPreset(int index, int button) {
        if (button == 0) {
            List<Pick> found = picksOf(presets.get(index));
            int missing = presets.get(index).items.size() - found.size();
            picks.clear();
            picks.addAll(found);
            select(index);
            notice = missing == 0 ? ""
                : missing + (missing == 1 ? " block" : " blocks") + " of this preset can't be used here.";
        } else if (button == 1 && !isShiftKeyDown()) {
            notice = "Shift + right click deletes a preset.";
        } else if (button == 1) {
            presets.remove(index);
            if (selected == index) {
                select(-1);
            } else if (selected > index) {
                selected--;
            }
            presetScroll = Math.min(presetScroll, lastPresetScroll());
            if (writePresets()) {
                notice = "Preset deleted.";
            }
        }
    }

    private List<String> describe(PatternPresets.Preset preset) {
        List<String> lines = new ArrayList<String>();
        lines.add(EnumChatFormatting.YELLOW + preset.name);
        int total = 0;
        for (PatternPresets.Item item : preset.items) {
            total += item.weight;
        }
        for (PatternPresets.Item item : preset.items) {
            Entry entry = byName.get(item.name + ":" + item.data);
            String share = Math.round(item.weight * 100.0F / total) + "% ";
            lines.add(
                entry != null ? share + entry.label
                    : EnumChatFormatting.DARK_GRAY + share + item.name + ":" + item.data + " (not offered here)");
        }
        lines.add(EnumChatFormatting.GRAY + "Click: use");
        lines.add(EnumChatFormatting.GRAY + "Shift + right click: delete");
        return lines;
    }

    private int stripWidth() {
        return columns * CELL + 8 + LIST_WIDTH;
    }

    private int lastPresetScroll() {
        return Math.max(0, (presets.size() + presetColumns - 1) / presetColumns - PRESET_ROWS);
    }

    private int firstShownPreset() {
        return presetScroll * presetColumns;
    }

    private int lastShownPreset() {
        return Math.min(presets.size(), (presetScroll + PRESET_ROWS) * presetColumns);
    }

    private int presetLeft(int index) {
        return gridX + index % presetColumns * presetWidth;
    }

    private int presetTop(int index) {
        return presetY + (index / presetColumns - presetScroll) * CELL;
    }

    private boolean overPresets(int mouseX, int mouseY) {
        return mouseX >= gridX && mouseY >= presetY
            && mouseX < gridX + stripWidth()
            && mouseY < presetY + PRESET_ROWS * CELL;
    }

    private int presetAt(int mouseX, int mouseY) {
        if (!overPresets(mouseX, mouseY) || mouseX >= gridX + presetColumns * presetWidth) {
            return -1;
        }
        int index = (presetScroll + (mouseY - presetY) / CELL) * presetColumns + (mouseX - gridX) / presetWidth;
        return index < presets.size() ? index : -1;
    }

    /** Start from the blocks chosen last time. */
    private void restore() {
        if (!PatternMenu.isAnswer(saved)) {
            return;
        }
        for (String part : saved.split(",")) {
            int percent = part.indexOf('%');
            int weight = percent < 0 ? DEFAULT_WEIGHT : clampWeight(Integer.parseInt(part.substring(0, percent)));
            String[] block = part.substring(percent + 1)
                .split(":");
            int id = Integer.parseInt(block[0]);
            int data = block.length > 1 ? Integer.parseInt(block[1]) : 0;
            for (Entry entry : all) {
                if (entry.id == id && entry.data == data && picks.size() < MAX_PICKS) {
                    picks.add(new Pick(entry, weight));
                    break;
                }
            }
        }
    }

    private static int clampWeight(int weight) {
        return Math.max(1, Math.min(MAX_WEIGHT, weight));
    }

    private void filter() {
        String text = typed.trim()
            .toLowerCase(Locale.ROOT);
        if (text.isEmpty()) {
            shown = all;
        } else {
            shown = new ArrayList<Entry>();
            for (Entry entry : all) {
                if (entry.search.contains(text)) {
                    shown.add(entry);
                }
            }
        }
        scroll = Math.max(0, Math.min(scroll, lastScroll()));
    }

    private int lastScroll() {
        return Math.max(0, (shown.size() + columns - 1) / columns - rows);
    }

    private Entry entryAt(int mouseX, int mouseY) {
        if (mouseX < gridX || mouseY < gridY || mouseX >= gridX + columns * CELL || mouseY >= gridY + rows * CELL) {
            return null;
        }
        int index = (scroll + (mouseY - gridY) / CELL) * columns + (mouseX - gridX) / CELL;
        return index < shown.size() ? shown.get(index) : null;
    }

    private int pickAt(int mouseX, int mouseY) {
        if (mouseX < listX || mouseX >= listX + LIST_WIDTH || mouseY < gridY) {
            return -1;
        }
        int index = (mouseY - gridY) / CELL;
        return index < picks.size() ? index : -1;
    }

    private Pick pickOf(Entry entry) {
        for (Pick pick : picks) {
            if (pick.entry == entry) {
                return pick;
            }
        }
        return null;
    }

    private int totalWeight() {
        int total = 0;
        for (Pick pick : picks) {
            total += pick.weight;
        }
        return total;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        String title = command.isEmpty() ? "Blocks for " + PatternMenu.SAVED : "Blocks for /" + command;
        drawCenteredString(fontRendererObj, title, width / 2, 8, 0xFFFFFF);
        search.drawTextBox();
        name.drawTextBox();
        if (!name.isFocused() && name.getText()
            .isEmpty()) {
            drawString(fontRendererObj, "Preset name", listX + 4, 26, 0x707070);
        }

        int gridWidth = columns * CELL;
        int gridHeight = rows * CELL;
        drawRect(gridX - 1, gridY - 1, gridX + gridWidth + 1, gridY + gridHeight + 1, 0x90000000);
        drawRect(listX - 1, gridY - 1, listX + LIST_WIDTH + 1, gridY + gridHeight + 1, 0x90000000);
        int stripWidth = stripWidth();
        int stripHeight = PRESET_ROWS * CELL;
        drawRect(gridX - 1, presetY - 1, gridX + stripWidth + 1, presetY + stripHeight + 1, 0x90000000);

        Entry hovered = entryAt(mouseX, mouseY);
        int hoveredPick = pickAt(mouseX, mouseY);
        int hoveredPreset = presetAt(mouseX, mouseY);

        // Marks under the items
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int index = (scroll + row) * columns + column;
                if (index >= shown.size()) {
                    break;
                }
                Entry entry = shown.get(index);
                int x = gridX + column * CELL;
                int y = gridY + row * CELL;
                if (pickOf(entry) != null) {
                    drawRect(x, y, x + CELL, y + CELL, 0x8040C040);
                }
                if (entry == hovered) {
                    drawRect(x, y, x + CELL, y + CELL, 0x60FFFFFF);
                }
            }
        }
        if (hoveredPick >= 0) {
            int y = gridY + hoveredPick * CELL;
            drawRect(listX, y, listX + LIST_WIDTH, y + CELL, 0x30FFFFFF);
        }
        for (int i = firstShownPreset(); i < lastShownPreset(); i++) {
            int x = presetLeft(i);
            int y = presetTop(i);
            if (i == selected) {
                drawRect(x, y, x + presetWidth, y + CELL, 0x8040C040);
            }
            if (i == hoveredPreset) {
                drawRect(x, y, x + presetWidth, y + CELL, 0x60FFFFFF);
            }
        }
        int lastPreset = lastPresetScroll();
        if (lastPreset > 0) {
            int bar = Math.max(6, stripHeight * PRESET_ROWS / (PRESET_ROWS + lastPreset));
            int barY = presetY + (stripHeight - bar) * presetScroll / lastPreset;
            drawRect(gridX + stripWidth - 3, barY, gridX + stripWidth, barY + bar, 0xFFAAAAAA);
        }
        int last = lastScroll();
        if (last > 0) {
            int bar = Math.max(8, gridHeight * rows / (rows + last));
            int barY = gridY + (gridHeight - bar) * scroll / last;
            drawRect(gridX + gridWidth + 2, barY, gridX + gridWidth + 5, barY + bar, 0xFFAAAAAA);
        }

        // Items
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.enableGUIStandardItemLighting();
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int index = (scroll + row) * columns + column;
                if (index >= shown.size()) {
                    break;
                }
                drawItem(shown.get(index).stack, gridX + column * CELL + 1, gridY + row * CELL + 1);
            }
        }
        for (int i = 0; i < picks.size(); i++) {
            drawItem(picks.get(i).entry.stack, listX + 1, gridY + i * CELL + 1);
        }
        boolean[] usable = new boolean[presets.size()];
        for (int i = firstShownPreset(); i < lastShownPreset(); i++) {
            List<Pick> found = picksOf(presets.get(i));
            usable[i] = !found.isEmpty();
            if (usable[i]) {
                drawItem(found.get(0).entry.stack, presetLeft(i) + 1, presetTop(i) + 1);
            }
        }
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);

        // The chosen blocks: share, less, weight, more, remove
        int total = totalWeight();
        for (int i = 0; i < picks.size(); i++) {
            Pick pick = picks.get(i);
            int y = gridY + i * CELL + 5;
            int share = Math.round(pick.weight * 100.0F / total);
            drawString(fontRendererObj, share + "%", listX + 22, y, 0xFFFFFF);
            drawCenteredString(fontRendererObj, "-", listX + 68, y, 0xFFFF55);
            drawCenteredString(fontRendererObj, String.valueOf(pick.weight), listX + 88, y, 0xAAAAAA);
            drawCenteredString(fontRendererObj, "+", listX + 108, y, 0xFFFF55);
            drawCenteredString(fontRendererObj, "x", listX + 138, y, 0xFF5555);
        }
        if (picks.isEmpty()) {
            drawString(fontRendererObj, "Click blocks to add them.", listX + 4, gridY + 5, 0xAAAAAA);
            drawString(fontRendererObj, "- and + change a weight,", listX + 4, gridY + 17, 0xAAAAAA);
            drawString(fontRendererObj, "by 1 with shift.", listX + 4, gridY + 29, 0xAAAAAA);
        }

        // The presets, by name
        for (int i = firstShownPreset(); i < lastShownPreset(); i++) {
            int x = presetLeft(i);
            int y = presetTop(i) + 5;
            if (!usable[i]) {
                drawCenteredString(fontRendererObj, "?", x + CELL / 2, y, 0xAAAAAA);
            }
            String shown = fontRendererObj.trimStringToWidth(presets.get(i).name, presetWidth - 22);
            drawString(fontRendererObj, shown, x + 20, y, usable[i] ? 0xFFFFFF : 0xAAAAAA);
        }
        if (presets.isEmpty()) {
            drawString(fontRendererObj, "Save preset keeps the chosen blocks here.", gridX + 4, presetY + 5, 0xAAAAAA);
        }
        drawCenteredString(fontRendererObj, notice, width / 2, presetY + stripHeight + 3, 0xFFFF55);
        GL11.glEnable(GL11.GL_DEPTH_TEST);

        super.drawScreen(mouseX, mouseY, partialTicks);

        ItemStack tip = hovered != null ? hovered.stack : hoveredPick >= 0 ? picks.get(hoveredPick).entry.stack : null;
        if (tip != null) {
            try {
                renderToolTip(tip, mouseX, mouseY);
            } catch (Throwable e) {
                // A mod's tooltip failed, the block is still usable
            }
            RenderHelper.disableStandardItemLighting();
        } else if (hoveredPreset >= 0) {
            drawHoveringText(describe(presets.get(hoveredPreset)), mouseX, mouseY, fontRendererObj);
            RenderHelper.disableStandardItemLighting();
        }
    }

    private void drawItem(ItemStack stack, int x, int y) {
        try {
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        } catch (Throwable e) {
            // A mod's renderer failed, leave the cell empty
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        search.mouseClicked(mouseX, mouseY, button);
        // Typing goes to the search box unless the name box was clicked
        name.mouseClicked(mouseX, mouseY, button);
        search.setFocused(!name.isFocused());

        Entry entry = entryAt(mouseX, mouseY);
        if (entry != null) {
            Pick pick = pickOf(entry);
            if (button == 1) {
                picks.remove(pick);
            } else if (pick == null && picks.size() < MAX_PICKS) {
                picks.add(new Pick(entry, DEFAULT_WEIGHT));
            }
            return;
        }

        int preset = presetAt(mouseX, mouseY);
        if (preset >= 0) {
            clickPreset(preset, button);
            return;
        }

        int index = pickAt(mouseX, mouseY);
        if (index < 0) {
            return;
        }
        Pick pick = picks.get(index);
        int x = mouseX - listX;
        int step = isShiftKeyDown() ? 1 : 10;
        if (button == 1 || x >= 128) {
            picks.remove(index);
        } else if (x >= 58 && x < 78) {
            pick.weight = clampWeight(pick.weight - step);
        } else if (x >= 98 && x < 118) {
            pick.weight = clampWeight(pick.weight + step);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int mouseX = Mouse.getEventX() * width / mc.displayWidth;
        int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int direction = wheel > 0 ? 1 : -1;
        if (overPresets(mouseX, mouseY)) {
            presetScroll = Math.max(0, Math.min(lastPresetScroll(), presetScroll - direction));
            return;
        }
        int index = pickAt(mouseX, mouseY);
        if (index >= 0) {
            Pick pick = picks.get(index);
            pick.weight = clampWeight(pick.weight + direction * (isShiftKeyDown() ? 10 : 1));
        } else {
            scroll = Math.max(0, Math.min(lastScroll(), scroll - direction));
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        boolean enter = key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER;
        if (key == Keyboard.KEY_TAB) {
            name.setFocused(!name.isFocused());
            search.setFocused(!name.isFocused());
        } else if (enter && name.isFocused()) {
            // Enter in the name box names the preset in use, or saves a new one
            if (selected >= 0) {
                renamePreset();
            } else {
                savePreset();
            }
            name.setFocused(false);
            search.setFocused(true);
        } else if (enter) {
            done();
        } else if (!name.textboxKeyTyped(character, key) && !search.textboxKeyTyped(character, key)) {
            super.keyTyped(character, key);
        }
    }

    @Override
    public void updateScreen() {
        search.updateCursorCounter();
        name.updateCursorCounter();
        presetName = name.getText();
        rename.enabled = selected >= 0;
        // Text can also arrive without a key press, from an input method
        if (!search.getText()
            .equals(typed)) {
            typed = search.getText();
            scroll = 0;
            filter();
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == DONE) {
            done();
        } else if (button.id == CLEAR) {
            picks.clear();
            select(-1);
            notice = "";
        } else if (button.id == SAVE) {
            savePreset();
        } else if (button.id == RENAME) {
            renamePreset();
        } else if (button.id == CANCEL) {
            mc.displayGuiScreen(null);
        }
    }

    private void done() {
        if (!picks.isEmpty()) {
            StringBuilder pattern = new StringBuilder();
            for (Pick pick : picks) {
                if (pattern.length() > 0) {
                    pattern.append(',');
                }
                pattern.append(pick.weight)
                    .append('%')
                    .append(pick.entry.id)
                    .append(':')
                    .append(pick.entry.data);
            }
            PatternMenu.channel()
                .sendToServer(PatternMenu.packet(request + "\n" + pattern));
        }
        mc.displayGuiScreen(null);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
