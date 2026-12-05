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

package com.sk89q.worldedit.forge;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

import com.sk89q.worldedit.forge.gui.GuiPattern;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent.ClientCustomPacketEvent;

/**
 * Opens the block menu when the server asks for it.
 */
public class PatternMenuClient {

    private static final int MAX_BYTES = 1 << 20;

    @SubscribeEvent
    public void onOpen(ClientCustomPacketEvent event) {
        String[] lines = PatternMenu.text(event.packet, MAX_BYTES)
            .split("\n", -1);
        if (lines.length < 4) {
            return;
        }
        final int request;
        try {
            request = Integer.parseInt(lines[0]);
        } catch (NumberFormatException e) {
            return;
        }
        final String command = lines[1];
        final String saved = lines[2];
        final List<String> names = new ArrayList<String>();
        for (int i = 3; i < lines.length; i++) {
            if (!lines[i].isEmpty()) {
                names.add(lines[i]);
            }
        }

        // Packets arrive on a network thread
        final Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(new Runnable() {

            @Override
            public void run() {
                if (mc.thePlayer != null) {
                    mc.displayGuiScreen(new GuiPattern(request, command, saved, names));
                }
            }
        });
    }
}
