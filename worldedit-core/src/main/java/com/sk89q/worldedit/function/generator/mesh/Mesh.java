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

package com.sk89q.worldedit.function.generator.mesh;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.floats.FloatArrayList;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/**
 * The triangles of a 3D model, each with the material it is painted with.
 */
public final class Mesh {

    /**
     * The most triangles a model may have.
     */
    public static final int MAX_TRIANGLES = 2_000_000;

    /**
     * Gives the colour at a texture position.
     */
    @FunctionalInterface
    public interface Material {

        /**
         * The colour at a texture position.
         *
         * @param u across, 0 to 1 from left to right (repeating)
         * @param v up, 0 to 1 from bottom to top (repeating)
         * @return the colour as {@code 0xRRGGBB}, or -1 for none
         */
        int colour(double u, double v);
    }

    private final boolean upIsZ;
    private final DoubleArrayList corners = new DoubleArrayList();
    private final FloatArrayList texturePositions = new FloatArrayList();
    private final List<Material> materials = new ArrayList<>();

    /**
     * Create an empty mesh.
     *
     * @param upIsZ whether the file format usually has z pointing up, instead of y
     */
    Mesh(boolean upIsZ) {
        this.upIsZ = upIsZ;
    }

    /**
     * Add a triangle.
     *
     * @param points nine numbers: x, y, z of each corner
     * @param uvs six numbers: u, v of each corner
     * @param material the material, or null if it has no colour
     */
    void add(double[] points, float[] uvs, @Nullable Material material) {
        if (materials.size() >= MAX_TRIANGLES) {
            throw new IllegalArgumentException("That model is too detailed: at most " + MAX_TRIANGLES + " triangles");
        }
        for (double value : points) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("The model has a corner that is not a number");
            }
        }
        corners.addElements(corners.size(), points);
        texturePositions.addElements(texturePositions.size(), uvs);
        materials.add(material);
    }

    /**
     * Whether the file format usually has z pointing up, instead of y.
     *
     * @return true for z
     */
    public boolean isUpZ() {
        return upIsZ;
    }

    /**
     * The number of triangles.
     *
     * @return the count
     */
    public int size() {
        return materials.size();
    }

    /**
     * Whether any triangle has a material.
     *
     * @return true if so
     */
    public boolean hasColours() {
        return materials.stream().anyMatch(m -> m != null);
    }

    double corner(int triangle, int corner, int axis) {
        return corners.getDouble(triangle * 9 + corner * 3 + axis);
    }

    float texture(int triangle, int corner, int axis) {
        return texturePositions.getFloat(triangle * 6 + corner * 2 + axis);
    }

    @Nullable
    Material material(int triangle) {
        return materials.get(triangle);
    }
}
