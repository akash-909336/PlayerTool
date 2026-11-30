package me.playertool;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.*;

public class PlayerTool extends JavaPlugin implements Listener {
    private NamespacedKey key;

    private record Button(String text, Material icon, String texture, Runnable run) {}

    private static final class Menu implements InventoryHolder {
        final List<Button> buttons;
        Inventory inv;
        Menu(List<Button> buttons) { this.buttons = buttons; }
        public Inventory getInventory() { return inv; }
    }

    @Override
    public void onEnable() {
        key = new NamespacedKey(this, "tool");
        defaults();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private boolean isTool(ItemStack i) {
        return i != null && i.hasItemMeta()
                && i.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    private void give(Player p) {
        for (ItemStack i : p.getInventory().getContents()) if (isTool(i)) return;
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        m.displayName(Component.text("Player Tool"));
        m.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(m);
        p.getInventory().addItem(item);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { give(e.getPlayer()); }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> give(p));
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !isTool(e.getItem())) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        e.setCancelled(true);
        main(e.getPlayer());
    }

    private void main(Player p) {
        open(p, "Player Menu", "Support, travel, and player features.", List.of(
            new Button("Homes...", Material.OAK_DOOR, "textures/items/door_wood", () -> homes(p)),
            new Button("Warps...", Material.COMPASS, "textures/items/compass_item",
                    () -> list(p, "Warps", "warp")),
            new Button("Teleport...", Material.ENDER_PEARL, "textures/items/ender_pearl", () -> teleport(p)),
            new Button("Deathback...", Material.SKELETON_SKULL, "textures/items/bone",
                    () -> p.performCommand("back")),
            new Button("Shop...", Material.EMERALD, "textures/items/emerald", () -> shop(p)),
            new Button("Spawn", Material.GRASS_BLOCK, "textures/blocks/grass_side_carried",
                    () -> p.performCommand("spawn")),
            new Button("My Stats", Material.BOOK, "textures/items/book_normal", () -> stats(p))));
    }

    private void shop(Player p) {
        open(p, "Shop", List.of(
            new Button("Shop", Material.EMERALD, "textures/items/emerald",
                    () -> p.performCommand("shop")),
            new Button("SellGUI", Material.GOLD_INGOT, "textures/items/gold_ingot",
                    () -> p.performCommand("sellgui")),
            back(() -> main(p))));
    }

    private void stats(Player p) {
        p.sendMessage("Playtime: " + p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 72000 + " hours");
        p.sendMessage("Deaths: " + p.getStatistic(Statistic.DEATHS));
        p.sendMessage("Mob kills: " + p.getStatistic(Statistic.MOB_KILLS));
        p.sendMessage("Player kills: " + p.getStatistic(Statistic.PLAYER_KILLS));
    }

    private Button back(Runnable to) {
        return new Button("< Back", Material.ARROW, "textures/items/arrow", to);
    }

    // Names come from the command's own tab completion
    private List<String> names(Player p, String command) {
        List<String> r = Bukkit.getCommandMap().tabComplete(p, command + " ");
        return r == null ? List.of() : r;
    }

    private List<Button> entries(Player p, String command) {
        List<Button> b = new ArrayList<>();
        for (String n : names(p, command))
            b.add(new Button(n, Material.PAPER, "textures/items/paper",
                    () -> p.performCommand(command + " " + n)));
        return b;
    }

    private void list(Player p, String title, String command) {
        List<Button> b = entries(p, command);
        b.add(back(() -> main(p)));
        open(p, title, b);
    }

    private void homes(Player p) {
        List<Button> b = new ArrayList<>();
        for (String n : names(p, "home"))
            b.add(new Button(n, Material.OAK_DOOR, "textures/items/door_wood", () -> home(p, n)));
        b.add(new Button("+ Set new home", Material.RED_BED, "textures/items/bed_red", () -> newHome(p)));
        b.add(back(() -> main(p)));
        open(p, "Homes", b);
    }

    private void home(Player p, String n) {
        open(p, n, List.of(
            new Button("Teleport", Material.ENDER_PEARL, "textures/items/ender_pearl",
                    () -> p.performCommand("home " + n)),
            new Button("Delete", Material.BARRIER, "textures/blocks/barrier",
                    () -> open(p, "Delete " + n + "?", List.of(
                        new Button("Yes, delete", Material.BARRIER, "textures/blocks/barrier",
                                () -> p.performCommand("delhome " + n)),
                        back(() -> home(p, n))))),
            back(() -> homes(p))));
    }

    // Bedrock players type a name; Java players get an automatic one
    private void newHome(Player p) {
        if (!FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId())) {
            try {
                DialogBase base = DialogBase.builder(Component.text("New home"))
                        .inputs(List.of(DialogInput.text("name", Component.text("Home name"))
                                .initial("base").build()))
                        .build();
                ActionButton create = ActionButton.create(Component.text("Create"), null, 150,
                        DialogAction.customClick((view, audience) -> {
                            String n = view.getText("name");
                            Bukkit.getScheduler().runTask(this, () -> {
                                if (n != null && n.matches("[A-Za-z0-9_]{1,16}")) p.performCommand("sethome " + n);
                                else p.sendMessage("Use only letters, numbers or _ (max 16 characters).");
                            });
                        }, ClickCallback.Options.builder().build()));
                ActionButton cancel = ActionButton.create(Component.text("Cancel"), null, 150, null);
                p.showDialog(Dialog.create(f -> f.empty().base(base)
                        .type(DialogType.multiAction(List.of(create), cancel, 1))));
            } catch (Throwable t) {
                int i = 1;
                List<String> used = names(p, "home");
                while (used.contains("home" + i)) i++;
                p.performCommand("sethome home" + i);
            }
            return;
        }
        FloodgateApi.getInstance().sendForm(p.getUniqueId(), CustomForm.builder()
                .title("New home")
                .input("Home name", "base")
                .validResultHandler(r -> {
                    String n = r.asInput(0);
                    Bukkit.getScheduler().runTask(this, () -> {
                        if (n != null && n.matches("[A-Za-z0-9_]{1,16}")) p.performCommand("sethome " + n);
                        else p.sendMessage("Use only letters, numbers or _ (max 16 characters).");
                    });
                })
                .build());
    }

    private void teleport(Player p) {
        List<Button> b = new ArrayList<>();
        b.add(new Button("Accept request", Material.LIME_DYE, "textures/items/dye_powder_lime",
                () -> p.performCommand("tpaccept")));
        b.add(new Button("Deny request", Material.RED_DYE, "textures/items/dye_powder_red",
                () -> p.performCommand("tpdeny")));
        b.add(new Button("Cancel my request", Material.BARRIER, "textures/blocks/barrier",
                () -> p.performCommand("tpacancel")));
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.equals(p) || !p.canSee(other)) continue;
            String n = other.getName();
            b.add(new Button(n, Material.PLAYER_HEAD, "textures/items/ender_pearl", () -> open(p, n, List.of(
                new Button("Go to player", Material.ENDER_PEARL, "textures/items/ender_pearl",
                        () -> p.performCommand("tpa " + n)),
                new Button("Bring player here", Material.LEAD, "textures/items/lead",
                        () -> p.performCommand("tpahere " + n)),
                back(() -> teleport(p))))));
        }
        b.add(back(() -> main(p)));
        open(p, "Teleport", b);
    }

    private void open(Player p, String title, List<Button> buttons) {
        open(p, title, null, buttons);
    }

    private void defaults() {
        FileConfiguration c = getConfig();
        c.addDefault("width", 230);
        c.addDefault("columns", 1);
        c.addDefault("close-button", "&cClose");
        c.addDefault("default-label", "&f%s");
        c.addDefault("bodies.playermenu", "&7Welcome &f%player%&7! Support, travel, and player features.");
        c.addDefault("bodies.homes", "&7Your saved homes. Click one to teleport or delete it.");
        c.addDefault("bodies.warps", "&7Server warp points.");
        c.addDefault("bodies.teleport", "&7Send teleport requests to other players.");
        c.addDefault("bodies.shop", "&7Buy and sell items.");
        c.addDefault("titles.playermenu", "&6&lPlayer Menu");
        c.addDefault("titles.homes", "&a&lHomes");
        c.addDefault("titles.warps", "&b&lWarps");
        c.addDefault("titles.teleport", "&d&lTeleport");
        c.addDefault("titles.shop", "&e&lShop");
        c.addDefault("labels.homes", "&a&l» Homes");
        c.addDefault("labels.warps", "&b&l» Warps");
        c.addDefault("labels.teleport", "&d&l» Teleport");
        c.addDefault("labels.deathback", "&c&l» Deathback");
        c.addDefault("labels.shop", "&e&l» Shop");
        c.addDefault("labels.sellgui", "&6&lSellGUI");
        c.addDefault("labels.spawn", "&2&l» Spawn");
        c.addDefault("labels.mystats", "&6&l» My Stats");
        c.addDefault("labels.back", "&7< Back");
        c.addDefault("labels.setnewhome", "&a+ Set new home");
        c.addDefault("labels.acceptrequest", "&a&lAccept request");
        c.addDefault("labels.denyrequest", "&c&lDeny request");
        c.addDefault("labels.cancelmyrequest", "&7Cancel my request");
        c.addDefault("tooltips.homes", "&7View your homes and teleport to them");
        c.addDefault("tooltips.warps", "&7Teleport to server warps");
        c.addDefault("tooltips.teleport", "&7Teleport to a player or bring them to you");
        c.addDefault("tooltips.deathback", "&7Return to your last death location");
        c.addDefault("tooltips.shop", "&7Open the shop or sell your items");
        c.addDefault("tooltips.sellgui", "&7Sell items from your inventory");
        c.addDefault("tooltips.spawn", "&7Teleport to spawn");
        c.addDefault("tooltips.mystats", "&7View your stats");
        c.options().copyDefaults(true);
        saveConfig();
    }

    private Component c(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s);
    }

    private String key(String s) {
        return s.replaceAll("[^A-Za-z0-9]", "").toLowerCase();
    }

    private Component label(Button b) {
        String fmt = getConfig().getString("labels." + key(b.text()));
        if (fmt == null) fmt = getConfig().getString("default-label", "&f%s").replace("%s", b.text());
        return c(fmt);
    }

    private Component tooltip(Button b) {
        String t = getConfig().getString("tooltips." + key(b.text()));
        return t == null ? null : c(t);
    }

    private ActionButton dlgButton(Component label, Component tip, Runnable run) {
        return ActionButton.create(label, tip, getConfig().getInt("width", 230), DialogAction.customClick(
                (view, audience) -> Bukkit.getScheduler().runTask(this, run),
                ClickCallback.Options.builder().build()));
    }

    private boolean javaDialog(Player p, String title, String body, List<Button> buttons) {
        try {
            List<ActionButton> acts = new ArrayList<>();
            for (Button b : buttons) acts.add(dlgButton(label(b), tooltip(b), b.run()));
            String t = getConfig().getString("titles." + key(title), "&6&l" + title);
            DialogBase.Builder base = DialogBase.builder(c(t));
            if (body != null) base.body(List.of(DialogBody.plainMessage(c(body))));
            ActionButton exit = ActionButton.create(c(getConfig().getString("close-button", "&cClose")),
                    null, getConfig().getInt("width", 230), null);
            int cols = Math.max(1, getConfig().getInt("columns", 1));
            Dialog d = Dialog.create(f -> f.empty().base(base.build())
                    .type(DialogType.multiAction(acts, exit, cols)));
            p.showDialog(d);
            return true;
        } catch (Throwable t) {
            getLogger().warning("Dialog failed, using chest menu: " + t);
            return false;
        }
    }

    private void open(Player p, String title, String body, List<Button> buttons) {
        if (buttons.isEmpty()) {
            p.sendMessage(title + ": nothing here yet.");
            return;
        }
        String cfgBody = getConfig().getString("bodies." + key(title));
        if (cfgBody != null) body = cfgBody;
        final String bodyText = (body == null || body.isBlank()) ? null : body.replace("%player%", p.getName());
        if (FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId())) {
            SimpleForm.Builder f = SimpleForm.builder().title(title);
            if (bodyText != null) f.content(bodyText.replaceAll("&[0-9a-fk-or]", ""));
            for (Button b : buttons) f.button(b.text(), FormImage.Type.PATH, b.texture());
            f.validResultHandler(r -> Bukkit.getScheduler().runTask(this,
                    () -> buttons.get(r.clickedButtonId()).run().run()));
            FloodgateApi.getInstance().sendForm(p.getUniqueId(), f.build());
            return;
        }
        if (javaDialog(p, title, bodyText, buttons)) return;
        List<Button> shown = buttons.subList(0, Math.min(54, buttons.size()));
        Menu menu = new Menu(shown);
        menu.inv = Bukkit.createInventory(menu, ((shown.size() + 8) / 9) * 9, Component.text(title));
        for (int i = 0; i < shown.size(); i++) {
            ItemStack item = new ItemStack(shown.get(i).icon());
            ItemMeta m = item.getItemMeta();
            m.displayName(Component.text(shown.get(i).text()));
            item.setItemMeta(m);
            menu.inv.setItem(i, item);
        }
        p.openInventory(menu.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= menu.buttons.size()) return;
        Bukkit.getScheduler().runTask(this, () -> {
            e.getWhoClicked().closeInventory();
            menu.buttons.get(slot).run().run();
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isTool(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent e) {
        e.getDrops().removeIf(this::isTool);
    }
}
