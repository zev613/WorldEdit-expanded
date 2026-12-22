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

package com.sk89q.worldedit.command.util;

import com.sk89q.worldedit.BaseWorldEditTest;
import com.sk89q.worldedit.internal.expression.Expression;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ShapePresetTest extends BaseWorldEditTest {

    private static final int SIZE = 48;

    @ParameterizedTest
    @EnumSource(ShapePreset.class)
    void generatesPartOfSelection(ShapePreset preset) throws Exception {
        Expression expression = Expression.compile(preset.getExpression(), "x", "y", "z", "type", "data");

        int filled = 0;
        for (int i = 0; i < SIZE; i++) {
            for (int j = 0; j < SIZE; j++) {
                for (int k = 0; k < SIZE; k++) {
                    double x = normalize(i);
                    double y = normalize(j);
                    double z = normalize(k);
                    if (expression.evaluate(new double[] { x, y, z, 1, 0 }, 10_000) > 0) {
                        filled++;
                    }
                }
            }
        }

        int total = SIZE * SIZE * SIZE;
        assertTrue(filled > 0, preset + " generated nothing");
        assertTrue(filled < total, preset + " filled the entire selection");
    }

    private static double normalize(int index) {
        return (index + 0.5) / SIZE * 2 - 1;
    }
}
