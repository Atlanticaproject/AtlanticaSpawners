package ru.atlantica.spawners.config;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.List;

public record ContractDefinition(
        EntityType type,
        String display,
        Material icon,
        int kill,
        int collect,
        Material collectMaterial,
        int mine,
        Material mineMaterial,
        int place,
        Material placeMaterial,
        int breakBlocks,
        Material breakMaterial,
        List<String> rewards
) {

    public boolean hasKill() {
        return kill > 0;
    }

    public boolean hasCollect() {
        return collect > 0 && collectMaterial != null;
    }

    public boolean hasMine() {
        return mine > 0 && mineMaterial != null;
    }

    public boolean hasPlace() {
        return place > 0 && placeMaterial != null;
    }

    public boolean hasBreak() {
        return breakBlocks > 0 && breakMaterial != null;
    }

    public int totalTasks() {
        int total = 0;
        if (hasKill()) total++;
        if (hasCollect()) total++;
        if (hasMine()) total++;
        if (hasPlace()) total++;
        if (hasBreak()) total++;
        return total;
    }

    public int doneTasks(int kill, int collect, int mine, int place, int breakBlocks) {
        int done = 0;
        if (hasKill() && kill >= this.kill) done++;
        if (hasCollect() && collect >= this.collect) done++;
        if (hasMine() && mine >= this.mine) done++;
        if (hasPlace() && place >= this.place) done++;
        if (hasBreak() && breakBlocks >= this.breakBlocks) done++;
        return done;
    }
}
