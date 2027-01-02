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

package com.sk89q.worldedit.command;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.command.argument.HintedArguments;
import com.sk89q.worldedit.command.util.CommandPermissions;
import com.sk89q.worldedit.command.util.CommandPermissionsConditionGenerator;
import com.sk89q.worldedit.command.util.Logging;
import com.sk89q.worldedit.command.util.StyleLibraryHolder;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.function.generator.city.CityPlan;
import com.sk89q.worldedit.function.generator.landscape.ExtentTerrainSampler;
import com.sk89q.worldedit.function.generator.shape.ShapeParameters;
import com.sk89q.worldedit.function.generator.skyscraper.Skyscraper;
import com.sk89q.worldedit.function.generator.style.BuildingStyle;
import com.sk89q.worldedit.function.generator.style.StyleRole;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.internal.annotation.Selection;
import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.Regions;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.world.block.BlockTypes;
import org.enginehub.piston.annotation.Command;
import org.enginehub.piston.annotation.CommandContainer;
import org.enginehub.piston.annotation.param.Arg;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

import static com.google.common.base.Preconditions.checkNotNull;
import static com.sk89q.worldedit.command.util.Logging.LogMode.REGION;

/**
 * Builds cities.
 */
@CommandContainer(superTypes = CommandPermissionsConditionGenerator.Registration.class)
public class CityCommands {

    /**
     * The style name that means every built-in style.
     */
    public static final String MIXED = "mixed";

    /**
     * The blocks that can be changed besides those of the building styles, with their defaults.
     */
    public static final Map<String, String> MATERIALS = materials();

    private static final long MAX_BLOCKS = 12_000_000;
    private static final int MAX_SIZE = 768;
    private static final int GROUND_REACH = 96;
    private static final int CLEAR_ABOVE = 40;

    private final WorldEdit worldEdit;

    /**
     * Create a new instance.
     *
     * @param worldEdit reference to WorldEdit
     */
    public CityCommands(WorldEdit worldEdit) {
        checkNotNull(worldEdit);
        this.worldEdit = worldEdit;
    }

    private static Map<String, String> materials() {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("road", "gray_concrete");
        result.put("line", "white_concrete");
        result.put("sidewalk", "smooth_stone");
        result.put("grass", "grass_block");
        result.put("base", "stone");
        result.put("post", "dark_oak_fence");
        result.put("lantern", "sea_lantern");
        return Collections.unmodifiableMap(result);
    }

    @Command(
        name = "/city",
        desc = "Fills the selection with a city: streets, sidewalks, lamps, parks and buildings",
        descFooter = "Styles: one from //style list, several joined with commas (brick,art_deco), or mixed. Settings "
            + "are plain numbers, in order or as name=value: block 36 (size between streets), street 7, height 16 "
            + "(most stories, in the middle), density 0.9, sidewalk 2, seed. Change blocks with road=, line=, "
            + "sidewalk=, grass=, base=, post=, lantern=, or a building role such as window=. Only the outline of the "
            + "selection matters, not its height. Example: //city brick,art_deco 40 7 height=25"
    )
    @CommandPermissions("worldedit.generation.city")
    @Logging(REGION)
    public int city(Actor actor, World world, LocalSession session, EditSession editSession,
                    @Selection Region region,
                    @Arg(desc = "The building style, several joined with commas, or mixed")
                        HintedArguments.CityStyles styleArg,
                    @Arg(desc = "Settings (name=value or numbers in order) and name=block changes",
                        def = "", variable = true)
                        List<HintedArguments.SettingWord> settingWords) throws WorldEditException {
        List<BuildingStyle> styles = new ArrayList<>();
        Map<String, String> materials = new LinkedHashMap<>(MATERIALS);
        ShapeParameters parameters;
        try {
            List<String> words = takeMaterials(
                HintedArguments.strings(settingWords, HintedArguments.SettingWord::value), materials);
            BuildingStyle.Overrides overrides = BuildingStyle.splitOverrides(words);
            for (BuildingStyle style : findStyles(styleArg.value())) {
                styles.add(style.withOverrides(overrides.overrides()));
            }
            parameters = ShapeParameters.parse(CityPlan.PARAMETERS, overrides.remaining());
        } catch (IllegalArgumentException e) {
            actor.printError(TextComponent.of(e.getMessage()));
            return 0;
        }
        if (region.getWidth() > MAX_SIZE || region.getLength() > MAX_SIZE) {
            actor.printError(TextComponent.of("A city can be at most " + MAX_SIZE + " blocks wide and long; this "
                + "selection is " + region.getWidth() + " by " + region.getLength() + "."));
            return 0;
        }

        BlockVector3 min = region.getMinimumPoint();
        boolean[][] inside = new boolean[region.getWidth()][region.getLength()];
        int[][] ground = new int[region.getWidth()][region.getLength()];
        for (BlockVector2 column : Regions.asFlatRegion(region).asFlatRegion()) {
            int x = column.x() - min.x();
            int z = column.z() - min.z();
            inside[x][z] = true;
            ground[x][z] = findGround(editSession, world, column.x(), column.z(), min.y(),
                region.getMaximumPoint().y());
        }
        long seedSetting = Math.round(parameters.get("seed"));
        long seed = seedSetting < 0 ? ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE) : seedSetting;
        CityPlan plan;
        try {
            plan = new CityPlan(inside, ground, world.getMaxY(), parameters,
                styles.stream().map(BuildingStyle::family).toList(), seed);
        } catch (IllegalArgumentException e) {
            actor.printError(TextComponent.of(e.getMessage()));
            return 0;
        }
        if (plan.estimateBlocks() > MAX_BLOCKS) {
            actor.printError(TextComponent.of(String.format(Locale.ROOT, "That would be about %,d blocks; at most %,d "
                + "can be built at once. Select a smaller area or lower the height.", plan.estimateBlocks(),
                MAX_BLOCKS)));
            return 0;
        }
        if (plan.buildings().isEmpty() && parameters.get("density") > 0) {
            actor.printError(TextComponent.of("No building fits in this selection. Make it bigger or less ragged."));
            return 0;
        }

        Map<String, Pattern> blocks = parse(materials, actor, world, session, editSession);
        List<Map<StyleRole, Pattern>> stylePatterns = new ArrayList<>();
        for (BuildingStyle style : styles) {
            stylePatterns.add(SkyscraperCommands.patterns(style, actor, world, session, editSession));
        }
        Builder builder = new Builder(editSession, BlockVector3.at(min.x(), 0, min.z()), world.getMinY(),
            world.getMaxY());
        builder.build(plan, blocks, stylePatterns);
        if (actor instanceof Player player) {
            player.findFreePosition();
        }
        actor.printInfo(TextComponent.of(String.format(Locale.ROOT,
            "Built a city with %d buildings on %d city blocks (seed %d): %,d blocks changed.",
            plan.buildings().size(), plan.blocks(), seed, builder.changed)));
        return builder.changed;
    }

    private static List<BuildingStyle> findStyles(String names) {
        if (names.equalsIgnoreCase(MIXED)) {
            return StyleLibraryHolder.get().getBuiltins();
        }
        List<BuildingStyle> styles = new ArrayList<>();
        for (String name : names.split(",", -1)) {
            styles.add(StyleLibraryHolder.get().find(name).orElseThrow(() -> new IllegalArgumentException(
                "Unknown style '" + name + "'. Use //style list to see them, or " + MIXED + " for all of them.")));
        }
        return styles;
    }

    /**
     * Pick {@code road=block} and such out of the settings.
     */
    private static List<String> takeMaterials(List<String> words, Map<String, String> materials) {
        List<String> remaining = new ArrayList<>();
        for (String word : words) {
            int eq = word.indexOf('=');
            String key = eq > 0 ? word.substring(0, eq).toLowerCase(Locale.ROOT) : "";
            // sidewalk=3 is its width, sidewalk=stone its block
            if (!materials.containsKey(key) || word.substring(eq + 1).matches("[0-9.]+")) {
                remaining.add(word);
                continue;
            }
            if (eq == word.length() - 1) {
                throw new IllegalArgumentException("Give a block for " + key + ", e.g. " + key + "="
                    + materials.get(key));
            }
            materials.put(key, word.substring(eq + 1));
        }
        return remaining;
    }

    private Map<String, Pattern> parse(Map<String, String> materials, Actor actor, World world, LocalSession session,
                                       EditSession editSession) throws InputParseException {
        ParserContext context = new ParserContext();
        context.setActor(actor);
        context.setWorld(world);
        context.setExtent(editSession);
        context.setSession(session);
        Map<String, Pattern> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : materials.entrySet()) {
            result.put(entry.getKey(), worldEdit.getPatternFactory().parseFromInput(entry.getValue(), context));
        }
        return result;
    }

    /**
     * The height of the ground or water nearest the top of the selection, looking a bit beyond it both ways.
     */
    private static int findGround(EditSession editSession, World world, int x, int z, int bottomY, int startY) {
        if (isSurface(editSession, x, startY, z)) {
            for (int y = startY + 1; y <= Math.min(world.getMaxY(), startY + GROUND_REACH); y++) {
                if (!isSurface(editSession, x, y, z)) {
                    return y - 1;
                }
            }
            return CityPlan.NO_GROUND;
        }
        for (int y = startY - 1; y >= Math.max(world.getMinY(), bottomY - GROUND_REACH); y--) {
            if (isSurface(editSession, x, y, z)) {
                return y;
            }
        }
        return CityPlan.NO_GROUND;
    }

    private static boolean isSurface(EditSession editSession, int x, int y, int z) {
        BlockState state = editSession.getBlock(BlockVector3.at(x, y, z));
        return ExtentTerrainSampler.isGround(state) || ExtentTerrainSampler.isWater(state);
    }

    /**
     * Places a planned city.
     */
    private static final class Builder {

        private static final int LAMP_HEIGHT = 4;

        private final EditSession editSession;
        private final BlockVector3 origin;
        private final int minY;
        private final int maxY;
        private final BlockState air = BlockTypes.AIR.getDefaultState();
        private int changed;

        Builder(EditSession editSession, BlockVector3 origin, int minY, int maxY) {
            this.editSession = editSession;
            this.origin = origin;
            this.minY = minY;
            this.maxY = maxY;
        }

        private void set(int x, int y, int z, Pattern pattern) throws MaxChangedBlocksException {
            if (editSession.setBlock(origin.add(x, y, z), pattern)) {
                changed++;
            }
        }

        void build(CityPlan plan, Map<String, Pattern> blocks, List<Map<StyleRole, Pattern>> styles)
                throws MaxChangedBlocksException {
            for (int x = 0; x < plan.width(); x++) {
                for (int z = 0; z < plan.length(); z++) {
                    CityPlan.Surface surface = plan.surface(x, z);
                    if (surface != null) {
                        prepare(x, plan.level(x, z), z, blocks.get(surface.name().toLowerCase(Locale.ROOT)),
                            blocks.get("base"));
                    }
                }
            }
            for (CityPlan.Spot lamp : plan.lamps()) {
                for (int i = 1; i < LAMP_HEIGHT; i++) {
                    set(lamp.x(), lamp.y() + i, lamp.z(), blocks.get("post"));
                }
                set(lamp.x(), lamp.y() + LAMP_HEIGHT, lamp.z(), blocks.get("lantern"));
            }
            Random random = new Random(plan.seed());
            for (CityPlan.Spot tree : plan.trees()) {
                plant(tree, random);
            }
            for (CityPlan.Building building : plan.buildings()) {
                place(building, styles.get(building.style()));
            }
        }

        /**
         * Lay one column: clear what stands above it and fill up to it from the ground.
         */
        private void prepare(int x, int level, int z, Pattern top, Pattern base) throws MaxChangedBlocksException {
            int clearTo = level;
            int empty = 0;
            // a hill can be higher than the trees on flat ground, so go on until there is only air
            for (int y = level + 1; y <= maxY && empty < CLEAR_ABOVE; y++) {
                if (editSession.getBlock(origin.add(x, y, z)).getBlockType().getMaterial().isAir()) {
                    empty++;
                } else {
                    empty = 0;
                    clearTo = y;
                }
            }
            int fillFrom = level;
            while (fillFrom > minY && level - fillFrom < GROUND_REACH
                && !ExtentTerrainSampler.isGround(editSession.getBlock(origin.add(x, fillFrom - 1, z)))) {
                fillFrom--;
            }
            for (int y = level + 1; y <= clearTo; y++) {
                set(x, y, z, air);
            }
            set(x, level, z, top);
            for (int y = level - 1; y >= fillFrom; y--) {
                set(x, y, z, base);
            }
        }

        private void plant(CityPlan.Spot tree, Random random) throws MaxChangedBlocksException {
            int trunk = 4 + random.nextInt(3);
            BlockState leaves = BlockTypes.OAK_LEAVES.getDefaultState();
            if (BlockTypes.OAK_LEAVES.getPropertyMap().containsKey("persistent")) {
                leaves = leaves.with(BlockTypes.OAK_LEAVES.getProperty("persistent"), true);
            }
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        int squared = dx * dx + dy * dy + dz * dz;
                        if (squared <= 5 || (squared == 6 && random.nextInt(3) == 0)) {
                            set(tree.x() + dx, tree.y() + trunk + dy + 1, tree.z() + dz, leaves);
                        }
                    }
                }
            }
            for (int i = 1; i <= trunk; i++) {
                set(tree.x(), tree.y() + i, tree.z(), BlockTypes.OAK_LOG.getDefaultState());
            }
        }

        private void place(CityPlan.Building building, Map<StyleRole, Pattern> patterns)
                throws MaxChangedBlocksException {
            MaxChangedBlocksException[] failure = new MaxChangedBlocksException[1];
            building.skyscraper().generate(new Skyscraper.Sink() {
                @Override
                public void block(int x, int y, int z, StyleRole role) {
                    put(x, y, z, patterns.get(role));
                }

                @Override
                public void air(int x, int y, int z) {
                    put(x, y, z, air);
                }

                private void put(int x, int y, int z, Pattern pattern) {
                    if (failure[0] != null) {
                        return;
                    }
                    BlockVector3 position = building.position(x, y, z);
                    try {
                        set(position.x(), position.y(), position.z(), pattern);
                    } catch (MaxChangedBlocksException e) {
                        failure[0] = e;
                    }
                }
            });
            if (failure[0] != null) {
                throw failure[0];
            }
        }
    }
}
