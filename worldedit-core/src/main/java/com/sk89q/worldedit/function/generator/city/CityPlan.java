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

package com.sk89q.worldedit.function.generator.city;

import com.sk89q.worldedit.function.generator.parts.FacingPlane;
import com.sk89q.worldedit.function.generator.shape.ShapeParameter;
import com.sk89q.worldedit.function.generator.shape.ShapeParameters;
import com.sk89q.worldedit.function.generator.skyscraper.Skyscraper;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.Direction;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Plans a city: a grid of streets that follows the ground in gentle slopes, and buildings along the streets that get
 * taller towards the middle.
 *
 * <p>{@code x} and {@code z} are local, from 0. Heights are world heights.</p>
 */
public final class CityPlan {

    /**
     * The settings, in the order plain numbers fill them.
     */
    public static final List<ShapeParameter> PARAMETERS = List.of(
        new ShapeParameter("block", 36, 16, 120, "size of the city blocks between the streets"),
        new ShapeParameter("street", 7, 3, 25, "width of the road, without the sidewalks"),
        new ShapeParameter("height", 16, 1, 100, "most stories, reached in the middle of the city"),
        new ShapeParameter("density", 0.9, 0, 1, "share of the lots that get a building; the rest are gardens"),
        new ShapeParameter("sidewalk", 2, 2, 6, "width of the sidewalks"),
        new ShapeParameter("seed", -1, -1, Integer.MAX_VALUE, "seed for the layout (-1 = random)")
    );

    /**
     * Marks a column without ground.
     */
    public static final int NO_GROUND = Integer.MIN_VALUE;

    /**
     * The smallest front a building lot can have.
     */
    static final int MIN_LOT = 12;

    private static final int MIN_BLOCK = MIN_LOT + 2;
    private static final int MAX_LOT = 24;
    private static final int MAX_LOT_DEPTH = 28;

    /**
     * Streets climb at most one block in this many.
     */
    private static final int SLOPE = 4;

    private static final int STORY = 4;

    /**
     * The blocks buildings may add on top of their roof, at least this many plus a quarter of their height.
     */
    private static final int CROWN_ROOM = 16;

    private static final int LAMP_SPACING = 12;

    /**
     * What the ground is made of.
     */
    public enum Surface {
        ROAD, LINE, SIDEWALK, GRASS
    }

    /**
     * A building.
     *
     * @param skyscraper the building
     * @param entrance the direction its entrance faces
     * @param x the x of its placement position
     * @param y the height of its ground floor
     * @param z the z of its placement position
     * @param style which of the styles it has
     */
    public record Building(Skyscraper skyscraper, Direction entrance, int x, int y, int z, int style) {

        /**
         * The city position of one of the building's blocks.
         *
         * @param bx the building's x
         * @param by the building's y
         * @param bz the building's z
         * @return the position
         */
        public BlockVector3 position(int bx, int by, int bz) {
            return Skyscraper.toWorld(entrance, skyscraper.width(), bx, by, bz).add(x, y, z);
        }
    }

    /**
     * A lamp or tree, standing on the ground.
     *
     * @param x the x
     * @param y the height of the ground under it
     * @param z the z
     */
    public record Spot(int x, int y, int z) {
    }

    /**
     * Streets and blocks along one direction.
     */
    private static final class Axis {

        private final int corridor;
        private final int[] starts;
        private final int[] sizes;

        private Axis(int corridor, int[] starts, int[] sizes) {
            this.corridor = corridor;
            this.starts = starts;
            this.sizes = sizes;
        }

        int corridor() {
            return corridor;
        }

        int[] starts() {
            return starts;
        }

        int[] sizes() {
            return sizes;
        }

        static Axis of(int length, int corridor, int block) {
            int count = Math.max(1, (int) Math.round((length - corridor) / (double) (block + corridor)));
            while (count > 1 && (length - (count + 1) * corridor) / count < MIN_BLOCK) {
                count--;
            }
            int free = length - (count + 1) * corridor;
            if (free < MIN_BLOCK) {
                throw new IllegalArgumentException("The selection is too small for a city; with these streets it must be "
                    + "at least " + (2 * corridor + MIN_BLOCK) + " blocks wide and long.");
            }
            int[] starts = new int[count];
            int[] sizes = new int[count];
            int position = corridor;
            for (int i = 0; i < count; i++) {
                sizes[i] = free / count + (i < free % count ? 1 : 0);
                starts[i] = position;
                position += sizes[i] + corridor;
            }
            return new Axis(corridor, starts, sizes);
        }

        int count() {
            return starts.length;
        }

        int streetStart(int i) {
            return i == 0 ? 0 : starts[i - 1] + sizes[i - 1];
        }

        /**
         * The street or block a position is in: 0 the first street, 1 the first block, 2 the second street...
         */
        int cell(int position) {
            for (int i = 0; i < count(); i++) {
                if (position < starts[i]) {
                    return 2 * i;
                }
                if (position < starts[i] + sizes[i]) {
                    return 2 * i + 1;
                }
            }
            return 2 * count();
        }

        /**
         * How far a position is from one street to the next, 0 to 1. Streets themselves are level.
         */
        double fraction(int position) {
            int cell = cell(position);
            return cell % 2 == 0 ? 0 : (position - starts[cell / 2] + 0.5) / sizes[cell / 2];
        }
    }

    private final int width;
    private final int length;
    private final boolean[][] inside;
    private final int maxY;
    private final int roadWidth;
    private final int sidewalk;
    private final int maxStories;
    private final double density;
    private final int styles;
    private final long seed;
    private final Random random;
    private final Axis alongX;
    private final Axis alongZ;
    private final double[][] corners;
    private final int[][] levels;
    private final Surface[][] surfaces;
    private final List<Building> buildings = new ArrayList<>();
    private final List<Spot> lamps = new ArrayList<>();
    private final List<Spot> trees = new ArrayList<>();

    /**
     * Plan a city.
     *
     * @param inside which columns belong to the city, as {@code [x][z]}
     * @param ground the height of the ground in each column, or {@link #NO_GROUND}
     * @param maxY the top of the world
     * @param parameters the settings (see {@link #PARAMETERS})
     * @param styles the building styles' families (built-in style names)
     * @param seed the seed
     */
    public CityPlan(boolean[][] inside, int[][] ground, int maxY, ShapeParameters parameters, List<String> styles,
                    long seed) {
        this.inside = inside;
        this.width = inside.length;
        this.length = inside[0].length;
        this.maxY = maxY;
        this.roadWidth = parameters.getInt("street");
        this.sidewalk = parameters.getInt("sidewalk");
        this.maxStories = parameters.getInt("height");
        this.density = parameters.get("density");
        this.styles = styles.size();
        this.seed = seed;
        this.random = new Random(seed);
        int corridor = roadWidth + 2 * sidewalk;
        int block = parameters.getInt("block");
        this.alongX = Axis.of(width, corridor, block);
        this.alongZ = Axis.of(length, corridor, block);
        this.corners = planCorners(ground);
        this.levels = new int[width][length];
        this.surfaces = new Surface[width][length];
        planSurfaces();
        planLamps();
        planBlocks(styles);
    }

    // ---- ground ---------------------------------------------------------------------------------

    private double[][] planCorners(int[][] ground) {
        int countX = alongX.count() + 1;
        int countZ = alongZ.count() + 1;
        double[][] result = new double[countX][countZ];
        double total = 0;
        int known = 0;
        for (int i = 0; i < countX; i++) {
            for (int j = 0; j < countZ; j++) {
                result[i][j] = averageGround(ground, alongX.streetStart(i) + alongX.corridor() / 2,
                    alongZ.streetStart(j) + alongZ.corridor() / 2, alongX.corridor());
                if (!Double.isNaN(result[i][j])) {
                    total += result[i][j];
                    known++;
                }
            }
        }
        if (known == 0) {
            throw new IllegalArgumentException("There is no ground in the selection to build a city on.");
        }
        for (double[] row : result) {
            for (int j = 0; j < countZ; j++) {
                row[j] = Double.isNaN(row[j]) ? total / known : row[j];
            }
        }
        // flatten until no street is too steep
        for (int pass = 0; pass < 2000; pass++) {
            boolean done = true;
            for (int i = 0; i < countX; i++) {
                for (int j = 0; j < countZ; j++) {
                    if (i + 1 < countX) {
                        done &= level(result, i, j, i + 1, j, alongX.sizes()[i] / SLOPE - 1);
                    }
                    if (j + 1 < countZ) {
                        done &= level(result, i, j, i, j + 1, alongZ.sizes()[j] / SLOPE - 1);
                    }
                }
            }
            if (done) {
                break;
            }
        }
        for (double[] row : result) {
            for (int j = 0; j < countZ; j++) {
                row[j] = Math.rint(row[j]);
            }
        }
        return result;
    }

    private double averageGround(int[][] ground, int cx, int cz, int reach) {
        double total = 0;
        int count = 0;
        for (int x = Math.max(0, cx - reach); x <= Math.min(width - 1, cx + reach); x++) {
            for (int z = Math.max(0, cz - reach); z <= Math.min(length - 1, cz + reach); z++) {
                if (inside[x][z] && ground[x][z] != NO_GROUND) {
                    total += ground[x][z];
                    count++;
                }
            }
        }
        return count == 0 ? Double.NaN : total / count;
    }

    private static boolean level(double[][] heights, int i, int j, int i2, int j2, int most) {
        double difference = heights[i2][j2] - heights[i][j];
        double excess = Math.abs(difference) - most;
        if (excess <= 0.01) {
            return true;
        }
        double shift = Math.signum(difference) * excess / 2;
        heights[i][j] += shift;
        heights[i2][j2] -= shift;
        return false;
    }

    /**
     * The height between the four street corners around a column; along a street that is an even slope.
     */
    private int levelAt(int x, int z) {
        int i = alongX.cell(x) / 2;
        int j = alongZ.cell(z) / 2;
        double u = alongX.fraction(x);
        double v = alongZ.fraction(z);
        int i2 = Math.min(i + 1, alongX.count());
        int j2 = Math.min(j + 1, alongZ.count());
        double near = corners[i][j] * (1 - u) + corners[i2][j] * u;
        double far = corners[i][j2] * (1 - u) + corners[i2][j2] * u;
        return (int) Math.floor(near * (1 - v) + far * v + 0.5);
    }

    private void planSurfaces() {
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < length; z++) {
                if (inside[x][z]) {
                    levels[x][z] = levelAt(x, z);
                    surfaces[x][z] = surfaceAt(x, z);
                }
            }
        }
    }

    private Surface surfaceAt(int x, int z) {
        int cellX = alongX.cell(x);
        int cellZ = alongZ.cell(z);
        boolean streetX = cellX % 2 == 0;
        boolean streetZ = cellZ % 2 == 0;
        if (!streetX && !streetZ) {
            return Surface.GRASS;
        }
        // across the street: below 0 or from roadWidth up is sidewalk
        int acrossX = streetX ? x - alongX.streetStart(cellX / 2) - sidewalk : 0;
        int acrossZ = streetZ ? z - alongZ.streetStart(cellZ / 2) - sidewalk : 0;
        if (streetX && streetZ) {
            boolean roadX = acrossX >= 0 && acrossX < roadWidth;
            boolean roadZ = acrossZ >= 0 && acrossZ < roadWidth;
            if (roadX && roadZ) {
                return Surface.ROAD;
            }
            // the sidewalk on the outside of the city goes straight on
            boolean edge = (cellX == 0 && acrossX < 0) || (cellX == 2 * alongX.count() && acrossX >= roadWidth)
                || (cellZ == 0 && acrossZ < 0) || (cellZ == 2 * alongZ.count() && acrossZ >= roadWidth);
            if (edge || (!roadX && !roadZ)) {
                return Surface.SIDEWALK;
            }
            // crosswalk
            return (roadX ? acrossX : acrossZ) % 2 == 0 ? Surface.LINE : Surface.ROAD;
        }
        int across = streetX ? acrossX : acrossZ;
        if (across < 0 || across >= roadWidth) {
            return Surface.SIDEWALK;
        }
        int along = streetX ? z - alongZ.starts()[cellZ / 2] : x - alongX.starts()[cellX / 2];
        int size = streetX ? alongZ.sizes()[cellZ / 2] : alongX.sizes()[cellX / 2];
        boolean dash = along >= 2 && along < size - 2 && (along - 2) % 5 < 3;
        return roadWidth >= 5 && roadWidth % 2 == 1 && across == roadWidth / 2 && dash ? Surface.LINE : Surface.ROAD;
    }

    private void planLamps() {
        for (int i = 0; i <= alongX.count(); i++) {
            for (int j = 0; j < alongZ.count(); j++) {
                for (int position : lampPositions(alongZ.starts()[j], alongZ.sizes()[j])) {
                    addLamp(alongX.streetStart(i) + sidewalk - 1, position);
                    addLamp(alongX.streetStart(i) + sidewalk + roadWidth, position);
                }
            }
        }
        for (int j = 0; j <= alongZ.count(); j++) {
            for (int i = 0; i < alongX.count(); i++) {
                for (int position : lampPositions(alongX.starts()[i], alongX.sizes()[i])) {
                    addLamp(position, alongZ.streetStart(j) + sidewalk - 1);
                    addLamp(position, alongZ.streetStart(j) + sidewalk + roadWidth);
                }
            }
        }
    }

    private static int[] lampPositions(int start, int size) {
        int count = Math.max(1, (int) Math.round(size / (double) LAMP_SPACING));
        int[] result = new int[count];
        for (int i = 0; i < count; i++) {
            result[i] = start + (int) ((i + 0.5) * size / count);
        }
        return result;
    }

    private void addLamp(int x, int z) {
        if (inside[x][z]) {
            lamps.add(new Spot(x, levels[x][z], z));
        }
    }

    // ---- buildings ------------------------------------------------------------------------------

    private void planBlocks(List<String> families) {
        int blocks = alongX.count() * alongZ.count();
        // the landmark stands on the block nearest the middle, and bigger cities get a park
        int landmark = blocks >= 4 && maxStories >= 8
            ? alongX.count() / 2 * alongZ.count() + alongZ.count() / 2 : -1;
        int park = -1;
        if (blocks >= 6 && density < 1) {
            do {
                park = random.nextInt(blocks);
            } while (park == landmark);
        }
        for (int i = 0; i < alongX.count(); i++) {
            for (int j = 0; j < alongZ.count(); j++) {
                int index = i * alongZ.count() + j;
                int x = alongX.starts()[i];
                int z = alongZ.starts()[j];
                int sizeX = alongX.sizes()[i];
                int sizeZ = alongZ.sizes()[j];
                if (index == park) {
                    plantPark(x, z, sizeX, sizeZ);
                } else if (index != landmark || !planLandmark(x, z, sizeX, sizeZ, families)) {
                    planLots(x, z, sizeX, sizeZ, families);
                }
            }
        }
    }

    private boolean planLandmark(int x, int z, int sizeX, int sizeZ, List<String> families) {
        int front = Math.min(35, sizeX - 6);
        int depth = Math.min(35, sizeZ - 6);
        if (front < MIN_LOT || depth < MIN_LOT || !allInside(x, z, sizeX, sizeZ)) {
            return false;
        }
        for (int px = x; px < x + sizeX; px++) {
            for (int pz = z; pz < z + sizeZ; pz++) {
                surfaces[px][pz] = Surface.SIDEWALK;
            }
        }
        int lotX = x + (sizeX - front) / 2;
        int lotZ = z + (sizeZ - depth) / 2;
        build(lotX, lotZ, front, depth, random.nextBoolean() ? Direction.NORTH : Direction.SOUTH, maxStories, families);
        return true;
    }

    private void planLots(int x, int z, int sizeX, int sizeZ, List<String> families) {
        boolean rowsAlongX = sizeX >= sizeZ;
        int along = rowsAlongX ? sizeX : sizeZ;
        int across = rowsAlongX ? sizeZ : sizeX;
        boolean twoRows = across >= 2 * MIN_LOT + 4;
        int depth = twoRows ? Math.min(MAX_LOT_DEPTH, (across - 2) / 2) : Math.min(MAX_LOT_DEPTH, across);
        for (int row = 0; row < (twoRows ? 2 : 1); row++) {
            int rowStart = row == 0 ? 0 : across - depth;
            int position = 0;
            for (int front : splitLots(along)) {
                boolean first = twoRows ? row == 0 : random.nextBoolean() || across > depth;
                Direction entrance = rowsAlongX ? first ? Direction.NORTH : Direction.SOUTH
                    : first ? Direction.WEST : Direction.EAST;
                // alleys between neighbours, but the ends of the row line up with the street
                int from = position == 0 ? 0 : 1;
                int to = position + front == along ? 0 : 1;
                int lotX = x + (rowsAlongX ? position : rowStart);
                int lotZ = z + (rowsAlongX ? rowStart : position);
                int lotSizeX = rowsAlongX ? front : depth;
                int lotSizeZ = rowsAlongX ? depth : front;
                if (allInside(lotX, lotZ, lotSizeX, lotSizeZ)) {
                    if (random.nextDouble() < density) {
                        int bx = lotX + (rowsAlongX ? from : entrance == Direction.WEST ? 1 : 0);
                        int bz = lotZ + (rowsAlongX ? entrance == Direction.NORTH ? 1 : 0 : from);
                        int sx = rowsAlongX ? front - from - to : depth - 1;
                        int sz = rowsAlongX ? depth - 1 : front - from - to;
                        build(bx, bz, sx, sz, entrance, stories(bx + sx / 2.0, bz + sz / 2.0), families);
                        paveFront(lotX, lotZ, lotSizeX, lotSizeZ, entrance);
                    } else {
                        plantTrees(lotX, lotZ, lotSizeX, lotSizeZ);
                    }
                }
                position += front;
            }
        }
    }

    /**
     * Split a row into lots of different sizes.
     */
    private List<Integer> splitLots(int length) {
        int count = Math.max(1, (int) Math.round(length / 17.0));
        while (count > 1 && length / count < MIN_LOT) {
            count--;
        }
        int[] sizes = new int[count];
        for (int i = 0; i < count; i++) {
            sizes[i] = length / count + (i < length % count ? 1 : 0);
        }
        for (int i = 0; i + 1 < count; i++) {
            int shift = random.nextInt(9) - 4;
            if (sizes[i] + shift >= MIN_LOT && sizes[i + 1] - shift >= MIN_LOT
                && sizes[i] + shift <= MAX_LOT && sizes[i + 1] - shift <= MAX_LOT) {
                sizes[i] += shift;
                sizes[i + 1] -= shift;
            }
        }
        return Arrays.stream(sizes).boxed().toList();
    }

    private void paveFront(int x, int z, int sizeX, int sizeZ, Direction entrance) {
        for (int px = x; px < x + sizeX; px++) {
            for (int pz = z; pz < z + sizeZ; pz++) {
                boolean front = switch (entrance) {
                    case NORTH -> pz == z;
                    case SOUTH -> pz == z + sizeZ - 1;
                    case WEST -> px == x;
                    default -> px == x + sizeX - 1;
                };
                if (front) {
                    surfaces[px][pz] = Surface.SIDEWALK;
                }
            }
        }
    }

    /**
     * Tall in the middle, low at the edge, and never all the same.
     */
    private int stories(double x, double z) {
        double dx = (x - width / 2.0) / (width / 2.0);
        double dz = (z - length / 2.0) / (length / 2.0);
        double middle = Math.max(0, 1 - Math.sqrt(dx * dx + dz * dz) / 1.15);
        double share = Math.pow(middle, 1.3) * (0.55 + 0.45 * random.nextDouble());
        int low = Math.min(maxStories, 2 + random.nextInt(2));
        return Math.max(low, (int) Math.round(maxStories * share));
    }

    private void build(int x, int z, int sizeX, int sizeZ, Direction entrance, int stories, List<String> families) {
        boolean frontAlongX = entrance == Direction.NORTH || entrance == Direction.SOUTH;
        int front = frontAlongX ? sizeX : sizeZ;
        int depth = frontAlongX ? sizeZ : sizeX;
        BlockVector3 right = FacingPlane.rightOf(entrance).toBlockVector();
        BlockVector3 out = entrance.toBlockVector();
        boolean forward = right.x() + right.z() > 0;
        int middle = (front - 1) / 2;
        int offset = forward ? middle : front - 1 - middle;
        int doorX = frontAlongX ? x + offset : entrance == Direction.WEST ? x : x + sizeX - 1;
        int doorZ = frontAlongX ? entrance == Direction.NORTH ? z : z + sizeZ - 1 : z + offset;
        // level with the sidewalk in front of the door
        int y = levels[clamp(doorX + 2 * out.x(), width)][clamp(doorZ + 2 * out.z(), length)];
        int room = maxY - y - CROWN_ROOM;
        int most = Math.max(1, (int) (room / 1.25 - 1) / STORY);
        int height = Math.max(1, Math.min(stories, most));

        int style = random.nextInt(styles);
        Skyscraper.Design design = Skyscraper.designFor(families.get(style));
        int smallest = Math.min(front, depth);
        boolean small = height < 6;
        int shape = design.shape();
        int crown = small ? 0 : design.crown();
        if (random.nextInt(4) == 0) {
            shape = random.nextInt(smallest >= 16 ? 4 : 2);
        }
        if (!small && random.nextInt(3) == 0) {
            crown = random.nextInt(4);
        }
        // setbacks need room, or the top floors have no space for stairs
        int setbacks = height < 8 || smallest < 17 ? 0 : Math.min(3, Math.max(design.setbacks(), random.nextInt(3)));
        int towerSeed = random.nextInt(Integer.MAX_VALUE);
        Skyscraper skyscraper = tower(families.get(style), height, front, depth, setbacks, shape, crown, towerSeed);
        if (!skyscraper.hasCore()) {
            // some shapes get too narrow for stairs; straight walls always have room
            skyscraper = tower(families.get(style), height, front, depth, 0, shape, crown, towerSeed);
        }
        if (!skyscraper.hasCore()) {
            skyscraper = tower(families.get(style), height, front, depth, 0, 0, crown, towerSeed);
        }
        buildings.add(new Building(skyscraper, entrance, doorX + out.x() * Skyscraper.FRONT_GAP, y,
            doorZ + out.z() * Skyscraper.FRONT_GAP, style));
    }

    private static Skyscraper tower(String family, int stories, int front, int depth, int setbacks, int shape,
                                    int crown, int seed) {
        return new Skyscraper(family, stories, ShapeParameters.parse(Skyscraper.PARAMETERS, List.of("width=" + front,
            "depth=" + depth, "story=" + STORY, "setbacks=" + setbacks, "shape=" + shape, "crown=" + crown)), seed);
    }

    private static int clamp(int value, int size) {
        return Math.max(0, Math.min(size - 1, value));
    }

    private boolean allInside(int x, int z, int sizeX, int sizeZ) {
        for (int px = x; px < x + sizeX; px++) {
            for (int pz = z; pz < z + sizeZ; pz++) {
                if (!inside[px][pz]) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---- parks ----------------------------------------------------------------------------------

    private void plantPark(int x, int z, int sizeX, int sizeZ) {
        for (int px = x; px < x + sizeX; px++) {
            for (int pz = z; pz < z + sizeZ; pz++) {
                if (inside[px][pz] && (Math.abs(px - x - sizeX / 2) <= 1 || Math.abs(pz - z - sizeZ / 2) <= 1)) {
                    surfaces[px][pz] = Surface.SIDEWALK;
                }
            }
        }
        plantTrees(x, z, sizeX, sizeZ);
    }

    private void plantTrees(int x, int z, int sizeX, int sizeZ) {
        for (int gx = x + 3; gx < x + sizeX - 3; gx += 7) {
            for (int gz = z + 3; gz < z + sizeZ - 3; gz += 7) {
                int px = Math.min(x + sizeX - 4, gx + random.nextInt(4));
                int pz = Math.min(z + sizeZ - 4, gz + random.nextInt(4));
                if (surfaces[px][pz] == Surface.GRASS && random.nextInt(5) > 0) {
                    trees.add(new Spot(px, levels[px][pz], pz));
                }
            }
        }
    }

    // ---- results --------------------------------------------------------------------------------

    public int width() {
        return width;
    }

    public int length() {
        return length;
    }

    /**
     * The number of city blocks.
     *
     * @return the number of blocks
     */
    public int blocks() {
        return alongX.count() * alongZ.count();
    }

    public long seed() {
        return seed;
    }

    /**
     * The height of the top block of a column.
     *
     * @param x the x
     * @param z the z
     * @return the height
     */
    public int level(int x, int z) {
        return levels[x][z];
    }

    /**
     * The material of the top block of a column.
     *
     * @param x the x
     * @param z the z
     * @return the material, or {@code null} outside the city
     */
    public Surface surface(int x, int z) {
        return surfaces[x][z];
    }

    public List<Building> buildings() {
        return buildings;
    }

    public List<Spot> lamps() {
        return lamps;
    }

    public List<Spot> trees() {
        return trees;
    }

    /**
     * About how many blocks will be placed, rooms included.
     *
     * @return the number of blocks
     */
    public long estimateBlocks() {
        long total = 2L * width * length;
        for (Building building : buildings) {
            Skyscraper s = building.skyscraper();
            total += (long) s.width() * s.depth() * s.roofY();
        }
        return total;
    }
}
