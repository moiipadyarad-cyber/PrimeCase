package ru.primex.primecase;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;

public class PrimeCase extends JavaPlugin implements CommandExecutor, Listener {

    private final NamespacedKey keyTag = new NamespacedKey(this, "case_id");
    private final Set<String> activeCases = new HashSet<>();
    private final List<String> rarityOrder = Arrays.asList("common", "rare", "epic", "legendary", "mythic");

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Objects.requireNonNull(getCommand("pcase")).setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
    }

    private Component color(String text) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
    }

    private String locToString(Location loc) {
        return loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!sender.hasPermission("primecase.admin")) {
            sender.sendMessage(color("&cУ вас нет прав!"));
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(color("&b/pcase create <кейс> &7| &b/pcase remove &7| &b/pcase give <игрок> <кейс> <кол-во> &7| &b/pcase reload"));
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "reload" -> {
                reloadConfig();
                sender.sendMessage(color("&aКонфиг PrimeCase перезагружен!"));
            }
            case "create" -> {
                if (!(sender instanceof Player p) || args.length < 2) return true;
                String caseId = args[1].toLowerCase();
                if (!getConfig().contains("cases." + caseId)) {
                    p.sendMessage(color("&cКейс &e" + caseId + " &cне найден в config.yml!"));
                    return true;
                }
                Block target = p.getTargetBlockExact(6);
                if (target == null) {
                    p.sendMessage(color("&cПосмотрите на блок в пределах 6 блоков!"));
                    return true;
                }
                getConfig().set("locations." + locToString(target.getLocation()), caseId);
                saveConfig();
                p.sendMessage(color("&aКейс &b" + caseId + " &aпривязан к блоку!"));
            }
            case "remove" -> {
                if (!(sender instanceof Player p)) return true;
                Block target = p.getTargetBlockExact(6);
                if (target == null) return true;
                String key = locToString(target.getLocation());
                if (getConfig().contains("locations." + key)) {
                    getConfig().set("locations." + key, null);
                    saveConfig();
                    p.sendMessage(color("&aПривязка кейса удалена!"));
                }
            }
            case "give" -> {
                if (args.length < 4) return true;
                Player target = Bukkit.getPlayer(args[1]);
                String caseId = args[2].toLowerCase();
                int amount = Integer.parseInt(args[3]);
                if (target == null || !getConfig().contains("cases." + caseId)) return true;
                target.getInventory().addItem(createKey(caseId, amount));
                sender.sendMessage(color("&aВыдано &e" + amount + " &aключей от кейса &b" + caseId));
            }
        }
        return true;
    }

    private ItemStack createKey(String caseId, int amount) {
        String matName = getConfig().getString("cases." + caseId + ".key-material", "TRIPWIRE_HOOK");
        ItemStack item = new ItemStack(Material.valueOf(matName), amount);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(color(getConfig().getString("cases." + caseId + ".key-name", "&bКлюч")));

        int modelData = getConfig().getInt("cases." + caseId + ".key-model-data", 0);
        if (modelData > 0) {
            meta.setCustomModelData(modelData);
        }

        List<Component> lore = new ArrayList<>();
        for (String line : getConfig().getStringList("cases." + caseId + ".key-lore")) {
            lore.add(color(line));
        }
        meta.lore(lore);
        meta.getPersistentDataContainer().set(keyTag, PersistentDataType.STRING, caseId);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createHead(String base64) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (base64 == null || base64.isEmpty()) return head;
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID());
        profile.setProperty(new ProfileProperty("textures", base64));
        meta.setPlayerProfile(profile);
        head.setItemMeta(meta);
        return head;
    }

    private TextDisplay spawnLabel(Location loc, Component text, float scale) {
        TextDisplay td = (TextDisplay) loc.getWorld().spawnEntity(loc, EntityType.TEXT_DISPLAY);
        td.text(text);
        td.setBillboard(Display.Billboard.CENTER);
        td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        td.setShadowed(true);
        td.setTransformation(new Transformation(
                new Vector3f(0, 0, 0),
                new AxisAngle4f(0, 0, 0, 1),
                new Vector3f(scale, scale, scale),
                new AxisAngle4f(0, 0, 0, 1)
        ));
        return td;
    }

    @EventHandler
    public void onArmorStandInteract(PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof ArmorStand stand && stand.getScoreboardTags().contains("primecase_anim")) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onCaseOpen(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        String locKey = locToString(e.getClickedBlock().getLocation());
        if (!getConfig().contains("locations." + locKey)) return;

        e.setCancelled(true);
        Player p = e.getPlayer();
        String caseId = getConfig().getString("locations." + locKey);

        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!hand.hasItemMeta() || !caseId.equals(hand.getItemMeta().getPersistentDataContainer().get(keyTag, PersistentDataType.STRING))) {
            p.sendMessage(color("&cВозьмите в руку специальный ключ для открытия этого кейса!"));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        if (activeCases.contains(locKey)) {
            p.sendMessage(color("&cЭтот кейс уже открывается! Подождите немного."));
            return;
        }

        hand.setAmount(hand.getAmount() - 1);
        activeCases.add(locKey);
        startAnimation(p, e.getClickedBlock().getLocation().add(0.5, 0, 0.5), locKey, caseId);
    }

    private void startAnimation(Player p, Location center, String locKey, String caseId) {
        float yaw = p.getLocation().getYaw();
        int cardinal = Math.round(yaw / 90f) & 3;
        // cardinal: 0 = Юг (+Z), 1 = Запад (-X), 2 = Север (-Z), 3 = Восток (+X)
        double rightX = (cardinal == 0) ? -1 : (cardinal == 2) ? 1 : 0;
        double rightZ = (cardinal == 1) ? -1 : (cardinal == 3) ? 1 : 0;
        float facePlayerYaw = (cardinal * 90f) + 180f;

        List<ArmorStand> heads = new ArrayList<>();
        List<TextDisplay> labels = new ArrayList<>();
        Location[] headTopLocs = new Location[5];

        for (int i = 0; i < 5; i++) {
            double offset = (i - 2) * 1.05;
            double archY = (i == 2) ? -0.35 : -0.5;
            Location standLoc = center.clone().add(rightX * offset, archY, rightZ * offset);
            standLoc.setYaw(facePlayerYaw);

            String rarityKey = rarityOrder.get(i);
            String rName = getConfig().getString("cases." + caseId + ".rarities." + rarityKey + ".name", rarityKey);
            String tex = getConfig().getString("cases." + caseId + ".rarities." + rarityKey + ".head-texture", "");

            ArmorStand as = (ArmorStand) center.getWorld().spawnEntity(standLoc, EntityType.ARMOR_STAND);
            as.setInvisible(true);
            as.setGravity(false);
            as.setMarker(true);
            as.addScoreboardTag("primecase_anim");
            as.getEquipment().setHelmet(createHead(tex));
            heads.add(as);

            // Реальная координата макушки головы (у стойки она на +1.95 выше ног)
            Location top = standLoc.clone().add(0, 1.95, 0);
            headTopLocs[i] = top;

            // Аккуратная маленькая надпись строго НАД головой
            TextDisplay label = spawnLabel(top.clone().add(0, 0.18, 0), color(rName), 0.65f);
            labels.add(label);
        }

        // Указатель-стрелка строго НАД надписями
        TextDisplay pointer = spawnLabel(headTopLocs[0].clone().add(0, 0.45, 0), color("&b&l▼"), 0.95f);

        int winnerIndex = pickRarityIndex(caseId);

        new BukkitRunnable() {
            int step = 0;
            int current = 0;
            int dir = 1;
            int delayCounter = 0;
            int currentDelay = 2;

            @Override
            public void run() {
                if (delayCounter++ < currentDelay) return;
                delayCounter = 0;

                if (step > 16) currentDelay = 4;
                if (step > 24) currentDelay = 7;

                current += dir;
                if (current >= 4) { current = 4; dir = -1; }
                if (current <= 0) { current = 0; dir = 1; }

                pointer.teleport(headTopLocs[current].clone().add(0, 0.45, 0));
                center.getWorld().playSound(center, Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.5f);
                step++;

                if (step >= 30 && current == winnerIndex) {
                    this.cancel();
                    pointer.teleport(headTopLocs[winnerIndex].clone().add(0, 0.45, 0));
                    finishAnimation(p, center, locKey, caseId, rarityOrder.get(winnerIndex), winnerIndex, heads, labels, pointer);
                }
            }
        }.runTaskTimer(this, 5L, 1L);
    }

    private int pickRarityIndex(String caseId) {
        int total = 0;
        int[] weights = new int[5];
        for (int i = 0; i < 5; i++) {
            weights[i] = getConfig().getInt("cases." + caseId + ".rarities." + rarityOrder.get(i) + ".chance", 20);
            total += weights[i];
        }
        int r = new Random().nextInt(Math.max(1, total));
        int acc = 0;
        for (int i = 0; i < 5; i++) {
            acc += weights[i];
            if (r < acc) return i;
        }
        return 0;
    }

    private void finishAnimation(Player p, Location center, String locKey, String caseId, String rarityKey, int winnerIndex, List<ArmorStand> heads, List<TextDisplay> labels, TextDisplay pointer) {
        pointer.text(color("&a&l▼"));

        for (int i = 0; i < heads.size(); i++) {
            if (i == winnerIndex) {
                heads.get(i).teleport(heads.get(i).getLocation().add(0, 0.4, 0));
                labels.get(i).teleport(labels.get(i).getLocation().add(0, 0.4, 0));
            } else {
                heads.get(i).remove();
                labels.get(i).remove();
            }
        }
        pointer.remove();

        center.getWorld().playSound(center, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        Firework fw = (Firework) center.getWorld().spawnEntity(center.clone().add(0, 1.5, 0), EntityType.FIREWORK_ROCKET);
        FireworkMeta fm = fw.getFireworkMeta();
        fm.addEffect(FireworkEffect.builder().withColor(Color.AQUA, Color.WHITE).with(FireworkEffect.Type.BALL).build());
        fm.setPower(0);
        fw.setFireworkMeta(fm);

        List<Map<?, ?>> rewardsList = getConfig().getMapList("cases." + caseId + ".rarities." + rarityKey + ".rewards");
        if (!rewardsList.isEmpty()) {
            Map<?, ?> chosen = rewardsList.get(new Random().nextInt(rewardsList.size()));
            String rewardName = String.valueOf(chosen.get("name"));
            List<?> cmds = (List<?>) chosen.get("commands");
            if (cmds != null) {
                for (Object c : cmds) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), String.valueOf(c).replace("%player%", p.getName()));
                }
            }
            p.sendMessage(color("&b&lКЕЙСЫ &8| &fВам выпало: " + rewardName + "&f!"));
        }

        Bukkit.getScheduler().runTaskLater(this, () -> {
            heads.get(winnerIndex).remove();
            labels.get(winnerIndex).remove();
            activeCases.remove(locKey);
        }, 45L);
    }
}
