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

package com.sk89q.worldedit.extension.platform;

import com.sk89q.worldedit.EditSession;

import java.util.List;
import java.util.concurrent.Future;
import javax.annotation.Nullable;

/**
 * What a command did.
 *
 * @param failed whether it stopped with an error, or printed one without changing anything
 * @param edit the edit it added to the undo history, if any
 * @param tasks what it started in the background; they give whether they worked
 */
public record CommandOutcome(boolean failed, @Nullable EditSession edit, List<Future<Boolean>> tasks) {

    public CommandOutcome {
        tasks = List.copyOf(tasks);
    }
}
