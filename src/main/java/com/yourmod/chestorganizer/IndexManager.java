package com.yourmod.chestorganizer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.core.BlockPos;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class IndexManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static void saveIndex(File gameDir, Map<String, List<BlockPos>> assignments) {
        File dataDir = new File(gameDir, "chestorganizer");
        if (!dataDir.exists()) {
            dataDir.mkdirs();
        }

        File indexFile = new File(dataDir, "chest_index.json");

        Map<String, Object> data = new HashMap<>();
        data.put("last_updated", System.currentTimeMillis());

        Map<String, List<BlockPos>> serializableAssignments = new HashMap<>(assignments);
        data.put("categories", serializableAssignments);

        try (FileWriter writer = new FileWriter(indexFile)) {
            GSON.toJson(data, writer);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
