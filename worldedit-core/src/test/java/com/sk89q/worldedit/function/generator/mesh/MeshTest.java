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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeshTest {

    private static final String CUBE =
        """
        # a cube
        v 0 0 0
        v 1 0 0
        v 1 1 0
        v 0 1 0
        v 0 0 1
        v 1 0 1
        v 1 1 1
        v 0 1 1
        f 1 2 3 4
        f 5 6 7 8
        f 1 2 6 5
        f 4 3 7 8
        f -8 -5 -1 -4
        f 2 3 7 6
        """;

    @TempDir
    private Path folder;

    private Mesh obj(String text) throws IOException {
        Path file = folder.resolve("model.obj");
        Files.writeString(file, text);
        return MeshReader.read(file, folder);
    }

    private static Map<String, Integer> blocks(MeshVoxelizer model) {
        Map<String, Integer> blocks = new HashMap<>();
        model.forEach((x, y, z, rgb) -> blocks.put(x + "," + y + "," + z, rgb));
        return blocks;
    }

    @Test
    void cubeIsHollowOrSolid() throws IOException {
        Mesh cube = obj(CUBE);
        assertEquals(12, cube.size());
        MeshVoxelizer hollow = MeshVoxelizer.voxelize(cube, 10, false, 0, false);
        assertEquals(10, hollow.getSizeX());
        assertEquals(10, hollow.getSizeY());
        assertEquals(10, hollow.getSizeZ());
        assertEquals(1000 - 512, hollow.count());
        assertEquals(1000, MeshVoxelizer.voxelize(cube, 10, false, 0, true).count());
    }

    @Test
    void turnedCubesDontLeak() throws IOException {
        Mesh cube = obj(CUBE);
        for (int degrees = 5; degrees < 90; degrees += 7) {
            for (int size : new int[] {7, 20, 41}) {
                int hollow = MeshVoxelizer.voxelize(cube, size, false, degrees, false).count();
                MeshVoxelizer solid = MeshVoxelizer.voxelize(cube, size, false, degrees, true);
                // the footprint is a turned square; a leak would leave it almost as empty as the hollow one
                double side = size / (Math.cos(Math.toRadians(degrees)) + Math.sin(Math.toRadians(degrees)));
                assertTrue(solid.count() >= side * side * side * 0.95, degrees + " degrees, size " + size);
                assertTrue(solid.count() > hollow);
            }
        }
    }

    @Test
    void frontTurnsClockwise() throws IOException {
        // a wall along x with a post at its front (+z) side
        Mesh mesh = obj("v 0 0 0\nv 0 0 10\nv 0 1 10\nv 0 10 0\nf 1 2 3\nf 1 3 4\n");
        // the tall end is at the back: north, then turned by 90 degrees east
        assertTrue(blocks(MeshVoxelizer.voxelize(mesh, 11, false, 0, false)).containsKey("0,10,-5"));
        assertTrue(blocks(MeshVoxelizer.voxelize(mesh, 11, false, 90, false)).containsKey("5,10,0"));
    }

    @Test
    void coloursComeFromMaterialsAndTextures() throws IOException {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0x0000FF);
        image.setRGB(1, 0, 0x0000FF);
        image.setRGB(0, 1, 0x00FF00);
        image.setRGB(1, 1, 0x00FF00);
        ImageIO.write(image, "png", folder.resolve("skin.png").toFile());
        Files.writeString(folder.resolve("m.mtl"),
            """
            newmtl red
            Kd 1 0 0
            newmtl skin
            Kd 1 1 1
            map_Kd C:\\Users\\me\\skin.png
            """);
        Mesh mesh = obj(
            """
            mtllib m.mtl
            v 0 0 0
            v 4 0 0
            v 4 4 0
            v 0 4 0
            vt 0 0
            vt 1 0
            vt 1 1
            vt 0 1
            usemtl skin
            f 1/1 2/2 3/3 4/4
            v 0 0 8
            v 4 0 8
            v 4 4 8
            usemtl red
            f 5 6 7
            """);
        assertTrue(mesh.hasColours());
        Map<String, Integer> blocks = blocks(MeshVoxelizer.voxelize(mesh, 8, false, 0, false));
        // v runs from the bottom up, image rows from the top down
        assertEquals(0x00FF00, blocks.get("0,0,-4"));
        assertEquals(0x0000FF, blocks.get("0,3,-4"));
        assertEquals(0xFF0000, blocks.get("0,0,3"));
    }

    @Test
    void materialsOutsideTheFolderAreIgnored() throws IOException {
        Path inner = Files.createDirectory(folder.resolve("models"));
        Files.writeString(folder.resolve("secret.mtl"), "newmtl a\nKd 1 0 0\n");
        Files.writeString(inner.resolve("model.obj"),
            "mtllib ../secret.mtl\nusemtl a\nv 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n");
        assertFalse(MeshReader.read(inner.resolve("model.obj"), inner).hasColours());
    }

    @Test
    void stlTextAndBinaryGiveTheSameBlocks() throws IOException {
        // z is up in STL files
        String text = "solid s\nfacet normal 0 0 0\nouter loop\nvertex 0 0 0\nvertex 4 0 0\nvertex 0 0 8\nendloop\nendfacet\nendsolid s\n";
        ByteBuffer binary = ByteBuffer.allocate(84 + 50).order(ByteOrder.LITTLE_ENDIAN);
        binary.put("solid but binary".getBytes(StandardCharsets.US_ASCII));
        binary.putInt(80, 1);
        float[] corners = {0, 0, 0, 4, 0, 0, 0, 0, 8};
        for (int i = 0; i < corners.length; i++) {
            binary.putFloat(84 + 12 + i * 4, corners[i]);
        }
        Mesh first = MeshReader.readStl(text.getBytes(StandardCharsets.UTF_8));
        Mesh second = MeshReader.readStl(binary.array());
        assertTrue(first.isUpZ());
        MeshVoxelizer blocks = MeshVoxelizer.voxelize(first, 8, true, 0, false);
        assertEquals(8, blocks.getSizeY());
        assertEquals(4, blocks.getSizeX());
        assertEquals(blocks(blocks), blocks(MeshVoxelizer.voxelize(second, 8, true, 0, false)));
    }

    @Test
    void brokenModelsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> obj("v 0 0 0\nf 1 2 3\n"));
        assertThrows(IllegalArgumentException.class, () -> obj("v 0 zero 0\n"));
        assertThrows(IllegalArgumentException.class, () -> obj("v 0 0 0\n"));
        assertThrows(IllegalArgumentException.class, () -> MeshReader.readStl(new byte[] {1, 2, 3}));
        assertThrows(IllegalArgumentException.class, () -> MeshVoxelizer.voxelize(
            obj("v 1 1 1\nv 1 1 1\nv 1 1 1\nf 1 2 3\n"), 10, false, 0, false));
    }
}
