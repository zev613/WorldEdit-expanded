/*
 * WorldEdit, a Minecraft world manipulation toolkit
 * Copyright (C) sk89q <http://www.sk89q.com>
 * Copyright (C) WorldEdit team and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.sk89q.worldedit.session.macro;

import com.google.common.collect.ImmutableList;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Keeps macros on disk: one folder per player, one text file per macro, one command per line.
 */
public final class MacroStore {

    /**
     * The folder in WorldEdit's folder that macros are kept in.
     */
    public static final String FOLDER = "macros";

    /**
     * The most commands a macro can have.
     */
    public static final int MAX_COMMANDS = 200;

    private static final String EXTENSION = ".txt";
    private static final Pattern VALID_NAME = Pattern.compile("[a-z0-9_-]{1,32}");
    // Windows can't have files with these names
    private static final Pattern RESERVED_NAME = Pattern.compile("con|prn|aux|nul|com[0-9]|lpt[0-9]");

    private final Path folder;

    /**
     * Create a store.
     *
     * @param folder the folder for all players' macros
     */
    public MacroStore(Path folder) {
        this.folder = folder;
    }

    /**
     * Turn a typed name into the name a macro is kept under.
     *
     * @param name the name
     * @return the normal form
     * @throws IllegalArgumentException if it can't be used as a name
     */
    public static String normalize(String name) {
        String result = name.toLowerCase(Locale.ROOT);
        if (!VALID_NAME.matcher(result).matches() || RESERVED_NAME.matcher(result).matches()) {
            throw new IllegalArgumentException("'" + name + "' can't be used as a macro name. Use letters, digits, _ and "
                + "-, up to 32 characters.");
        }
        return result;
    }

    private Path file(UUID player, String name) {
        return folder.resolve(player.toString()).resolve(normalize(name) + EXTENSION);
    }

    /**
     * Whether a macro exists.
     *
     * @param player the player
     * @param name the name
     * @return true if it exists
     */
    public boolean exists(UUID player, String name) {
        return Files.isRegularFile(file(player, name));
    }

    /**
     * Read a macro.
     *
     * @param player the player
     * @param name the name
     * @return the commands, or {@code null} if there is no such macro
     * @throws IOException if it can't be read
     */
    public List<String> load(UUID player, String name) throws IOException {
        List<String> commands = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(file(player, name), StandardCharsets.UTF_8)) {
                String command = line.trim();
                if (!command.isEmpty() && !command.startsWith("#")) {
                    commands.add(command.startsWith("/") ? command : "/" + command);
                }
            }
        } catch (NoSuchFileException ignored) {
            return null;
        }
        return commands;
    }

    /**
     * Save a macro, replacing any with the same name.
     *
     * @param player the player
     * @param name the name
     * @param commands the commands
     * @throws IOException if it can't be written
     */
    public void save(UUID player, String name, List<String> commands) throws IOException {
        Path file = file(player, name);
        Files.createDirectories(file.getParent());
        List<String> lines = new ArrayList<>();
        lines.add("# WorldEdit macro. One command per line; play it with //macro play " + normalize(name));
        lines.add("# ~1,~0,~-5 is a position relative to where you play it.");
        lines.addAll(commands);
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    /**
     * Delete a macro.
     *
     * @param player the player
     * @param name the name
     * @return true if it existed
     * @throws IOException if it can't be deleted
     */
    public boolean delete(UUID player, String name) throws IOException {
        return Files.deleteIfExists(file(player, name));
    }

    /**
     * The names of a player's macros, sorted.
     *
     * @param player the player
     * @return the names
     */
    public List<String> list(UUID player) {
        Path directory = folder.resolve(player.toString());
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(file -> file.getFileName().toString())
                .filter(name -> name.endsWith(EXTENSION))
                .map(name -> name.substring(0, name.length() - EXTENSION.length()))
                .filter(name -> VALID_NAME.matcher(name).matches())
                .sorted()
                .collect(ImmutableList.toImmutableList());
        } catch (IOException ignored) {
            return List.of();
        }
    }
}
