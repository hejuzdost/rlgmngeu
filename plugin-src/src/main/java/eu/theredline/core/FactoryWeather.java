package eu.theredline.core;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.time.LocalDate;
import java.time.Month;

/**
 * Day, night and weather in Redline Factory. The day goes round (20 minutes); at night the neon, lamps and lit
 * windows shine (their textures have light_emission) and the night shift pays 25 % more - but raids are quicker
 * too. Weather changes by itself: mostly clear, sometimes rain (solar panels give nothing), now and then a
 * storm (lightning over the town; every factory puts up its lightning rods or loses its power, FactoryEvents). In
 * December rain is snow and a storm is a blizzard, in words and in what falls from the sky.
 */
final class FactoryWeather {
    enum Sky { CLEAR, RAIN, STORM }

    private final Tycoon ty;
    private Sky sky = Sky.CLEAR;
    private long until, nextBolt, nextCut;
    private Boolean wasNight;
    /** This storm hasn't struck yet. */
    private boolean firstCut;

    FactoryWeather(Tycoon ty) {
        this.ty = ty;
    }

    void start() {
        until = System.currentTimeMillis() + 8 * 60_000;
        ty.world.setStorm(false);
        ty.world.setThundering(false);
        Bukkit.getScheduler().runTaskTimer(ty.plugin, this::second, 40L, 20L);
    }

    boolean night() {
        long t = ty.world.getTime();
        return t >= 13000 && t < 23000;
    }

    boolean raining() {
        return sky != Sky.CLEAR;
    }

    boolean storm() {
        return sky == Sky.STORM;
    }

    static boolean december() {
        return LocalDate.now().getMonth() == Month.DECEMBER;
    }

    private void title(String key) {
        for (Player p : ty.world.getPlayers()) {
            if (ty.tutorial.playing(p)) continue;
            p.showTitle(Title.title(Text.mm(Lang.t(p, key + ".title")), Text.mm(Lang.t(p, key + ".sub")),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2500), Duration.ofMillis(600))));
        }
    }

    private void second() {
        long now = System.currentTimeMillis();
        // day and night
        boolean n = night();
        if (wasNight != null && n != wasNight) {
            title(n ? "rf.night" : "rf.day");
            for (Player p : ty.world.getPlayers()) p.playSound(p.getLocation(), n ? Sound.BLOCK_BELL_RESONATE : Sound.BLOCK_NOTE_BLOCK_CHIME, 0.4f, n ? 0.8f : 1.4f);
        }
        wasNight = n;
        // the weather
        if (now >= until) {
            double r = Math.random();
            Sky next = sky != Sky.CLEAR ? Sky.CLEAR : r < 0.6 ? Sky.CLEAR : r < 0.88 ? Sky.RAIN : Sky.STORM;
            set(next, next == Sky.CLEAR ? (long) ((8 + Math.random() * 10) * 60_000) : next == Sky.RAIN ? (long) ((3 + Math.random() * 3) * 60_000) : (long) ((2 + Math.random() * 2) * 60_000));
        }
        if (sky == Sky.STORM) {
            if (now >= nextBolt) {
                nextBolt = now + 6000 + (long) (Math.random() * 9000);
                for (int d = 0; d < ty.districts.size(); d++) {
                    if (!ty.awake(d)) continue;
                    double x = d * Tycoon.DISTRICT + Math.random() * 440 - 220, z = Math.random() * 280 - 210;
                    ty.world.strikeLightningEffect(new Location(ty.world, x, Tycoon.Y + 1, z));
                }
            }
            if (now >= nextCut) {
                nextCut = now + 75_000;
                // the first time everybody, then now and then somebody
                for (Tycoon.Site s : new java.util.ArrayList<>(ty.sites.values())) if (s.active && (firstCut || Math.random() < 0.3)) ty.events.rods(s);
                firstCut = false;
            }
        }
        if (december()) for (Player p : ty.world.getPlayers())
            p.spawnParticle(Particle.SNOWFLAKE, p.getLocation().add(0, 7, 0), sky == Sky.STORM ? 220 : sky == Sky.RAIN ? 110 : 25, 12, 5, 12, sky == Sky.STORM ? 0.12 : 0.02);
    }

    private void set(Sky next, long length) {
        Sky before = sky;
        sky = next;
        until = System.currentTimeMillis() + length;
        ty.world.setStorm(next != Sky.CLEAR && !december());
        ty.world.setThundering(next == Sky.STORM);
        ty.world.setWeatherDuration((int) (length / 50) + 200);
        if (next == Sky.RAIN) title(december() ? "rf.snow" : "rf.rain");
        else if (next == Sky.STORM) {
            title(december() ? "rf.blizzard" : "rf.storm");
            firstCut = true;
            nextBolt = System.currentTimeMillis() + 3000;
            nextCut = System.currentTimeMillis() + 20_000;
        } else if (before != Sky.CLEAR) for (Player p : ty.world.getPlayers()) Lang.msg(p, december() ? "rf.clear.snow" : "rf.clear");
    }

    /** The sidebar's line: night shift, rain, storm. */
    String line(Player p) {
        if (storm()) return Lang.t(p, december() ? "rf.sb.blizzard" : "rf.sb.storm");
        if (night()) return Lang.t(p, "rf.sb.night");
        if (raining()) return Lang.t(p, december() ? "rf.sb.snow" : "rf.sb.rain");
        return null;
    }
}
