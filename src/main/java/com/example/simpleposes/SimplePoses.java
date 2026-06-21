package com.example.simpleposes;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public final class SimplePoses extends JavaPlugin {

    private SitManager sitManager;
    private CrawlManager crawlManager;

    @Override
    public void onEnable() {
        sitManager = new SitManager(this);
        crawlManager = new CrawlManager(this);

        // Register event listeners
        getServer().getPluginManager().registerEvents(sitManager, this);
        getServer().getPluginManager().registerEvents(crawlManager, this);

        // Register commands
        registerCmd("sit", (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("Only players can use this command.", NamedTextColor.RED));
                return true;
            }
            sitManager.toggleSit(player);
            return true;
        });

        registerCmd("crawl", (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Component.text("Only players can use this command.", NamedTextColor.RED));
                return true;
            }
            crawlManager.toggleCrawl(player);
            return true;
        });

        getSLF4JLogger().info("SimplePoses enabled.");
    }

    @Override
    public void onDisable() {
        // Clean up all sitting armor stands on shutdown
        if (sitManager != null) sitManager.cleanup();
        // Remove all crawl states
        if (crawlManager != null) crawlManager.cleanup();
        getSLF4JLogger().info("SimplePoses disabled.");
    }

    private void registerCmd(String name, CommandExecutor executor) {
        var cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor(executor);
        } else {
            getSLF4JLogger().error("Command '{}' not found in plugin.yml!", name);
        }
    }
}
