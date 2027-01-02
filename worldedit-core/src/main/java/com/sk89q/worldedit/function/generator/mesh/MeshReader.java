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

import com.google.common.base.CharMatcher;
import com.google.common.base.Splitter;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.floats.FloatArrayList;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Reads 3D models: Wavefront OBJ (with MTL materials and textures) and STL (text or binary).
 */
public final class MeshReader {

    /**
     * The file extensions that can be read.
     */
    public static final List<String> EXTENSIONS = List.of("obj", "stl");

    /**
     * The biggest file that is read, in bytes.
     */
    public static final long MAX_FILE_SIZE = 128L * 1024 * 1024;

    /**
     * The largest texture that is read, in pixels each way.
     */
    public static final int MAX_TEXTURE_SIDE = 8192;

    private static final Splitter WORDS = Splitter.on(CharMatcher.whitespace()).omitEmptyStrings();
    private static final int STL_HEADER = 84;
    private static final int STL_TRIANGLE = 50;

    private MeshReader() {
    }

    /**
     * Read a model.
     *
     * @param file the file
     * @param folder the folder that materials and textures must be inside
     * @return the model
     * @throws IOException if the file can't be read
     * @throws IllegalArgumentException if the file is not a valid model
     */
    public static Mesh read(Path file, Path folder) throws IOException {
        checkSize(file);
        Mesh mesh = file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".stl")
            ? readStl(Files.readAllBytes(file)) : new ObjReader(file, folder).read();
        if (mesh.size() == 0) {
            throw new IllegalArgumentException("There are no faces in that model");
        }
        return mesh;
    }

    private static void checkSize(Path file) throws IOException {
        if (Files.size(file) > MAX_FILE_SIZE) {
            throw new IllegalArgumentException(file.getFileName() + " is too big: at most "
                + MAX_FILE_SIZE / (1024 * 1024) + " MB");
        }
    }

    private static BufferedReader open(Path file) throws IOException {
        // unlike Files.newBufferedReader, this doesn't fail on names in other encodings
        return new BufferedReader(new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8));
    }

    private static double number(List<String> words, int index, int line) {
        try {
            return Double.parseDouble(words.get(index));
        } catch (NumberFormatException | IndexOutOfBoundsException ignored) {
            throw new IllegalArgumentException("Line " + line + " of the model is not valid: "
                + String.join(" ", words.subList(0, Math.min(6, words.size()))));
        }
    }

    static Mesh readStl(byte[] bytes) throws IOException {
        Mesh mesh = new Mesh(true);
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        // some binary files also start with "solid", so go by the length
        long triangles = bytes.length >= STL_HEADER ? Integer.toUnsignedLong(buffer.getInt(STL_HEADER - 4)) : -1;
        if (triangles >= 0 && bytes.length == STL_HEADER + triangles * STL_TRIANGLE) {
            for (int i = 0; i < triangles; i++) {
                double[] points = new double[9];
                for (int j = 0; j < 9; j++) {
                    // skip the normal, which comes first
                    points[j] = buffer.getFloat(STL_HEADER + i * STL_TRIANGLE + 12 + j * 4);
                }
                mesh.add(points, new float[6], null);
            }
            return mesh;
        }
        double[] points = new double[9];
        int count = 0;
        int number = 0;
        for (String line : (Iterable<String>) new String(bytes, StandardCharsets.UTF_8).lines()::iterator) {
            number++;
            String text = line.trim().toLowerCase(Locale.ROOT);
            if (number == 1 && !text.startsWith("solid")) {
                throw new IllegalArgumentException("That is not a valid STL file (it may be cut short)");
            }
            if (!text.startsWith("vertex")) {
                continue;
            }
            List<String> words = WORDS.splitToList(text);
            for (int axis = 0; axis < 3; axis++) {
                points[count++] = number(words, axis + 1, number);
            }
            if (count == 9) {
                mesh.add(points, new float[6], null);
                count = 0;
            }
        }
        return mesh;
    }

    /**
     * Reads one OBJ file and the materials it uses.
     */
    private static final class ObjReader {
        private final Path file;
        private final Path folder;
        private final Mesh mesh = new Mesh(false);
        private final DoubleArrayList points = new DoubleArrayList();
        private final FloatArrayList uvs = new FloatArrayList();
        private final Map<String, Mesh.Material> materials = new HashMap<>();
        private final Map<Path, Mesh.Material> textures = new HashMap<>();

        ObjReader(Path file, Path folder) {
            this.file = file;
            this.folder = folder;
        }

        Mesh read() throws IOException {
            Mesh.Material material = null;
            int number = 0;
            try (BufferedReader reader = open(file)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    number++;
                    List<String> words = WORDS.splitToList(line);
                    if (words.isEmpty()) {
                        continue;
                    }
                    switch (words.get(0)) {
                        case "v" -> {
                            for (int axis = 1; axis <= 3; axis++) {
                                points.add(number(words, axis, number));
                            }
                        }
                        case "vt" -> {
                            uvs.add((float) number(words, 1, number));
                            uvs.add(words.size() > 2 ? (float) number(words, 2, number) : 0);
                        }
                        case "f" -> face(words, number, material);
                        case "usemtl" -> material = materials.get(rest(line));
                        case "mtllib" -> readMaterials(rest(line));
                        default -> {
                            // normals, groups, lines and comments don't matter here
                        }
                    }
                }
            }
            return mesh;
        }

        private static String rest(String line) {
            List<String> parts = Splitter.on(CharMatcher.whitespace()).omitEmptyStrings().limit(2)
                .splitToList(line.trim());
            return parts.size() < 2 ? "" : parts.get(1).trim();
        }

        private void face(List<String> words, int line, @Nullable Mesh.Material material) {
            int corners = words.size() - 1;
            int[] point = new int[corners];
            int[] uv = new int[corners];
            for (int i = 0; i < corners; i++) {
                List<String> parts = Splitter.on('/').splitToList(words.get(i + 1));
                point[i] = index(parts.get(0), points.size() / 3, line);
                uv[i] = parts.size() > 1 && !parts.get(1).isEmpty() ? index(parts.get(1), uvs.size() / 2, line) : -1;
            }
            for (int i = 1; i + 1 < corners; i++) {
                double[] triangle = new double[9];
                float[] texture = new float[6];
                int[] fan = {0, i, i + 1};
                for (int c = 0; c < 3; c++) {
                    points.getElements(point[fan[c]] * 3, triangle, c * 3, 3);
                    if (uv[fan[c]] >= 0) {
                        uvs.getElements(uv[fan[c]] * 2, texture, c * 2, 2);
                    }
                }
                mesh.add(triangle, texture, material);
            }
        }

        private static int index(String text, int size, int line) {
            int index;
            try {
                index = Integer.parseInt(text);
            } catch (NumberFormatException ignored) {
                index = 0;
            }
            // negative numbers count back from the latest one
            index = index < 0 ? size + index : index - 1;
            if (index < 0 || index >= size) {
                throw new IllegalArgumentException("Line " + line + " of the model has a face with a corner that "
                    + "does not exist: " + text);
            }
            return index;
        }

        /**
         * Find a file named in the model; null if it is missing or outside the folder.
         */
        @Nullable
        private Path resolve(String name) {
            try {
                Path root = folder.toRealPath();
                Path parent = file.toRealPath().getParent();
                // models often name a folder on their maker's computer, so also look right next to the model
                Path relative = parent.resolve(name.replace('\\', '/')).normalize();
                Path found = Files.isRegularFile(relative) ? relative
                    : parent.resolve(name.substring(CharMatcher.anyOf("/\\").lastIndexIn(name) + 1));
                Path real = found.toRealPath();
                return real.startsWith(root) && Files.isRegularFile(real) ? real : null;
            } catch (IOException | InvalidPathException ignored) {
                return null;
            }
        }

        private void readMaterials(String name) throws IOException {
            Path path = resolve(name);
            if (path == null) {
                return;
            }
            checkSize(path);
            String current = null;
            int number = 0;
            try (BufferedReader reader = open(path)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    number++;
                    List<String> words = WORDS.splitToList(line);
                    if (words.isEmpty()) {
                        continue;
                    }
                    switch (words.get(0)) {
                        case "newmtl" -> current = rest(line);
                        case "Kd" -> {
                            if (current != null && words.size() >= 4) {
                                int rgb = channel(number(words, 1, number)) << 16
                                    | channel(number(words, 2, number)) << 8 | channel(number(words, 3, number));
                                // a texture, if there is one, matters more
                                materials.putIfAbsent(current, (ignored, ignored2) -> rgb);
                            }
                        }
                        case "map_Kd" -> {
                            String image = rest(line);
                            Path texture = resolve(image);
                            if (texture == null) {
                                // options may come before the file name
                                texture = resolve(words.getLast());
                            }
                            Mesh.Material material = texture == null ? null : texture(texture);
                            if (current != null && material != null) {
                                materials.put(current, material);
                            }
                        }
                        default -> {
                            // shininess and so on can't be shown with blocks
                        }
                    }
                }
            }
        }

        private static int channel(double value) {
            return (int) Math.round(Math.clamp(value, 0.0, 1.0) * 255);
        }

        @Nullable
        private Mesh.Material texture(Path path) throws IOException {
            if (!textures.containsKey(path)) {
                BufferedImage image = readTexture(path);
                textures.put(path, image == null ? null : (u, v) -> {
                    int x = (int) (repeat(u) * image.getWidth());
                    int y = (int) ((1 - repeat(v)) * image.getHeight());
                    int argb = image.getRGB(Math.min(x, image.getWidth() - 1), Math.min(y, image.getHeight() - 1));
                    return argb >>> 24 < 128 ? -1 : argb & 0xFFFFFF;
                });
            }
            return textures.get(path);
        }

        /**
         * Bring a texture position into 0 to 1. The far edge stays 1 instead of wrapping round to the near edge.
         */
        private static double repeat(double value) {
            return value > 0 && value == Math.rint(value) ? 1 : value - Math.floor(value);
        }

        @Nullable
        private static BufferedImage readTexture(Path path) throws IOException {
            try (ImageInputStream input = ImageIO.createImageInputStream(path.toFile())) {
                Iterator<ImageReader> readers = input == null ? null : ImageIO.getImageReaders(input);
                if (readers == null || !readers.hasNext()) {
                    return null;
                }
                ImageReader reader = readers.next();
                try {
                    reader.setInput(input, true, true);
                    if (reader.getWidth(0) > MAX_TEXTURE_SIDE || reader.getHeight(0) > MAX_TEXTURE_SIDE) {
                        throw new IllegalArgumentException("The texture " + path.getFileName() + " is too big: at most "
                            + MAX_TEXTURE_SIDE + "x" + MAX_TEXTURE_SIDE + " pixels");
                    }
                    return reader.read(0);
                } finally {
                    reader.dispose();
                }
            }
        }
    }
}
