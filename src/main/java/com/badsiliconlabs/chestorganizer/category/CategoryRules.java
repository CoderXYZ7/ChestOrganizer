package com.badsiliconlabs.chestorganizer.category;

import com.badsiliconlabs.chestorganizer.core.Category;
import com.badsiliconlabs.chestorganizer.core.MatchSpec;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The user's own category rules, kept in {@code config/chestorganizer/categories.json}.
 * They are checked before the built-in classification, first match wins.
 */
public final class CategoryRules {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public record Rule(MatchSpec match, String category) {
    }

    /** Result of a load: the rules that were understood and one line per problem. */
    public record LoadResult(List<Rule> rules, List<String> problems) {
    }

    private CategoryRules() {
    }

    public static LoadResult load(Path file) {
        List<String> problems = new ArrayList<>();
        if (!Files.exists(file)) {
            writeDefault(file);
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = GSON.fromJson(reader, JsonObject.class);
            return new LoadResult(parse(root, problems), problems);
        } catch (Exception e) {
            problems.add("Could not read " + file.getFileName() + ": " + e.getMessage());
            LOGGER.warn("Could not read category rules from {}", file, e);
            return new LoadResult(List.of(), problems);
        }
    }

    static List<Rule> parse(JsonObject root, List<String> problems) {
        List<Rule> rules = new ArrayList<>();
        if (root == null || !root.has("rules") || !root.get("rules").isJsonArray()) {
            problems.add("The file has no \"rules\" list.");
            return rules;
        }
        JsonArray array = root.getAsJsonArray("rules");
        for (int i = 0; i < array.size(); i++) {
            JsonElement el = array.get(i);
            try {
                JsonObject o = el.getAsJsonObject();
                String match = o.get("match").getAsString();
                String category = Category.normalize(o.get("category").getAsString());
                rules.add(new Rule(MatchSpec.parse(match), category));
            } catch (Exception e) {
                problems.add("Rule #" + (i + 1) + " skipped: " + (e.getMessage() == null ? "needs \"match\" and \"category\"" : e.getMessage()));
            }
        }
        return rules;
    }

    private static void writeDefault(Path file) {
        JsonObject root = new JsonObject();
        JsonArray help = new JsonArray();
        help.add("Your own category rules. They are checked in order before the built-in ones; the first match wins.");
        help.add("match: '#namespace:tag' (item tag), '@modid' (every item of a mod), 'namespace:item' (one item),");
        help.add("       'namespace:*_slab' (wildcards) or '/regex/' (regular expression on the item id).");
        help.add("category: a path such as 'decoration/lighting'. Categories that share the first part are shelved next to each other.");
        help.add("Hold an item and run '/sorter category' to see where it goes. Run '/sorter reload' after editing this file.");
        root.add("_help", help);

        JsonArray rules = new JsonArray();
        rules.add(rule("minecraft:torch", "decoration/lighting"));
        rules.add(rule("minecraft:soul_torch", "decoration/lighting"));
        rules.add(rule("minecraft:lantern", "decoration/lighting"));
        rules.add(rule("minecraft:soul_lantern", "decoration/lighting"));
        rules.add(rule("#minecraft:candles", "decoration/lighting"));
        root.add("rules", rules);

        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
            }
        } catch (IOException e) {
            LOGGER.warn("Could not write default category rules to {}", file, e);
        }
    }

    private static JsonObject rule(String match, String category) {
        JsonObject o = new JsonObject();
        o.addProperty("match", match);
        o.addProperty("category", category);
        return o;
    }
}
