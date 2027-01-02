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

package com.sk89q.worldedit.function.generator.shape;

import com.sk89q.worldedit.math.Vector3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormulaShapesTest {

    private static final ShapeLibrary LIBRARY = new ShapeLibrary(null);

    private static VoxelGrid build(String name, Vector3 radii, String... settings) {
        NamedShape shape = LIBRARY.find(name).orElseThrow();
        return ShapeGenerator.voxelize(shape, ShapeParameters.parse(shape.getParameters(), List.of(settings)),
            radii, ShapeOrientation.NONE, false, ShapeRasterizer.DEFAULT_MAX_VOLUME);
    }

    @Test
    void everyFormulaShapeIsInTheLibrary() {
        List<NamedShape> formulas = FormulaShapes.create();
        assertEquals(20, formulas.size());
        for (NamedShape formula : formulas) {
            assertEquals(formula.getName(), LIBRARY.find(formula.getName()).orElseThrow().getName());
            assertEquals(FormulaShapes.FORMULAS, formula.getCategory());
            for (String alias : formula.getAliases()) {
                assertEquals(formula.getName(), LIBRARY.find(alias).orElseThrow().getName(), alias);
            }
        }
    }

    @Test
    void formulaNamesDoNotHideBuiltinShapes() {
        for (NamedShape builtin : BuiltinShapes.create()) {
            assertEquals(BuiltinShapes.class, LIBRARY.find(builtin.getName()).orElseThrow().getClass().getEnclosingClass());
            for (String alias : builtin.getAliases()) {
                assertEquals(builtin.getName(), LIBRARY.find(alias).orElseThrow().getName(), alias);
            }
        }
    }

    @Test
    void goldenRatioIsOneBlockHighByDefault() {
        VoxelGrid grid = build("golden_ratio", Vector3.at(44, 4, 27));
        assertTrue(grid.count() > 100, "only " + grid.count() + " blocks");
        for (int x = -44; x <= 44; x++) {
            for (int z = -27; z <= 27; z++) {
                for (int y = -3; y <= 4; y++) {
                    assertFalse(grid.get(x, y, z), "block above the bottom layer at " + x + "," + y + "," + z);
                }
            }
        }
    }

    @Test
    void goldenRatioStartsWithAQuarterCircleInTheBigSquare() {
        VoxelGrid grid = build("golden_ratio", Vector3.at(44, 1, 27));
        int y = -1;
        // The biggest arc has its centre on the low-z edge, 55/89 of the way along x, and a radius of 55/89
        // of the width: it starts at the low corner and touches the high-z edge next to its centre.
        assertTrue(grid.get(-44, y, -27) || grid.get(-44, y, -26) || grid.get(-43, y, -27));
        int centreX = -44 + 55;
        assertTrue(grid.get(centreX, y, 27) || grid.get(centreX - 1, y, 27) || grid.get(centreX, y, 26));
        // The corner of the big square away from the arc stays empty.
        assertFalse(grid.get(-44, y, 27));
        assertFalse(grid.get(-40, y, 23));
    }

    @Test
    void goldenRatioHeightAndThicknessAddBlocks() {
        int thin = build("golden_ratio", Vector3.at(44, 4, 27)).count();
        assertTrue(build("golden_ratio", Vector3.at(44, 4, 27), "height=3").count() > thin * 2);
        assertTrue(build("golden_ratio", Vector3.at(44, 4, 27), "thickness=3").count() > thin * 2);
    }

    @Test
    void treeIsASolidTrunkWiderAtTheBottom() {
        VoxelGrid grid = build("tree", Vector3.at(12, 20, 12));
        assertTrue(grid.get(0, 0, 0));
        assertTrue(grid.get(0, 18, 0));
        assertFalse(grid.get(11, 10, 11));
        int bottom = 0;
        int top = 0;
        for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                bottom += grid.get(x, -19, z) ? 1 : 0;
                top += grid.get(x, 15, z) ? 1 : 0;
            }
        }
        assertTrue(bottom > top, bottom + " at the bottom, " + top + " near the top");
    }
}
