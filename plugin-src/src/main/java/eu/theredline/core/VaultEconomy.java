package eu.theredline.core;

import net.milkbowl.vault.economy.AbstractEconomy;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;

import java.util.List;
import java.util.UUID;

/**
 * Our coins as the server's Vault economy, so other plugins (the Vegas casino games) bet and pay out real coins.
 * Whole coins only: amounts are rounded. No banks. The only class that touches Vault, loaded only when it is installed.
 */
final class VaultEconomy extends AbstractEconomy {
    private final RedlineCore plugin;

    private VaultEconomy(RedlineCore plugin) {
        this.plugin = plugin;
    }

    /** Registers the economy (RedlineCore loads before Vegas, so Vegas finds it when it starts). */
    static void register(RedlineCore plugin) {
        Bukkit.getServicesManager().register(Economy.class, new VaultEconomy(plugin), plugin, ServicePriority.Highest);
        plugin.getLogger().info("Vault economy: RLGMNG coins");
    }

    private PlayerData data(UUID id) {
        Player online = Bukkit.getPlayer(id);
        return online != null ? plugin.data(online) : plugin.dataStore().peek(id);
    }

    private PlayerData data(String name) {
        UUID id = name == null ? null : plugin.dataStore().find(name);
        return id == null ? null : data(id);
    }

    private void changed(UUID id) {
        plugin.dataStore().markDirty();
        Player p = id == null ? null : Bukkit.getPlayer(id);
        if (p == null) return;
        if (Bukkit.isPrimaryThread()) plugin.lobby().refreshSidebar(p);
        else Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) plugin.lobby().refreshSidebar(p); });
    }

    private EconomyResponse withdraw(UUID id, PlayerData d, double amount) {
        long amt = Math.round(amount);
        if (d == null) return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "No account");
        if (amt < 0) return new EconomyResponse(0, d.coins, EconomyResponse.ResponseType.FAILURE, "Negative amount");
        synchronized (d) {
            if (d.coins < amt) return new EconomyResponse(0, d.coins, EconomyResponse.ResponseType.FAILURE, "Not enough coins");
            d.coins -= amt;
        }
        changed(id);
        return new EconomyResponse(amt, d.coins, EconomyResponse.ResponseType.SUCCESS, null);
    }

    private EconomyResponse deposit(UUID id, PlayerData d, double amount) {
        long amt = Math.round(amount);
        if (d == null) return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "No account");
        if (amt < 0) return new EconomyResponse(0, d.coins, EconomyResponse.ResponseType.FAILURE, "Negative amount");
        synchronized (d) {
            d.coins += amt;
        }
        changed(id);
        return new EconomyResponse(amt, d.coins, EconomyResponse.ResponseType.SUCCESS, null);
    }

    // ---------------------------------------------------------------- by player (what Vegas uses)

    @Override public boolean hasAccount(OfflinePlayer p) { return data(p.getUniqueId()) != null; }
    @Override public boolean hasAccount(OfflinePlayer p, String world) { return hasAccount(p); }
    @Override public double getBalance(OfflinePlayer p) { PlayerData d = data(p.getUniqueId()); return d == null ? 0 : d.coins; }
    @Override public double getBalance(OfflinePlayer p, String world) { return getBalance(p); }
    @Override public boolean has(OfflinePlayer p, double amount) { return getBalance(p) >= Math.round(amount); }
    @Override public boolean has(OfflinePlayer p, String world, double amount) { return has(p, amount); }
    @Override public EconomyResponse withdrawPlayer(OfflinePlayer p, double amount) { return withdraw(p.getUniqueId(), data(p.getUniqueId()), amount); }
    @Override public EconomyResponse withdrawPlayer(OfflinePlayer p, String world, double amount) { return withdrawPlayer(p, amount); }
    @Override public EconomyResponse depositPlayer(OfflinePlayer p, double amount) { return deposit(p.getUniqueId(), data(p.getUniqueId()), amount); }
    @Override public EconomyResponse depositPlayer(OfflinePlayer p, String world, double amount) { return depositPlayer(p, amount); }
    @Override public boolean createPlayerAccount(OfflinePlayer p) { return hasAccount(p); }
    @Override public boolean createPlayerAccount(OfflinePlayer p, String world) { return hasAccount(p); }

    // ---------------------------------------------------------------- by name (old plugins)

    @Override public boolean hasAccount(String name) { return data(name) != null; }
    @Override public boolean hasAccount(String name, String world) { return hasAccount(name); }
    @Override public double getBalance(String name) { PlayerData d = data(name); return d == null ? 0 : d.coins; }
    @Override public double getBalance(String name, String world) { return getBalance(name); }
    @Override public boolean has(String name, double amount) { return getBalance(name) >= Math.round(amount); }
    @Override public boolean has(String name, String world, double amount) { return has(name, amount); }
    @Override public EconomyResponse withdrawPlayer(String name, double amount) { return withdraw(plugin.dataStore().find(name), data(name), amount); }
    @Override public EconomyResponse withdrawPlayer(String name, String world, double amount) { return withdrawPlayer(name, amount); }
    @Override public EconomyResponse depositPlayer(String name, double amount) { return deposit(plugin.dataStore().find(name), data(name), amount); }
    @Override public EconomyResponse depositPlayer(String name, String world, double amount) { return depositPlayer(name, amount); }
    @Override public boolean createPlayerAccount(String name) { return hasAccount(name); }
    @Override public boolean createPlayerAccount(String name, String world) { return hasAccount(name); }

    // ---------------------------------------------------------------- the currency, no banks

    @Override public boolean isEnabled() { return plugin.isEnabled(); }
    @Override public String getName() { return "RLGMNG"; }
    @Override public boolean hasBankSupport() { return false; }
    @Override public int fractionalDigits() { return 0; }
    @Override public String format(double amount) { return Text.fmt(Math.round(amount)) + " coins"; }
    @Override public String currencyNamePlural() { return "coins"; }
    @Override public String currencyNameSingular() { return "coin"; }

    private static EconomyResponse noBanks() {
        return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, "No banks");
    }

    @Override public EconomyResponse createBank(String name, String player) { return noBanks(); }
    @Override public EconomyResponse deleteBank(String name) { return noBanks(); }
    @Override public EconomyResponse bankBalance(String name) { return noBanks(); }
    @Override public EconomyResponse bankHas(String name, double amount) { return noBanks(); }
    @Override public EconomyResponse bankWithdraw(String name, double amount) { return noBanks(); }
    @Override public EconomyResponse bankDeposit(String name, double amount) { return noBanks(); }
    @Override public EconomyResponse isBankOwner(String name, String player) { return noBanks(); }
    @Override public EconomyResponse isBankMember(String name, String player) { return noBanks(); }
    @Override public List<String> getBanks() { return List.of(); }
}
