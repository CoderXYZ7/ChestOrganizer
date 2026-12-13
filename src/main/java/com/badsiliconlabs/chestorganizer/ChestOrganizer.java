package com.badsiliconlabs.chestorganizer;

import com.badsiliconlabs.chestorganizer.category.CategoryRules;
import com.badsiliconlabs.chestorganizer.category.ItemCategorizer;
import com.badsiliconlabs.chestorganizer.client.ClientHooks;
import com.badsiliconlabs.chestorganizer.command.SorterCommand;
import com.badsiliconlabs.chestorganizer.job.JobManager;
import com.badsiliconlabs.chestorganizer.network.Network;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.List;

@Mod(ChestOrganizer.MODID)
public class ChestOrganizer {
    public static final String MODID = "chestorganizer";
    private static final Logger LOGGER = LogUtils.getLogger();

    public ChestOrganizer(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modBus.addListener(Network::register);

        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> SorterCommand.register(e.getDispatcher(), e.getBuildContext()));
        NeoForge.EVENT_BUS.addListener(JobManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(JobManager::onLogout);
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent e) -> reloadRules());
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> ItemCategorizer.clearCache());

        if (FMLEnvironment.dist.isClient())
            NeoForge.EVENT_BUS.addListener(ClientHooks::onLoggingIn);
    }

    public static Path rulesFile() {
        return FMLPaths.CONFIGDIR.get().resolve(MODID).resolve("categories.json");
    }

    /** Reads the user's category rules; returns the problems found (also logged). */
    public static List<String> reloadRules() {
        CategoryRules.LoadResult result = CategoryRules.load(rulesFile());
        ItemCategorizer.setUserRules(result.rules());
        result.problems().forEach(p -> LOGGER.warn("Category rules: {}", p));
        LOGGER.info("Loaded {} category rules from {}", result.rules().size(), rulesFile());
        return result.problems();
    }
}
