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

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.factory.PatternFactory;
import com.sk89q.worldedit.extension.factory.parser.pattern.NoisePatternParser;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.pattern.NoisePattern;
import com.sk89q.worldedit.function.pattern.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BracketParsersTest {

    private final WorldEdit worldEdit = mock(WorldEdit.class);
    private final PatternFactory patternFactory = mock(PatternFactory.class);
    private final ParserContext context = new ParserContext();

    BracketParsersTest() throws Exception {
        when(worldEdit.getPatternFactory()).thenReturn(patternFactory);
        when(patternFactory.parseFromInput(anyString(), any())).thenAnswer(ignored -> mock(Pattern.class));
    }

    @Test
    void parsersIgnoreOtherInput() throws Exception {
        for (String input : new String[] { "stone", "oak_log[axis=y]", "#clipboard", "stone,dirt" }) {
            assertNull(new NoisePatternParser(worldEdit).parseFromInput(input, context), input);
        }
    }

    @Test
    void parsesNoisePatternWithNestedBrackets() throws Exception {
        Pattern pattern = new NoisePatternParser(worldEdit)
            .parseFromInput("#noise[8][stone,oak_stairs[facing=north,half=top],andesite][42]", context);
        assertInstanceOf(NoisePattern.class, pattern);
        verify(patternFactory).parseFromInput("stone", context);
        verify(patternFactory).parseFromInput("oak_stairs[facing=north,half=top]", context);
        verify(patternFactory).parseFromInput("andesite", context);
    }

    @Test
    void rejectsBadNoisePatterns() {
        for (String input : new String[] { "#noise[8]", "#noise[0][stone,dirt]", "#noise[8][stone]", "#noise[x][stone,dirt]" }) {
            assertThrows(Exception.class, () -> new NoisePatternParser(worldEdit).parseFromInput(input, context), input);
        }
    }

}
