package eu.theredline.core.spb;

import org.bukkit.Bukkit;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The builds that came with version 3 of the built-in ones, how hard every known build is and what it is called in the
 * other language. Easy: a shape remembered at one look, up to some thirty blocks. Medium: a real thing with a few
 * materials. Hard: many blocks, or many things turned the right way.
 */
final class SbCatalog {
    private SbCatalog() {}

    static final int EASY = 0, MEDIUM = 1, HARD = 2;

    /** Czech name -> English. */
    static final Map<String, String> ENGLISH = new HashMap<>();
    /** Builds made in the editor under an English name -> Czech. */
    static final Map<String, String> CZECH = new HashMap<>();
    /** How hard the builds from before are. */
    static final Map<String, Integer> LEVEL = new HashMap<>();

    static {
        for (String s : List.of("Strom=Tree", "Houba=Mushroom", "Fontána=Fountain", "Sněhulák=Snowman", "Barevná věž=Colourful Tower", "Květinový záhon=Flower Bed",
                "Lampa=Lamp", "Domeček=Little House", "Dýňové pole=Pumpkin Patch", "Ohniště=Campfire", "Studna=Well", "Tržní stánek=Market Stall", "Hřbitov=Graveyard",
                "Toaleta=Toilet", "Kladivo=Hammer", "Sklenice s mlékem=Glass of Milk", "Tuplák s pivem=Beer Mug", "Střelnice=Shooting Range", "Mrak=Cloud", "Stan=Tent"))
            ENGLISH.put(s.substring(0, s.indexOf('=')), s.substring(s.indexOf('=') + 1));
        for (String s : List.of("Heart=Srdce", "Chest=Truhla", "Wooden sword=Dřevěný meč", "Austria=Rakousko", "Poland=Polsko", "Germany=Německo", "Rails=Koleje", "Hat=Klobouk",
                "White kitty=Bílá kočička", "Brown kitty=Hnědá kočička", "Window=Okno", "Transformator=Transformátor", "Czechia=Česko", "Piggie=Prasátko", "Sheep=Ovečka",
                "Happy face=Smajlík", "Sad face=Smutný smajlík"))
            CZECH.put(s.substring(0, s.indexOf('=')), s.substring(s.indexOf('=') + 1));
        for (String s : List.of("Heart", "Chest", "Enderman", "Wooden sword", "Hashtag", "Austria", "Poland", "Germany", "Rails", "Hat", "White kitty", "Brown kitty", "Window",
                "?", "Czechia", "Střelnice", "Lampa")) LEVEL.put(s, EASY);
        for (String s : List.of("USA", "Biome", "Happy face", "Sad face", "Transformator", "Stan", "Strom", "Houba", "Mrak", "Tuplák s pivem", "Kladivo", "Barevná věž", "Piggie", "Sheep",
                "Sněhulák", "Ohniště", "Fontána", "Studna")) LEVEL.put(s, MEDIUM);
        for (String s : List.of("Toaleta", "Sklenice s mlékem", "Tržní stánek", "Dýňové pole", "Domeček", "Květinový záhon", "Hřbitov")) LEVEL.put(s, HARD);
    }

    /** A built-in build, how hard it is and the version of the built-in builds it came with. */
    record Entry(SbBuilds.Build build, int level, int since) {}

    private static int since = 3;

    private static final List<Entry> LIST = new ArrayList<>();

    /**
     * One build. {@code floor}: what the island is made of under it, one block for all 49 cells or seven rows like a layer
     * ("" = the grass). {@code pal}: "a=block b=block[state] P=mob:PIG". Layers go from the ground up, rows north first
     * and split by '/', '.' is air; rows and layers smaller than 7 stand in the middle (so their size is odd).
     */
    static void add(int level, String cs, String en, String floor, String pal, String... layers) {
        int s = SbBuilds.SIZE;
        Map<Character, String> p = new HashMap<>();
        for (String e : pal.split(" ")) p.put(e.charAt(0), e.substring(2));
        Map<Integer, BlockData> blocks = new HashMap<>(), ground = new HashMap<>();
        Map<Integer, EntityType> mobs = new HashMap<>();
        for (int y = 0; y < layers.length; y++) {
            char[][] g = grid(layers[y]);
            for (int z = 0; z < s; z++) for (int x = 0; x < s; x++) {
                if (g[z][x] == '.') continue;
                String v = p.get(g[z][x]);
                if (v == null) throw new IllegalArgumentException(cs + ": " + g[z][x]);
                // "water+mob:COD": a fish in its water
                for (String one : v.split("\\+")) {
                    if (one.startsWith("mob:")) mobs.put(SbBuilds.Build.index(x, y, z), EntityType.valueOf(one.substring(4)));
                    else blocks.put(SbBuilds.Build.index(x, y, z), Bukkit.createBlockData("minecraft:" + one));
                }
            }
        }
        if (floor.contains("/")) {
            char[][] g = grid(floor);
            for (int z = 0; z < s; z++) for (int x = 0; x < s; x++) if (g[z][x] != '.') ground.put(x + z * s, Bukkit.createBlockData("minecraft:" + p.get(g[z][x])));
        } else if (!floor.isEmpty()) for (int i = 0; i < s * s; i++) ground.put(i, Bukkit.createBlockData("minecraft:" + floor));
        ENGLISH.put(cs, en);
        LIST.add(new Entry(new SbBuilds.Build(cs, blocks, mobs, ground), level, since));
    }

    private static char[][] grid(String layer) {
        int s = SbBuilds.SIZE;
        char[][] g = new char[s][s];
        for (char[] r : g) java.util.Arrays.fill(r, '.');
        if (layer.isEmpty()) return g;
        String[] rows = layer.split("/", -1);
        int oz = (s - rows.length) / 2;
        for (int z = 0; z < rows.length; z++) {
            int ox = (s - rows[z].length()) / 2;
            for (int x = 0; x < rows[z].length(); x++) g[oz + z][ox + x] = rows[z].charAt(x);
        }
        return g;
    }

    static synchronized List<Entry> all() {
        if (LIST.isEmpty()) {
            easy();
            medium();
            hard();
            since = 4;
            SbCatalogMore.easy();
            SbCatalogMore.medium();
            SbCatalogMore.hard();
        }
        return List.copyOf(LIST);
    }

    private static void easy() {
        add(EASY, "Kaktus", "Cactus", "sand", "g=green_concrete p=pink_wool",
                "g", "..ggg", "ggg.g", "g.g.g", "g", "p");
        add(EASY, "Zmrzlina", "Ice Cream", "light_blue_concrete", "c=orange_terracotta p=pink_wool w=white_wool r=red_concrete",
                "c", ".c./ccc/.c.", "ccc/ccc/ccc", "ppp/ppp/ppp", ".w./www/.w.", "r");
        add(EASY, "Lízátko", "Lollipop", "", "s=white_concrete p=magenta_concrete w=pink_concrete",
                "s", "s", ".ppp.", "pwwwp", "pwpwp", "pwwwp", ".ppp.");
        add(EASY, "Sněhuláček", "Little Snowman", "snow_block", "s=white_wool f=oak_fence k=black_wool o=orange_wool",
                "sss/sss/sss", "..s../fsssf/..s..", "s/s/o", "k");
        add(EASY, "Hrací kostka", "Dice", "green_wool", "w=white_concrete k=black_concrete",
                "www/www/kww", "www/www/wkw", "www/wkw/wwk");
        add(EASY, "Rybička", "Little Fish", "blue_concrete", "o=orange_concrete w=white_concrete k=black_concrete",
                "..oo...", ".oooo.o", "okowooo", ".oowo.o", "..oo...");
        add(EASY, "Krumpáč", "Pickaxe", "stone", "b=spruce_planks d=diamond_block",
                "b", "b", "b", ".d.b.d.", "ddbdd");
        add(EASY, "Semafor", "Traffic Light", "gray_concrete", "g=light_gray_concrete k=black_concrete l=lime_concrete y=yellow_concrete r=red_concrete",
                "g", "g", "klk", "kyk", "krk", "kkk");
        add(EASY, "Duha", "Rainbow", "", "r=red_wool y=yellow_wool b=light_blue_wool",
                "ryb.byr", "ryb.byr", "rybbbyr", ".ryyyr.", "..rrr..");
        add(EASY, "Dárek", "Present", "snow_block", "r=red_wool y=yellow_wool",
                "ryr/yyy/ryr", "ryr/yyy/ryr", "ryr/yyy/ryr", "y.y");
        add(EASY, "Hrob", "Grave", "podzol", "s=stone_bricks c=chiseled_stone_bricks d=coarse_dirt p=poppy",
                "sss/ddd/ddd", "scs/.../.p.", "sss/.../...", "s/./.");
        add(EASY, "Kačenka", "Rubber Duck", "light_blue_concrete", "y=yellow_concrete o=orange_concrete k=black_concrete",
                ".yyy./yyyyy/.yyy.", "...../.yyyy/.....", ".k.../oy.../.k...", "...../.y.../.....");
        add(EASY, "Slunečnice", "Sunflower", "", "g=lime_concrete y=yellow_wool b=brown_wool",
                "..g..", "ggggg", ".yyy.", "ybbby", "ybbby", "ybbby", ".yyy.");
    }

    private static void medium() {
        add(MEDIUM, "Dort", "Cake", "pink_concrete", "b=brown_concrete w=white_wool r=red_concrete t=torch",
                ".bbb./bbbbb/bbbbb/bbbbb/.bbb.", ".www./wwwww/wwwww/wwwww/.www.", ".r.r./r...r/..t../r...r/.r.r.");
        add(MEDIUM, "Raketa", "Rocket", "gray_concrete", "r=red_concrete w=white_concrete o=magma_block b=light_blue_concrete",
                "..r../..w../rwowr/..w../..r..", "..r../..w../rwwwr/..w../..r..", ".w./www/.w.", ".b./bwb/.b.", ".w./www/.w.", ".r./rrr/.r.", "r");
        add(MEDIUM, "Maják", "Lighthouse", "sand", "c=cobblestone w=white_concrete r=red_concrete g=glass l=glowstone s=dark_oak_slab[type=bottom]",
                "ccc/ccc/ccc", ".w./www/.w.", ".r./rrr/.r.", ".w./www/.w.", "ggg/glg/ggg", "sss/sss/sss");
        add(MEDIUM, "Vánoční stromek", "Christmas Tree", "snow_block", "l=spruce_log[axis=y] g=spruce_leaves[persistent=true] r=red_concrete b=blue_concrete s=glowstone",
                "l", ".gbg./ggggg/rgggr/ggggg/.gbg.", "rgb/ggg/bgr", ".g./ggg/.g.", "g", "s");
        add(MEDIUM, "Hradní věž", "Castle Tower", "", "s=stone_bricks p=oak_planks f=oak_fence r=red_wool",
                "sss/s.s/s.s", "sss/s.s/s.s", "sss/s.s/sss", "sssss/sppps/sppps/sppps/sssss", "s.s.s/...../s.f.s/...../s.s.s", "r");
        add(MEDIUM, "Plachetnice", "Sailing Boat", "blue_concrete", "o=oak_planks l=oak_fence w=white_wool r=red_wool",
                ".ooooo./.ooooo./.ooooo.", "ooooooo/o..l..o/ooooooo", "...l...", "...lwww", "...lww.", "...lw..", "...r...");
        add(MEDIUM, "Robot", "Robot", "smooth_stone", "i=iron_block a=gray_concrete r=redstone_block y=gold_block b=light_blue_concrete t=end_rod[facing=up]",
                ".i.i./.i.i./.....", "aiiia/.iri./.....", "aiiia/.iyi./.....", ".iii./.bib./.....", ".iii./.iii./.....", "..t../...../.....");
        add(MEDIUM, "Auto", "Car", "gray_concrete", "k=black_concrete r=red_concrete y=yellow_concrete g=light_blue_stained_glass",
                ".k...k./.rrrrr./.k...k.", "yrrrrrr/rrrrrrr/yrrrrrr", "..ggg../..g.g../..ggg..", "..rrr../..rrr../..rrr..");
        add(MEDIUM, "Tučňák", "Penguin", "packed_ice", "k=black_concrete w=white_concrete o=orange_concrete",
                "o.o", "kkk/kkk/kwk", ".kkk./kkkkk/.kwk.", "kkk/kkk/kwk", "kkk/kkk/wow", ".k./kkk/.k.");
        add(MEDIUM, "Pokojíček", "Little Room", "oak_planks", "h=bookshelf c=crafting_table B=blue_bed[part=head,facing=north] b=blue_bed[part=foot,facing=north] r=red_carpet T=barrel[facing=up] n=lantern p=potted_poppy",
                "hhhc.B./.....b./......./.rrr.../.rrr..T/......./.......", "hhhp.../......./......./......./......n/......./.......", "hhh..../......./......./......./......./......./.......");
        add(MEDIUM, "Portál do Netheru", "Nether Portal", "netherrack", "o=obsidian p=purple_stained_glass n=netherrack m=magma_block",
                "..n.m../.ooooo./.m..n..", "...n.../.opppo./.......", ".opppo.", ".opppo.", ".ooooo.");
        add(MEDIUM, "Můstek", "Little Bridge", "..www../..www../..www../..www../..www../..www../..www..", "w=blue_concrete S=oak_stairs[facing=east] T=oak_stairs[facing=west] l=oak_log[axis=y] p=oak_planks f=oak_fence",
                "Sl...lT/Sl...lT/Sl...lT", ".SpppT./.SpppT./.SpppT.", "..fff../......./..fff..");
        add(MEDIUM, "Horkovzdušný balón", "Hot Air Balloon", "", "o=oak_planks f=oak_fence r=red_wool w=white_wool",
                "ooo/o.o/ooo", "f.f/.../f.f", "f.f/.../f.f", "rwr/w.w/rwr", ".rwr./rrwrr/wwwww/rrwrr/.rwr.", "rwr/www/rwr");
        add(MEDIUM, "Pizza", "Pizza", "oak_planks", "c=orange_terracotta y=yellow_concrete r=red_concrete m=brown_carpet g=green_carpet",
                "..ccc../.cyyrc./cyryyyc/cyyyryc/crryyyc/.cyyrc./..ccc..", "......./...m.../......./.g...../....m../..g..../.......");
        add(MEDIUM, "Brána Torii", "Torii Gate", "moss_block", "c=polished_andesite r=red_concrete n=lantern[hanging=true] g=gold_block s=polished_blackstone_slab[type=bottom]",
                ".c...c.", ".r...r.", ".rn.nr.", ".rrrrr.", ".r.g.r.", "rrrrrrr", "sssssss");
        add(MEDIUM, "Kouzelná knihovna", "Magic Library", "dark_oak_planks", "h=bookshelf e=enchanting_table c=purple_carpet n=lantern",
                "hhhhh/hccch/hcech/hccch/hh.hh", "hhhhh/h...h/h...h/h...h/hh.hh", "n...n/...../...../...../n...n");
        add(MEDIUM, "Akvárium", "Aquarium", "smooth_stone", "s=sandstone g=glass w=water T=water+mob:TROPICAL_FISH P=water+mob:PUFFERFISH l=sea_lantern",
                "sssss/sslss/sssss", "ggggg/gTwwg/ggggg", "ggggg/gwwPg/ggggg");
        add(MEDIUM, "Strážce", "The Guardian", "sand", "s=sea_lantern p=prismarine_bricks d=dark_prismarine e=red_concrete w=white_concrete",
                "s", "ppp/ppp/ppp", "..d../..d../.ppp./dpppd/.wew./...../.....", "ppp/ppp/ppp", "d.d/.d./d.d");
        add(MEDIUM, "Chobotnice", "Octopus", "sand", "p=purple_concrete w=white_concrete k=black_concrete",
                "...p.../...p.../...p.../ppppppp/...p.../...p.../...p...", "...p.../......./..ppp../p.ppp.p/..ppp../......./...p...", "ppp/ppp/ppp", "ppp/ppp/kpk", ".p./ppp/.p.");
    }

    private static void hard() {
        add(HARD, "Chaloupka", "Cottage", "", "l=oak_log[axis=y] p=white_terracotta g=glass d=oak_door[half=lower,facing=north,hinge=left] D=oak_door[half=upper,facing=north,hinge=left] S=spruce_stairs[facing=east] T=spruce_stairs[facing=west] s=spruce_slab[type=bottom]",
                "lpppl/p...p/p...p/p...p/lpdpl", "lpgpl/p...p/g...g/p...p/lpDpl", "lpppl/p...p/p...p/p...p/lpppl",
                "SpppT/S...T/S...T/S...T/SpppT", ".SpT./.S.T./.S.T./.S.T./.SpT.", "s/s/s/s/s");
        add(HARD, "Parní lokomotiva", "Steam Train", "gravel", "k=gray_concrete g=iron_block b=black_concrete r=red_concrete y=yellow_concrete w=light_blue_stained_glass c=polished_blackstone s=white_wool",
                ".k.k.k./ggggggg/.k.k.k.", "bbbbrrr/ybbbrrr/bbbbrrr", "bbbbrwr/bbbbr.r/bbbbrwr", "....rrr/.c..rrr/....rrr", ".c.....", ".s.....");
        add(HARD, "Větrný mlýn", "Windmill", "", "c=cobblestone w=white_terracotta d=spruce_door[half=lower,facing=south,hinge=left] D=spruce_door[half=upper,facing=south,hinge=left] s=spruce_slab[type=bottom] h=oak_planks b=white_wool",
                "......./..cdc../..c.c../..ccc../......./......./.......", "......./..cDc../..c.c../..ccc../...b.../......./.......",
                "......./..www../..w.w../..www../...b.../......./.......", "......./..www../..w.w../..www../.bbhbb./......./.......",
                "......./..www../..www../..www../...b.../......./.......", "......./..sss../..sss../..sss../...b.../......./.......");
        add(HARD, "Pirátská loď", "Pirate Ship", "blue_concrete", "d=dark_oak_planks p=spruce_planks m=spruce_log[axis=y] b=black_wool w=white_wool r=red_wool",
                ".ddddd./.ddddd./.ddddd.", "ddddddd/dpppppd/ddddddd", "dd...dd/d..m..d/dd...dd", "...m...", "...b.../...b.../...w.../...b.../...b...", "...b.../...w.../...b.../...w.../...b...", "...mrr.");
        add(HARD, "Pagoda", "Pagoda", "", "r=red_concrete w=white_concrete s=dark_oak_slab[type=bottom] g=gold_block t=lightning_rod[facing=up]",
                "rwr/w.w/r.r", "rwr/w.w/rwr", "sssss/sssss/sssss/sssss/sssss", "s...s/.rwr./.w.w./.rwr./s...s", ".sss./sssss/sssss/sssss/.sss.", "g", "t");
        add(HARD, "UFO", "UFO", "", "g=lime_stained_glass C=mob:COW i=light_gray_concrete l=sea_lantern b=light_blue_stained_glass",
                "g.g/.C./g.g", "g.g/.../g.g", "g.g/.../g.g", "..ili../.iiiii./iiiiiii/liiiiil/iiiiiii/.iiiii./..ili..", "bbb/bbb/bbb", ".b./bbb/.b.");
        add(HARD, "Pyramida", "Pyramid", "sand", "s=sandstone c=chiseled_sandstone o=orange_terracotta g=gold_block t=torch",
                "sssssss/sssssss/ss...ss/ss...ss/ss...ss/ssc.css/sst.tss", "ooooo/oosoo/os.so/oosoo/ooooo", "sss/sss/sss", "g");
        add(HARD, "Altán", "Gazebo", "", "l=birch_log[axis=y] f=birch_fence t=azalea n=lantern[hanging=true] N=spruce_stairs[facing=south] M=spruce_stairs[facing=north] A=spruce_stairs[facing=east] B=spruce_stairs[facing=west] s=spruce_slab[type=top] o=spruce_planks e=end_rod[facing=up]",
                "lfffl/f...f/f.t.f/f...f/lf.fl", "l...l/...../...../...../l...l", "l...l/...../..n../...../l...l", "NNNNN/AsssB/AsosB/AsssB/MMMMM", "o", "e");
        add(HARD, "Stáj", "Stable", "coarse_dirt", "l=oak_log[axis=y] p=spruce_planks f=oak_fence H=mob:HORSE D=mob:DONKEY G=oak_fence_gate[facing=south] s=dark_oak_slab[type=bottom] h=hay_block[axis=y]",
                "lpplppl/p..f..p/pH.fD.p/lGGlGGl/.......", "lpplppl/ph.f.hp/p..f..p/l..l..l/.......", "sssssss/sssssss/sssssss/sssssss/.......");
        add(HARD, "Hrad", "Castle", "", "s=stone_bricks c=cobblestone b=iron_bars f=oak_fence r=red_wool g=gold_block",
                "csssssc/s.....s/s.....s/s..g..s/s.....s/s.....s/css.ssc", "csssssc/s.....s/s.....s/s.....s/s.....s/s.....s/cssbssc",
                "c.s.s.c/......./s.....s/......./s.....s/......./c.s.s.c", "f.....f/......./......./......./......./......./f.....f", "r.....r/......./......./......./......./......./r.....r");
        add(HARD, "Kuchyň", "Kitchen", "wkwkwkw/kwkwkwk/wkwkwkw/kwkwkwk/wkwkwkw/kwkwkwk/wkwkwkw", "w=white_concrete k=black_concrete q=smooth_quartz F=furnace[facing=south] S=smoker[facing=south] t=crafting_table c=cauldron b=barrel[facing=up] f=oak_fence N=oak_stairs[facing=north] M=oak_stairs[facing=south] W=oak_stairs[facing=west] E=oak_stairs[facing=east] p=potted_dandelion C=cake n=lantern s=spruce_slab[type=bottom] r=red_carpet",
                "qFStcbq/......./......./...N.../..WfE../...M.../.......", "qp.C.nq/......./......./......./...r.../......./.......", "qsssssq/......./......./......./......./......./.......");
        add(HARD, "Kolotoč", "Carousel", "", "o=oak_planks y=yellow_concrete r=red_wool w=white_wool P=mob:PIG S=mob:SHEEP C=mob:COW L=mob:LLAMA g=gold_block",
                ".ooo./ooooo/ooooo/ooooo/.ooo.", "..P../...../S.y.C/...../..L..", "y", "y", ".rwr./rwrwr/wrwrw/rwrwr/.rwr.", ".r./rwr/.r.", "g");
    }
}
