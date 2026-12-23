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

import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.factory.PatternFactory;
import com.sk89q.worldedit.extension.factory.parser.mask.SlopeMaskParser;
import com.sk89q.worldedit.extension.factory.parser.pattern.GradientPatternParser;
import com.sk89q.worldedit.extension.factory.parser.pattern.NoisePatternParser;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.function.mask.SlopeMask;
import com.sk89q.worldedit.function.pattern.GradientPattern;
import com.sk89q.worldedit.function.pattern.NoisePattern;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        when(patternFactory.parseFromInput(anyString(), any())).thenAnswer(_ -> mock(Pattern.class));
    }

    @Test
    void parsersIgnoreOtherInput() throws Exception {
        for (String input : new String[] { "stone", "oak_log[axis=y]", "#clipboard", "stone,dirt" }) {
            assertNull(new SlopeMaskParser(worldEdit).parseFromInput(input, context), input);
            assertNull(new GradientPatternParser(worldEdit).parseFromInput(input, context), input);
            assertNull(new NoisePatternParser(worldEdit).parseFromInput(input, context), input);
        }
    }

    @Test
    void parsesSlopeMask() throws Exception {
        context.setExtent(mock(Extent.class));
        assertInstanceOf(SlopeMask.class, new SlopeMaskParser(worldEdit).parseFromInput("#angle[30][90]", context));
        assertInstanceOf(SlopeMask.class, new SlopeMaskParser(worldEdit).parseFromInput("#ANGLE[0][12.5]", context));
    }

    @Test
    void rejectsBadSlopeAngles() {
        context.setExtent(mock(Extent.class));
        // Building the error message needs translations that the test platform lacks,
        // so only check that the input is refused.
        for (String input : new String[] { "#angle[30]", "#angle[50][30]", "#angle[-1][30]", "#angle[0][91]", "#angle[a][b]" }) {
            assertThrows(Exception.class, () -> new SlopeMaskParser(worldEdit).parseFromInput(input, context), input);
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

    @Test
    void gradientBlendsAcrossTheSelection() throws Exception {
        World world = mock(World.class);
        LocalSession session = mock(LocalSession.class);
        when(session.getSelection(world)).thenReturn(
            new CuboidRegion(BlockVector3.at(0, 10, 100), BlockVector3.at(5, 30, 140)));
        context.setWorld(world);
        context.setSession(session);

        GradientPattern vertical = assertInstanceOf(GradientPattern.class,
            new GradientPatternParser(worldEdit).parseFromInput("#gradient[stone,dirt]", context));
        assertEquals(0, vertical.indexAt(BlockVector3.at(3, 10, 120)));
        assertEquals(1, vertical.indexAt(BlockVector3.at(3, 30, 120)));

        GradientPattern alongZ = assertInstanceOf(GradientPattern.class,
            new GradientPatternParser(worldEdit).parseFromInput("#gradient[stone,dirt][z]", context));
        assertEquals(0, alongZ.indexAt(BlockVector3.at(3, 30, 100)));
        assertEquals(1, alongZ.indexAt(BlockVector3.at(3, 10, 140)));
    }

    @Test
    void rejectsBadGradients() {
        for (String input : new String[] { "#gradient[stone]", "#gradient[stone,dirt][w]", "#gradient[stone,dirt" }) {
            assertThrows(Exception.class, () -> new GradientPatternParser(worldEdit).parseFromInput(input, context), input);
        }
    }
}
