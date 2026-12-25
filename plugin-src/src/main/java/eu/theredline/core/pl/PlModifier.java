package eu.theredline.core.pl;

import org.bukkit.entity.Player;

import java.util.Locale;

/** What a round can be played with. Each one changes what is worth doing, and only one runs at a time. */
enum PlModifier {
    NONE("Bez modifikátoru", "No modifier", "Čistá hra bez úprav.", "The plain game."),
    MOON_GRAVITY("Měsíční gravitace", "Moon Gravity", "Skáčeš třikrát výš a padáš pomaleji. Odhození tě pošle mnohem dál.", "You jump three times higher and fall slower. Knockback sends you much further."),
    DOUBLE_JUMP("Dvojskok", "Double Jump", "Ve vzduchu zmáčkni znovu mezerník a skočíš podruhé.", "Press space again in the air to jump a second time."),
    TURBO("Turbo", "Turbo", "Zásilky chodí dvakrát rychleji a mapa se začne rozpadat o minutu dřív.", "Deliveries come twice as fast and the map starts to fall apart a minute sooner."),
    ARSENAL("Arzenál", "Arsenal", "Na začátku dostaneš epickou zbraň a vzácné věci padají mnohem častěji.", "You start with an epic weapon and rare things are much more common."),
    LUCKY_BLOCKS("Lucky mánie", "Lucky Mania", "Každá třetí zásilka je lucky block a na ostrůvcích rostou dvakrát rychleji.", "Every third delivery is a lucky block and they grow back twice as fast."),
    BOUNTY("Lov na vůdce", "Bounty Hunt", "Kdo vede, ten svítí. Kdo ho shodí, získá 6 jisker a úroveň srdce zdarma.", "The leader glows. Knock them off for 6 sparks and a free heart level."),
    GLASS_CANNON("Skleněná děla", "Glass Cannons", "Všichni mají jen 5 srdíček, ale dávají o polovinu víc.", "Everyone has just 5 hearts but hits half as hard again."),
    VAMPIRE("Upíři", "Vampires", "Zdraví se samo nedoplňuje. Léčíš se tím, co ubereš soupeřům.", "Health doesn't come back by itself. You heal by the damage you do."),
    WIND_STORM("Větrná bouře", "Wind Storm", "Každých 25 sekund se přižene poryv. Schovej se za blok, jinak tě odnese.", "A gust comes every 25 seconds. Hide behind a block or it takes you."),
    FADING("Mizející mosty", "Fading Bridges", "Postavené bloky po 12 sekundách zmizí. Žádné čekání za zdí.", "Placed blocks vanish after 12 seconds. No hiding behind walls."),
    CAROUSEL("Kolotoč", "Carousel", "Každých 40 sekund si všichni živí vymění místa.", "Every 40 seconds everyone alive trades places.");

    final String cs, en, dcs, den;

    PlModifier(String cs, String en, String dcs, String den) {
        this.cs = cs;
        this.en = en;
        this.dcs = dcs;
        this.den = den;
    }

    String name(Player p) {
        return PlGear.t(p, cs, en);
    }

    String desc(Player p) {
        return PlGear.t(p, dcs, den);
    }

    String model() {
        return this == LUCKY_BLOCKS ? "pl_lucky" : "pl_mod_" + name().toLowerCase(Locale.ROOT);
    }
}
