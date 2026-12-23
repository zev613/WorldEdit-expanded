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

package com.sk89q.worldedit.util;

import com.sk89q.worldedit.function.mask.AbstractMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.mask.Mask2D;
import com.sk89q.worldedit.math.BlockVector3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SurfaceFinderTest {

    private static final Mask GROUND = new AbstractMask() {
        @Override
        public boolean test(BlockVector3 vector) {
            return vector.y() <= 64;
        }

        @Override
        public Mask2D toMask2D() {
            return null;
        }
    };

    @Test
    void searchesDownFromAir() {
        assertEquals(64, SurfaceFinder.find(GROUND, 0, 70, 0, 10));
    }

    @Test
    void searchesUpFromInsideTheGround() {
        assertEquals(64, SurfaceFinder.find(GROUND, 0, 60, 0, 10));
    }

    @Test
    void staysPutOnTheSurface() {
        assertEquals(64, SurfaceFinder.find(GROUND, 0, 64, 0, 10));
    }

    @Test
    void givesUpAfterTheRange() {
        assertEquals(90, SurfaceFinder.find(GROUND, 0, 100, 0, 10));
        assertEquals(30, SurfaceFinder.find(GROUND, 0, 20, 0, 10));
    }
}
