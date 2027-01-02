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

package com.sk89q.worldedit.extension.factory.parser.mask;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.factory.MaskFactory;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.mask.AbstractMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.mask.Mask2D;
import com.sk89q.worldedit.math.BlockVector3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProximityMaskParserTest {

    private static final BlockVector3 MARKER = BlockVector3.at(0, 64, 0);

    private final WorldEdit worldEdit = mock(WorldEdit.class);
    private final MaskFactory maskFactory = mock(MaskFactory.class);
    private final ProximityMaskParser parser = new ProximityMaskParser(worldEdit);
    private final ParserContext context = new ParserContext();

    ProximityMaskParserTest() throws InputParseException {
        Mask marker = new AbstractMask() {
            @Override
            public boolean test(BlockVector3 vector) {
                return vector.equals(MARKER);
            }

            @Override
            public Mask2D toMask2D() {
                return null;
            }
        };
        when(worldEdit.getMaskFactory()).thenReturn(maskFactory);
        when(maskFactory.parseFromInput("marker", context)).thenReturn(marker);
        when(maskFactory.parseFromInput("oak_log[axis=y]", context)).thenReturn(marker);
    }

    @Test
    void ignoresOtherInput() throws InputParseException {
        assertNull(parser.parseFromInput("stone", context));
        assertNull(parser.parseFromInput("oak_log[axis=y]", context));
        assertNull(parser.parseFromInput("#existing", context));
    }

    @Test
    void aboveMatchesOnlyBlocksAboveWithinDistance() throws InputParseException {
        Mask mask = parser.parseFromInput("#above[marker][3]", context);
        assertTrue(mask.test(MARKER.add(0, 1, 0)));
        assertTrue(mask.test(MARKER.add(0, 3, 0)));
        assertFalse(mask.test(MARKER.add(0, 4, 0)));
        assertFalse(mask.test(MARKER));
        assertFalse(mask.test(MARKER.add(0, -1, 0)));
        assertFalse(mask.test(MARKER.add(1, 1, 0)));
    }

    @Test
    void belowMatchesOnlyBlocksBelowWithinDistance() throws InputParseException {
        Mask mask = parser.parseFromInput("#below[marker][2]", context);
        assertTrue(mask.test(MARKER.add(0, -2, 0)));
        assertFalse(mask.test(MARKER.add(0, -3, 0)));
        assertFalse(mask.test(MARKER.add(0, 1, 0)));
    }

    @Test
    void proxMatchesBothWaysOnTheYAxis() throws InputParseException {
        Mask mask = parser.parseFromInput("#prox[marker][2]", context);
        assertTrue(mask.test(MARKER));
        assertTrue(mask.test(MARKER.add(0, 2, 0)));
        assertTrue(mask.test(MARKER.add(0, -2, 0)));
        assertFalse(mask.test(MARKER.add(0, 3, 0)));
        assertFalse(mask.test(MARKER.add(1, 0, 0)));
    }

    @Test
    void prox3dMatchesWithinASphere() throws InputParseException {
        Mask mask = parser.parseFromInput("#PROX3D[marker][3]", context);
        assertTrue(mask.test(MARKER.add(3, 0, 0)));
        assertTrue(mask.test(MARKER.add(2, 2, 1)));
        assertFalse(mask.test(MARKER.add(2, 2, 2)));
        assertFalse(mask.test(MARKER.add(0, 0, 4)));
    }

    @Test
    void submaskMayContainBrackets() throws InputParseException {
        Mask mask = parser.parseFromInput("#above[oak_log[axis=y]][1]", context);
        assertTrue(mask.test(MARKER.add(0, 1, 0)));
    }

    @Test
    void heightMaskMatchesAnInclusiveRange() throws InputParseException {
        Mask mask = parser.parseFromInput("#y[50][45]", context);
        assertTrue(mask.test(BlockVector3.at(7, 45, 7)));
        assertTrue(mask.test(BlockVector3.at(7, 50, 7)));
        assertFalse(mask.test(BlockVector3.at(7, 44, 7)));
        assertFalse(mask.test(BlockVector3.at(7, 51, 7)));
    }

    @Test
    void rejectsBadArguments() {
        // Building the error message needs translations that the test platform lacks,
        // so only check that the input is refused.
        for (String input : new String[] {
            "#above[marker]", "#above[marker][x]", "#above[marker][0]",
            "#prox3d[marker][17]", "#above[marker][3", "#above[marker]x[3]",
        }) {
            assertThrows(Exception.class, () -> parser.parseFromInput(input, context), input);
        }
    }
}
