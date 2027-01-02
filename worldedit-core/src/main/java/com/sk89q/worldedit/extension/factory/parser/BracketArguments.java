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

package com.sk89q.worldedit.extension.factory.parser;

import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.TranslatableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads input of the form {@code name[first][second]}.
 */
public final class BracketArguments {

    private BracketArguments() {
    }

    /**
     * Get the name in front of the first bracket.
     *
     * @param input the input
     * @return the name in lower case, or null if the input has no bracket
     */
    public static String name(String input) {
        int bracket = input.indexOf('[');
        return bracket < 0 ? null : input.substring(0, bracket).toLowerCase(Locale.ROOT);
    }

    /**
     * Split the bracketed arguments of the input, keeping nested brackets intact.
     *
     * @param input input that contains a bracket
     * @return the text inside each top-level pair of brackets
     * @throws InputParseException if the brackets are unbalanced or text follows a bracket
     */
    public static List<String> split(String input) throws InputParseException {
        List<String> arguments = new ArrayList<>();
        int depth = 0;
        int argumentStart = -1;
        for (int i = input.indexOf('['); i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '[') {
                if (depth++ == 0) {
                    argumentStart = i + 1;
                }
            } else if (c == ']') {
                if (--depth == 0) {
                    arguments.add(input.substring(argumentStart, i));
                } else if (depth < 0) {
                    break;
                }
            } else if (depth == 0) {
                depth = -1;
                break;
            }
        }
        if (depth != 0) {
            throw new InputParseException(TranslatableComponent.of(
                "worldedit.error.parser.hanging-lbracket", TextComponent.of(input)));
        }
        return arguments;
    }

    /**
     * Create the error for input whose arguments are wrong.
     *
     * @param name the name of the mask or pattern
     * @param usage how it should be written
     * @return the error
     */
    public static InputParseException usageError(String name, String usage) {
        return new InputParseException(TranslatableComponent.of(
            "worldedit.error.parser.bracket-usage", TextComponent.of(name), TextComponent.of(usage)));
    }

    /**
     * Parse a number argument.
     *
     * @param text the argument
     * @return the number
     * @throws InputParseException if the argument is not a number
     */
    public static double number(String text) throws InputParseException {
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException ignored) {
            throw new InputParseException(TranslatableComponent.of(
                "worldedit.error.parser.bracket-number", TextComponent.of(text)));
        }
    }
}
