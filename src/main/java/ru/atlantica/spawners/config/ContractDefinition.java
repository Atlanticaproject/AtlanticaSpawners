package ru.atlantica.spawners.config;

import org.bukkit.entity.EntityType;

import java.util.List;

public record ContractDefinition(
        EntityType type,
        String display,
        int kill,
        int collect,
        org.bukkit.Material collectMaterial,
        int mine,
        org.bukkit.Material mineMaterial,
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

    public int totalTasks() {
        int total = 0;
        if (hasKill()) total++;
        if (hasCollect()) total++;
        if (hasMine()) total++;
        return total;
    }
}
