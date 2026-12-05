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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.server.MinecraftServer;

import com.sk89q.worldedit.LocalConfiguration;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.command.util.CommandInput;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEventChannel;
import cpw.mods.fml.common.network.FMLNetworkEvent.ServerCustomPacketEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * The server side of the block menu: a screen on the player's client, like the creative inventory, that
 * only shows the blocks the player may place and gives back a pattern with a weight for each block.
 *
 * <p>
 * A player whose client doesn't have WorldEdit never sees the menu and keeps typing patterns.
 * </p>
 */
public final class PatternMenu {

    public static final String CHANNEL = "WEPAT";

    /** What stands for the menu's answer in a command. */
    public static final String SAVED = "#pattern";

    /** Sent instead of block names when the server has no list of building blocks. */
    public static final String ANY_BLOCK = "*";

    private static final int MAX_ANSWER_BYTES = 4096;

    /** Weights and numeric blocks only, so that reading an answer never touches the world. */
    private static final Pattern ANSWER = Pattern
        .compile("([0-9]{1,3}%)?[0-9]{1,5}(:[0-9]{1,5})?" + "(,([0-9]{1,3}%)?[0-9]{1,5}(:[0-9]{1,5})?){0,63}");

    private static final Queue<Answer> ANSWERS = new ConcurrentLinkedQueue<Answer>();

    private static FMLEventChannel channel;

    private PatternMenu() {}

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(CHANNEL);
        channel.register(new Packets());
        FMLCommonHandler.instance()
            .bus()
            .register(new Ticks());
    }

    public static FMLEventChannel channel() {
        return channel;
    }

    /**
     * Put the saved pattern where a command was typed with {@code ?}.
     *
     * @param input the typed command
     * @return the command to run once the menu answers
     */
    public static String withSavedPattern(String input) {
        StringBuilder command = new StringBuilder();
        for (String word : input.trim()
            .split(" ")) {
            if (command.length() > 0) {
                command.append(' ');
            }
            command.append(word.equals("?") ? SAVED : word);
        }
        return command.toString();
    }

    /**
     * @return true if the text is what the menu sends: blocks by number with their weights, such as
     *         {@code 60%1:0,40%4}
     */
    public static boolean isAnswer(String text) {
        return ANSWER.matcher(text)
            .matches();
    }

    /**
     * Open the menu on a player's client.
     *
     * @param player  the player
     * @param session their session
     * @param command a command to run with the answer, without its first slash, or null to only save the answer
     */
    public static void open(EntityPlayerMP player, LocalSession session, @Nullable String command) {
        int request = session.askForPattern(command);
        String saved = session.getSavedPattern();

        StringBuilder text = new StringBuilder();
        text.append(request)
            .append('\n')
            .append(command == null ? "" : command)
            .append('\n')
            .append(saved != null && isAnswer(saved) ? saved : "")
            .append('\n');

        ForgePlayer actor = ForgeWorldEdit.inst.wrap(player);
        LocalConfiguration config = WorldEdit.getInstance()
            .getConfiguration();
        // The menu is for building: it lists the building blocks for everyone, other blocks are typed
        if (!config.buildBlocks.isEmpty()) {
            List<String> names = new ArrayList<String>(config.buildBlocks);
            Collections.sort(names);
            for (String name : names) {
                text.append(name)
                    .append('\n');
            }
        } else {
            text.append(ANY_BLOCK)
                .append('\n');
        }

        channel.sendTo(packet(text.toString()), player);
        actor.print("Choose the blocks in the menu. Without WorldEdit on your client, type them instead.");
    }

    public static FMLProxyPacket packet(String text) {
        return new FMLProxyPacket(Unpooled.wrappedBuffer(text.getBytes(StandardCharsets.UTF_8)), CHANNEL);
    }

    public static String text(FMLProxyPacket packet, int maxBytes) {
        ByteBuf payload = packet.payload();
        byte[] bytes = new byte[Math.min(payload.readableBytes(), maxBytes)];
        payload.getBytes(payload.readerIndex(), bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void answered(EntityPlayerMP player, String text) {
        int split = text.indexOf('\n');
        if (split < 0) {
            return;
        }
        int request;
        try {
            request = Integer.parseInt(text.substring(0, split));
        } catch (NumberFormatException e) {
            return;
        }
        String pattern = text.substring(split + 1)
            .trim();
        if (!isAnswer(pattern) || player.playerNetServerHandler == null) {
            return;
        }
        // A weight is only understood in a mix
        if (pattern.indexOf(',') < 0) {
            pattern = pattern.substring(pattern.indexOf('%') + 1);
        }

        ForgePlayer actor = ForgeWorldEdit.inst.wrap(player);
        LocalSession session = ForgeWorldEdit.inst.getSession(player);
        try {
            // Refuses the blocks this player may not place
            CommandInput.pattern(actor, pattern);
        } catch (WorldEditException e) {
            actor.printError(e.getMessage());
            return;
        } catch (RuntimeException e) {
            actor.printError(e.getMessage());
            return;
        }

        session.setSavedPattern(pattern);
        String command = session.takePatternCommand(request);
        if (command == null) {
            actor.print("Blocks saved. Use " + SAVED + " where a pattern goes, as in //set " + SAVED);
        } else {
            MinecraftServer.getServer()
                .getCommandManager()
                .executeCommand(player, "/" + command);
        }
    }

    private static final class Answer {

        final EntityPlayerMP player;
        final String text;

        Answer(EntityPlayerMP player, String text) {
            this.player = player;
            this.text = text;
        }
    }

    /** Packets arrive on a network thread, so the answers wait here for the server thread. */
    public static final class Packets {

        @SubscribeEvent
        public void onAnswer(ServerCustomPacketEvent event) {
            EntityPlayerMP player = ((NetHandlerPlayServer) event.handler).playerEntity;
            ANSWERS.add(new Answer(player, text(event.packet, MAX_ANSWER_BYTES)));
        }
    }

    public static final class Ticks {

        @SubscribeEvent
        public void onServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            Answer answer;
            while ((answer = ANSWERS.poll()) != null) {
                answered(answer.player, answer.text);
            }
        }
    }
}
