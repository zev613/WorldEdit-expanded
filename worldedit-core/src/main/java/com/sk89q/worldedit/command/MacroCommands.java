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

import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.command.argument.HintedArguments;
import com.sk89q.worldedit.command.util.CommandPermissions;
import com.sk89q.worldedit.command.util.CommandPermissionsConditionGenerator;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.internal.util.LogManagerCompat;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.session.macro.MacroPlayer;
import com.sk89q.worldedit.session.macro.MacroRecording;
import com.sk89q.worldedit.session.macro.MacroStore;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.event.ClickEvent;
import com.sk89q.worldedit.util.formatting.text.event.HoverEvent;
import com.sk89q.worldedit.util.formatting.text.format.TextColor;
import org.apache.logging.log4j.Logger;
import org.enginehub.piston.annotation.Command;
import org.enginehub.piston.annotation.CommandContainer;
import org.enginehub.piston.annotation.param.Arg;
import org.enginehub.piston.annotation.param.Switch;

import java.io.IOException;
import java.util.List;

import static com.google.common.base.Preconditions.checkNotNull;

/**
 * Records commands and plays them again.
 */
@CommandContainer(superTypes = CommandPermissionsConditionGenerator.Registration.class)
public class MacroCommands {

    private static final Logger LOGGER = LogManagerCompat.getLogger();

    private final WorldEdit worldEdit;

    /**
     * Create a new instance.
     *
     * @param worldEdit reference to WorldEdit
     */
    public MacroCommands(WorldEdit worldEdit) {
        checkNotNull(worldEdit);
        this.worldEdit = worldEdit;
    }

    private MacroStore store() {
        return new MacroStore(worldEdit.getWorkingDirectoryPath(MacroStore.FOLDER));
    }

    /**
     * Something to do with a macro's file.
     */
    @FunctionalInterface
    private interface FileAction {
        void run(String name) throws IOException;
    }

    private static void withName(Actor actor, String typed, FileAction action) {
        try {
            action.run(MacroStore.normalize(typed));
        } catch (IllegalArgumentException e) {
            actor.printError(TextComponent.of(e.getMessage()));
        } catch (IOException e) {
            LOGGER.warn("Failed to read or write a macro", e);
            actor.printError(TextComponent.of("The macro's file could not be read or written. See the console."));
        }
    }

    private static String count(int commands) {
        return commands + (commands == 1 ? " command" : " commands");
    }

    private static void printUnknown(Actor actor, String name) {
        actor.printError(TextComponent.of("You have no macro called '" + name + "'. Use //macro list to see them."));
    }

    @Command(
        name = "record",
        aliases = { "rec", "start" },
        desc = "Start recording the WorldEdit commands you use",
        descFooter = "Run your commands as usual, then use //macro stop. Commands that fail, and edits you undo, are left "
            + "out. //pos1, //pos2, //hpos1 and //hpos2 are kept relative to where you stand now. Brush strokes and "
            + "wand clicks are not recorded."
    )
    @CommandPermissions("worldedit.macro")
    public void record(Actor actor, LocalSession session,
                       @Arg(desc = "The name for the macro")
                           HintedArguments.MacroName macro,
                       @Switch(name = 'o', desc = "Overwrite a macro that has this name")
                           boolean overwrite) {
        withName(actor, macro.value(), name -> {
            if (session.getMacroRecording() != null) {
                actor.printError(TextComponent.of("You are already recording '" + session.getMacroRecording().getName()
                    + "'. Use //macro stop or //macro cancel first."));
                return;
            }
            if (!overwrite && store().exists(actor.getUniqueId(), name)) {
                actor.printError(TextComponent.of("You already have a macro called '" + name
                    + "'. Add -o to overwrite it."));
                return;
            }
            BlockVector3 origin = actor instanceof Player player
                ? player.getLocation().toVector().toBlockPoint() : null;
            session.setMacroRecording(new MacroRecording(name, origin));
            actor.printInfo(TextComponent.of("Recording '" + name + "'. Use your commands from this spot, then "
                + "//macro stop to save it or //macro cancel to drop it."));
        });
    }

    @Command(
        name = "stop",
        aliases = { "save", "end" },
        desc = "Stop recording and save the macro"
    )
    @CommandPermissions("worldedit.macro")
    public void stop(Actor actor, LocalSession session) {
        MacroRecording recording = session.getMacroRecording();
        if (recording == null) {
            actor.printError(TextComponent.of("You are not recording. Start with //macro record <name>."));
            return;
        }
        List<String> commands = recording.getCommands();
        if (commands.isEmpty()) {
            session.setMacroRecording(null);
            actor.printError(TextComponent.of("Nothing was recorded, so '" + recording.getName() + "' was not saved."));
            return;
        }
        withName(actor, recording.getName(), name -> {
            store().save(actor.getUniqueId(), name, commands);
            session.setMacroRecording(null);
            actor.printInfo(TextComponent.of("Saved '" + name + "' (" + count(commands.size()) + "). Use ")
                .append(playLink(name)).append(TextComponent.of(" to run it where you stand.")));
            if (recording.isFull()) {
                actor.printInfo(TextComponent.of("It only has the first " + MacroStore.MAX_COMMANDS
                    + " commands; a macro can't be longer."));
            }
            if (recording.hasMoved()) {
                actor.printInfo(TextComponent.of("You moved while recording. When the macro is played, every command "
                    + "runs from one spot, so the result may look different."));
            }
        });
    }

    @Command(
        name = "cancel",
        desc = "Stop recording without saving"
    )
    @CommandPermissions("worldedit.macro")
    public void cancel(Actor actor, LocalSession session) {
        MacroRecording recording = session.getMacroRecording();
        if (recording == null) {
            actor.printError(TextComponent.of("You are not recording."));
            return;
        }
        session.setMacroRecording(null);
        actor.printInfo(TextComponent.of("Dropped the recording of '" + recording.getName()
            + "'. What you built stays."));
    }

    @Command(
        name = "play",
        aliases = { "run" },
        desc = "Run a macro's commands from where you stand",
        descFooter = "It stops at the first command that fails. You need the permissions of the commands in it."
    )
    @CommandPermissions("worldedit.macro")
    public void play(Actor actor, LocalSession session,
                     @Arg(desc = "The macro")
                         HintedArguments.MacroName macro,
                     @Arg(desc = "How many times to run it", def = "1")
                         int times) {
        withName(actor, macro.value(), name -> {
            List<String> commands = store().load(actor.getUniqueId(), name);
            if (commands == null) {
                printUnknown(actor, name);
                return;
            }
            if (commands.isEmpty()) {
                actor.printError(TextComponent.of("'" + name + "' has no commands."));
                return;
            }
            if (times < 1 || (long) times * commands.size() > MacroPlayer.MAX_COMMANDS) {
                actor.printError(TextComponent.of("You can run '" + name + "' 1 to "
                    + Math.max(1, MacroPlayer.MAX_COMMANDS / commands.size()) + " times at once."));
                return;
            }
            new MacroPlayer(actor, session).play(name, commands, times);
        });
    }

    @Command(
        name = "list",
        aliases = { "ls" },
        desc = "List your macros"
    )
    @CommandPermissions("worldedit.macro")
    public void list(Actor actor, LocalSession session) {
        List<String> names = store().list(actor.getUniqueId());
        if (session.getMacroRecording() != null) {
            actor.printInfo(TextComponent.of("Recording '" + session.getMacroRecording().getName() + "' ("
                + count(session.getMacroRecording().getCommands().size()) + " so far)."));
        }
        if (names.isEmpty()) {
            actor.printInfo(TextComponent.of("You have no macros yet. Record one with //macro record <name>."));
            return;
        }
        actor.printInfo(TextComponent.of("Your macros (" + names.size() + "; click one to play it):"));
        for (String name : names) {
            actor.print(TextComponent.of(" ").append(playLink(name))
                .append(TextComponent.of(" [info]", TextColor.AQUA)
                    .clickEvent(ClickEvent.runCommand("//macro info " + name))
                    .hoverEvent(HoverEvent.showText(TextComponent.of("Show its commands")))));
        }
    }

    private static TextComponent playLink(String name) {
        return TextComponent.of("//macro play " + name, TextColor.YELLOW)
            .clickEvent(ClickEvent.suggestCommand("//macro play " + name))
            .hoverEvent(HoverEvent.showText(TextComponent.of("Click to play it")));
    }

    @Command(
        name = "info",
        aliases = { "show" },
        desc = "Show the commands in a macro"
    )
    @CommandPermissions("worldedit.macro")
    public void info(Actor actor,
                     @Arg(desc = "The macro")
                         HintedArguments.MacroName macro) {
        withName(actor, macro.value(), name -> {
            List<String> commands = store().load(actor.getUniqueId(), name);
            if (commands == null) {
                printUnknown(actor, name);
                return;
            }
            actor.printInfo(TextComponent.of("'" + name + "' has " + count(commands.size()) + ":"));
            for (int i = 0; i < commands.size(); i++) {
                actor.print(TextComponent.of(" " + (i + 1) + ". " + commands.get(i), TextColor.GRAY));
            }
        });
    }

    @Command(
        name = "delete",
        aliases = { "remove", "del" },
        desc = "Delete a macro"
    )
    @CommandPermissions("worldedit.macro")
    public void delete(Actor actor,
                       @Arg(desc = "The macro")
                           HintedArguments.MacroName macro) {
        withName(actor, macro.value(), name -> {
            if (store().delete(actor.getUniqueId(), name)) {
                actor.printInfo(TextComponent.of("Deleted the macro '" + name + "'."));
            } else {
                printUnknown(actor, name);
            }
        });
    }
}
