package com.meli.armarios;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;

// Posiciones de los armarios (parte inferior) por dimensión: sin armor stands ni búsquedas
public class ArmarioData extends SavedData {
    final Set<Long> all = new HashSet<>();
    final Set<Long> used = new HashSet<>();
    boolean interact = true;

    static ArmarioData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(ArmarioData::load, ArmarioData::new, "armarios");
    }

    private static ArmarioData load(CompoundTag tag) {
        ArmarioData d = new ArmarioData();
        for (long l : tag.getLongArray("all")) d.all.add(l);
        for (long l : tag.getLongArray("used")) d.used.add(l);
        d.interact = tag.getBoolean("interact");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLongArray("all", all.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray("used", used.stream().mapToLong(Long::longValue).toArray());
        tag.putBoolean("interact", interact);
        return tag;
    }
}
