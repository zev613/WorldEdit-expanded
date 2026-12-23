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

package com.sk89q.worldedit.function.mask;

import com.sk89q.worldedit.math.BlockVector3;
import org.junit.jupiter.api.Test;

import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlopeMaskTest {

    /** Ground that is solid up to and including the height given for each column. */
    private static Mask terrain(IntBinaryOperator height) {
        return new AbstractMask() {
            @Override
            public boolean test(BlockVector3 vector) {
                return vector.y() <= height.applyAsInt(vector.x(), vector.z());
            }

            @Override
            public Mask2D toMask2D() {
                return null;
            }
        };
    }

    @Test
    void flatGroundHasNoSlope() {
        SlopeMask mask = new SlopeMask(terrain((_, _) -> 64), 0, 10);
        assertEquals(0, mask.getAngle(BlockVector3.at(5, 64, 5)), 1e-9);
        assertTrue(mask.test(BlockVector3.at(5, 64, 5)));
    }

    @Test
    void oneInOneSlopeIsFortyFiveDegrees() {
        Mask ground = terrain((x, _) -> 64 + x);
        BlockVector3 surface = BlockVector3.at(3, 67, 0);
        assertEquals(45, new SlopeMask(ground, 0, 90).getAngle(surface), 1e-9);
        assertTrue(new SlopeMask(ground, 40, 50).test(surface));
        assertFalse(new SlopeMask(ground, 0, 30).test(surface));
        assertFalse(new SlopeMask(ground, 60, 90).test(surface));
    }

    @Test
    void slopeIsMeasuredInBothDirections() {
        Mask ground = terrain((x, z) -> 64 + x + z);
        double expected = Math.toDegrees(Math.atan(Math.sqrt(2)));
        assertEquals(expected, new SlopeMask(ground, 0, 90).getAngle(BlockVector3.at(2, 68, 2)), 1e-9);
    }

    @Test
    void cliffsAreSteep() {
        Mask ground = terrain((x, _) -> x < 0 ? 64 : 84);
        assertTrue(new SlopeMask(ground, 60, 90).test(BlockVector3.at(0, 70, 0)));
        assertTrue(new SlopeMask(ground, 0, 10).test(BlockVector3.at(10, 84, 0)));
    }

    @Test
    void buriedBlocksUseTheSlopeAboveThem() {
        Mask ground = terrain((x, _) -> 64 + x);
        assertEquals(45, new SlopeMask(ground, 0, 90).getAngle(BlockVector3.at(3, 64, 0)), 1e-9);
    }

    @Test
    void airNeverMatches() {
        SlopeMask mask = new SlopeMask(terrain((_, _) -> 64), 0, 90);
        assertFalse(mask.test(BlockVector3.at(5, 65, 5)));
    }
}
