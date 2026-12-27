package eu.theredline.core.spb;

import static eu.theredline.core.spb.SbCatalog.EASY;
import static eu.theredline.core.spb.SbCatalog.HARD;
import static eu.theredline.core.spb.SbCatalog.MEDIUM;
import static eu.theredline.core.spb.SbCatalog.add;

/** The builds that came with version 4 of the built-in ones (written like those in {@link SbCatalog}; the front is in the south). */
final class SbCatalogMore {
    private SbCatalogMore() {}

    static void easy() {
        add(EASY, "Kotva", "Anchor", "sand", "g=gray_concrete",
                ".ggggg.", "gg.g.gg", "g..g..g", "...g...", ".ggggg.", "..g.g..", "..ggg..");
        add(EASY, "Klíč", "Key", "stone", "g=gold_block",
                "...ggg.", "...g...", "...gg..", "...g...", "..ggg..", "..g.g..", "..ggg..");
        add(EASY, "Třešně", "Cherries", "", "r=red_concrete s=green_terracotta l=lime_concrete",
                ".r...r.", "rrr.rrr", ".r...r.", ".ss.ss.", "..sss..", "...sll.");
        add(EASY, "Televize", "Television", "oak_planks", "f=dark_oak_fence k=black_concrete w=white_concrete y=yellow_concrete c=cyan_concrete l=lime_concrete m=magenta_concrete",
                ".f...f.", "kkkkkkk", "kwyclmk", "kwyclmk", "kkkkkkk", "..f.f..");
        add(EASY, "Mikrofon", "Microphone", "red_concrete", "k=black_concrete i=iron_block",
                "kkk/kkk/kkk", "k", "k", "k", ".i./iii/.i.", "iii/iii/iii", ".i./iii/.i.");
        add(EASY, "Meloun", "Slice of Melon", "white_wool", "g=green_concrete r=red_concrete k=black_concrete",
                "..ggg..", ".grrrg.", "grkrkrg", "grrkrrg");
        add(EASY, "Duch", "Ghost", "gray_concrete", "w=white_concrete k=black_concrete",
                "w.w.w", "wwwww", "wwwww", "wkwkw", "wwwww", ".www.");
        add(EASY, "Hvězda", "Star", "blue_concrete", "y=yellow_concrete",
                "yy...yy", ".yy.yy.", ".yyyyy.", "yyyyyyy", "..yyy..", "...y...", "...y...");
        add(EASY, "Blesk", "Lightning", "gray_wool", "y=yellow_concrete",
                "..y....", "..yy...", "...yy..", "..yyyy.", "..yy...", "...yy..", "....yy.");
        add(EASY, "Činka", "Dumbbell", "black_wool", "k=gray_concrete i=iron_block",
                ".k...k./.k...k./.k...k.", ".k...k./iiiiiii/.k...k.", ".k...k./.k...k./.k...k.");
        add(EASY, "Šnek", "Snail", "", "s=birch_planks f=birch_fence b=brown_concrete o=orange_concrete",
                "ssssss.", "ss.bbb.", "f..bob.", "...bbb.");
        add(EASY, "Křeslo", "Armchair", "oak_planks", "r=red_wool y=yellow_carpet",
                "rrrrr/rrrrr/rrrrr", "rrrrr/r.y.r/r...r", "rrrrr/...../.....");
        add(EASY, "Balónek", "Balloon", "", "f=birch_fence r=red_concrete",
                "f", "f", "f", ".r./rrr/.r.", "rrr/rrr/rrr", "rrr/rrr/rrr", ".r./rrr/.r.");
        add(EASY, "Hrníček", "Mug", "dark_oak_planks", "w=white_concrete c=brown_concrete",
                "..www../..www../..www..", "..www../..w.www/..www..", "..www../..wcw.w/..www..", "..www../..w.www/..www..");
        add(EASY, "Žirafa", "Giraffe", "", "y=yellow_concrete b=brown_concrete",
                "..y.y../......./..y.y..", "..y.y../......./..y.y..", "..yby../..byb../..yby..", "....y..", "....b..", "....y..", "....yb.");
        add(EASY, "Formule", "Racing Car", "gray_concrete", "k=black_concrete r=red_concrete w=white_concrete y=yellow_concrete",
                ".k..k.w/rrrrrrw/.k..k.w", "rrry...", "w....../w....../w......");
        add(EASY, "Hot dog", "Hot Dog", "white_concrete", "o=orange_terracotta r=red_concrete y=yellow_carpet",
                ".ooooo./.ooooo./.ooooo.", ".ooooo./rrrrrrr/.ooooo.", ".y.y.y.");
    }

    static void medium() {
        add(MEDIUM, "Ponorka", "Submarine", "blue_concrete", "y=yellow_concrete g=light_blue_stained_glass r=red_concrete k=black_concrete",
                ".yyyyy./.yyyyy./.yyyyy.", ".ygygy./ry...yg/.ygygy.", ".yyyyy./.yyyyy./.yyyyy.", "..yyy../..yyy../..yyy..", "...k...", "...kk..");
        add(MEDIUM, "Sopka", "Volcano", "", "b=blackstone o=orange_concrete m=magma_block c=light_gray_wool",
                "..bbb../.bbbbb./bbbbbbb/bbbbbbb/bbbbbbb/.bbbbb./..bob..", ".bbb./bbbbb/bbbbb/bbbbb/.bob.", "bbb/bmb/bob", "c", ".c./ccc/.c.");
        add(MEDIUM, "Dinosaurus", "Dinosaur", "podzol", "g=green_concrete k=black_concrete w=white_concrete",
                "..gg.../......./..gg...", "..g..../.ggg.../..g....", "..gg.../gggggg./..gg...", "...ggg.", "...ggg.", "...gkww", "...gggg");
        add(MEDIUM, "Slon", "Elephant", "coarse_dirt", "g=light_gray_concrete e=gray_concrete k=black_concrete",
                "......./.g..g../......g/.g..g../.......", "......./.gggg../.gggg.g/.gggg../.......", "....e../.ggggg./.gggggg/.ggggg./....e..", "....e../.ggggk./.ggggg./.ggggk./....e..");
        add(MEDIUM, "Traktor", "Tractor", "coarse_dirt", "k=black_concrete r=red_concrete y=yellow_concrete f=dark_oak_fence c=polished_blackstone",
                "kk...k./.rrrrr./kk...k.", "kk...../.rrrrry/kk.....", "......./.f.rrc./.......", "......./.f.f.c./.......", ".rrr.../.rrr.../.rrr...");
        add(MEDIUM, "Klavír", "Piano", "red_wool", "k=black_concrete w=white_concrete s=dark_oak_stairs[facing=south] n=lantern p=potted_poppy",
                "......./kkkkkkk/k.....k/......./...s.../......./.......", "......./kkkkkkk/wkwkwkw/......./......./......./.......", "......./kkkkkkk/......./......./......./......./.......", "......./n..p..n/......./......./......./......./.......");
        add(MEDIUM, "Krb", "Fireplace", "oak_planks", "b=bricks f=campfire[facing=south,lit=true] p=spruce_planks n=lantern q=potted_poppy r=red_carpet",
                ".bbbbb./.b.f.b./......./..rrr../..rrr..", ".bbbbb./.b...b./......./......./.......", ".bbbbb./ppppppp/......./......./.......", "..bbb../n.q.q.n/......./......./.......", "..bbb../......./......./......./.......", "..bbb../......./......./......./.......");
        add(MEDIUM, "Včelín", "Bee Garden", "", "f=oak_fence h=beehive[facing=south] s=spruce_slab[type=bottom] B=mob:BEE p=poppy d=dandelion c=cornflower a=allium",
                "f..f..f/......./.B...B./......./pdcacdp", "h..h..h/......./......./......./.......", "s..s..s/......./......./......./.......");
        add(MEDIUM, "Houpačka", "Swing", "", "l=spruce_log[axis=y] f=oak_fence s=red_concrete p=oak_planks",
                "l.....l/......./......./......./l.....l", "l.....l/......./..sss../......./l.....l", "l.....l/......./..f.f../......./l.....l", "l.....l/......./..f.f../......./l.....l", "p.....p/p.....p/ppppppp/p.....p/p.....p");
        add(MEDIUM, "Basketbalový koš", "Basketball Hoop", "orange_terracotta", "i=gray_concrete w=white_concrete r=red_concrete o=orange_concrete b=orange_wool",
                "...i.../......./......./......./......./.b...../.......", "...i.../......./......./......./......./......./.......", "...i.../......./......./......./......./......./.......", "...i.../......./......./......./......./......./.......",
                "...i.../.wwwww./..ooo../..o.o../..ooo../......./.......", "......./.wrwrw./......./......./......./......./.......", "......./.wrrrw./......./......./......./......./.......");
        add(MEDIUM, "Šachy", "Chess", "wkwkwkw/kwkwkwk/wkwkwkw/kwkwkwk/wkwkwkw/kwkwkwk/wkwkwkw", "w=white_concrete k=gray_concrete B=black_concrete b=blackstone_wall Q=quartz_block q=diorite_wall t=end_rod[facing=up] g=gold_block",
                "BBBBBBB/bbbbbbb/......./......./......./qqqqqqq/QQQQQQQ", "b.tgt.b/......./......./......./......./......./q.tgt.q");
        add(MEDIUM, "Herní automat", "Arcade Machine", "black_concrete", "p=purple_concrete k=gray_concrete s=light_blue_concrete r=red_carpet y=yellow_carpet m=magenta_concrete",
                "ppp/ppp/ppp", "ppp/ppp/kkk", "ppp/sss/r.y", "ppp/sss/...", "ppp/mmm/...");
        add(MEDIUM, "Vrtulník", "Helicopter", "light_gray_concrete", "i=iron_block r=red_concrete g=light_blue_stained_glass k=black_concrete w=white_concrete",
                "...iiii/......./...iiii", "...rrrr/...rrrr/...rrrr", "...rrgg/rrrr..g/...rrgg", "...rrr./w..rrr./...rrr.", "....k..", "....k../....k../....k../.kkkkkk/....k../....k../....k..");
        add(MEDIUM, "Letadlo", "Aeroplane", "gray_concrete", "k=black_concrete w=white_concrete i=iron_block b=light_blue_stained_glass r=red_concrete",
                "......./...i.../......./.k...k./......./...i.../.......", "...w.../...ww../...ww../wwwwwww/...ww../...ww../...w...", "......./......./r....../wwwwwwb/r....../......./.......", "r", "r");
        add(MEDIUM, "Astronaut", "Astronaut", "end_stone", "w=white_concrete i=light_gray_concrete r=red_concrete b=blue_concrete o=orange_stained_glass",
                "...../.w.w./.....", "...../.w.w./.....", ".iii./wwwww/.....", ".iii./wrwbw/.....", ".www./.www./.ooo.", ".www./.www./.ooo.", ".www./.www./.....");
        add(MEDIUM, "Lebka", "Skull", "soul_sand", "w=white_concrete k=black_concrete",
                ".wkwkw.", ".wwwww.", "wwwkwww", "wkkwkkw", "wkkwkkw", "wwwwwww", ".wwwww.");
        add(MEDIUM, "Palma", "Palm Tree", "sand", "l=jungle_log[axis=y] f=jungle_leaves[persistent=true] c=brown_wool",
                "l", "l", "l", "...f.../......./...c.../f.clc.f/......./......./...f...", "...f.../...f.../..fff../ffflfff/..fff../...f.../...f...", ".f./fff/.f.");
        add(MEDIUM, "Hamburger", "Hamburger", "white_concrete", "o=orange_terracotta b=brown_concrete l=lime_concrete r=red_concrete y=yellow_concrete",
                "ooo/ooo/ooo", "bbb/bbb/bbb", ".lll./lllll/lllll/lllll/.lll.", "ryr/yry/ryr", "ooo/ooo/ooo", ".o./ooo/.o.");
        add(MEDIUM, "Donut", "Doughnut", "light_blue_concrete", "o=orange_terracotta p=pink_concrete c=cyan_carpet l=lime_carpet y=yellow_carpet b=blue_carpet",
                "..ooo../.ooooo./oo...oo/oo...oo/oo...oo/.ooooo./..ooo..", "..ppp../.ppppp./pp...pp/pp...pp/pp...pp/.ppppp./..ppp..", "......./..c..l./......./y.....b/......./.l..y../.......");
    }

    static void hard() {
        add(HARD, "Dvoupatrový autobus", "Double-Decker Bus", "gray_concrete", "k=black_concrete r=red_concrete g=light_blue_stained_glass y=yellow_concrete",
                ".k...k./rrrrrrr/.k...k.", "rrrrrry/r.....r/rrrrrry", "rgrgrgr/r.....g/rgrgrgr", "rrrrrrr/r.....r/rrrrrrr", "rgrgrgr/r.....g/rgrgrgr", "rrrrrrr/rrrrrrr/rrrrrrr");
        add(HARD, "Ruské kolo", "Ferris Wheel", "", "w=white_concrete i=gold_block s=gray_concrete r=red_wool y=yellow_wool b=blue_wool p=purple_wool o=orange_wool g=lime_wool m=magenta_wool c=cyan_wool",
                "..s.s../.bwrwy./.......", "..s.s../ww.w.ww/.......", "..sss../w..w..w/.......", "...s.../pwwiwwo/.......", "w..w..w", "ww.w.ww", ".gwcwm.");
        add(HARD, "Kostel", "Church", "", "w=white_terracotta g=yellow_stained_glass d=dark_oak_door[half=lower,facing=north,hinge=left] D=dark_oak_door[half=upper,facing=north,hinge=left] r=dark_oak_planks o=gold_block",
                ".wwwww./.w...w./.w...w./.ww.ww./..w.w../..wdw../.......", ".wwgww./.g...g./.w...w./.ww.ww./..w.w../..wDw../.......", ".wwwww./.w...w./.w...w./.ww.ww./..w.w../..wgw../.......",
                ".rrrrr./.rrrrr./.rrrrr./.rwwwr./..w.w../..www../.......", "..rrr../..rrr../..rrr../..www../..g.g../..wgw../.......", "......./......./......./..rrr../..rrr../..rrr../.......", "......./......./......./......./...o.../......./.......");
        add(HARD, "Kavárna", "Café", "wkwkwkw/kwkwkwk/wkwkwkw/kwkwkwk/wkwkwkw/kwkwkwk/wkwkwkw", "w=white_wool k=light_gray_concrete b=barrel[facing=up] F=furnace[facing=south] c=cauldron q=smooth_quartz W=oak_stairs[facing=west] E=oak_stairs[facing=east] f=oak_fence p=potted_poppy C=cake n=lantern r=red_wool u=blue_wool",
                "qbFqcbq/......./......./......./WfE.WfE/......./.......", "p.qC..n/......./......./......./.f...f./......./.......", "......./......./......./rwr.uwu/wrw.wuw/rwr.uwu/.......");
        add(HARD, "Laboratoř", "Laboratory", "white_concrete", "q=smooth_quartz i=iron_block B=brewing_stand c=cauldron l=lime_stained_glass m=magenta_stained_glass b=light_blue_stained_glass s=sea_lantern h=bookshelf t=lectern[facing=south] F=blast_furnace[facing=south]",
                "hqqcqqF/q.....q/......./..iii../..isi../..iii../t......", "hBm.bB./......./......./......./...l.../......./.......", "h....../......./......./......./...l.../......./.......", "......./......./......./......./...l.../......./.......", "......./......./......./..iii../..isi../..iii../.......");
        add(HARD, "Zenová zahrada", "Zen Garden", "ggggwww/ggggwww/ggggwww/ssssggg/ggsgggg/ggsgggg/ggsgggg", "g=moss_block w=blue_concrete s=smooth_stone c=cherry_log[axis=y] f=cherry_leaves[persistent=true] r=red_concrete k=black_concrete n=lantern a=cobblestone_wall l=lily_of_the_valley t=azalea F=mob:FROG",
                "a...a../.c...../.....F./......./r...r.a/......./t.l..l.", "n...n../.c...../......./......./r...r.n/......./.......", "fff..../fcf..../fff..../......./r...r../......./.......", "fff..../fcf..../fff..../......./rrrrr../......./.......", ".f...../fff..../.f...../......./kkkkk../......./.......");
        add(HARD, "Domek na stromě", "Tree House", "", "l=oak_log[axis=y] h=ladder[facing=south] p=spruce_planks f=spruce_fence g=oak_leaves[persistent=true] n=lantern c=chest[facing=west]",
                "......./......./......./...l.../...h.../......./.......", "......./......./......./...l.../...h.../......./.......", "......./.ppppp./.ppppp./.pplpp./.pphpp./.ppppp./.......",
                "......./.fffff./.f..cf./.f.l.f./.f...f./.ffnff./.......", "......./.f...f./......./...l.../......./.f...f./.......", "......./.ggggg./.ggggg./.ggggg./.ggggg./.ggggg./.......", "......./......./..ggg../..ggg../..ggg../......./.......");
        add(HARD, "Hradní brána", "Castle Gate", "", "s=stone_bricks b=iron_bars c=chiseled_stone_bricks f=oak_fence r=red_wool",
                "sss.sss/s.sbs.s/sss.sss", "sss.sss/s.sbs.s/sss.sss", "scs.scs/s.sbs.s/scs.scs", "sssssss/sssssss/sssssss", "s.s.s.s/.f...f./s.s.s.s", ".f...f.", ".r...r.");
        add(HARD, "Cirkus", "Circus Tent", "yellow_terracotta", "r=red_wool w=white_wool f=oak_fence y=yellow_wool",
                "..rwr../.w...w./r.....r/w.....w/r.....r/.w...w./..r.r..", "..rwr../.w...w./r.....r/w.....w/r.....r/.w...w./..r.r..", "..wrw../.rwrwr./wrwrwrw/wrwrwrw/wrwrwrw/.rwrwr./..wrw..", ".rwr./wrwrw/wrwrw/wrwrw/.rwr.", "rwr/rwr/rwr", "f", "y");
        add(HARD, "Sfinga", "Sphinx", "sand", "s=smooth_sandstone c=chiseled_sandstone y=gold_block b=blue_concrete k=black_concrete",
                ".sssss./.sssss./.sssss./.sssss./.s...s./.s...s./.c...c.", ".sssss./.sssss./.sssss./.sssss./......./......./.......", "......./......./..ysy../.bsssb./......./......./.......", "......./......./.yyyyy./.bkskb./......./......./.......", "......./......./..yby../..yby../......./......./.......");
        add(HARD, "Santovy sáně", "Santa's Sleigh", "snow_block", "y=gold_block r=red_concrete f=oak_fence G=mob:GOAT g=lime_wool b=blue_wool p=pink_wool w=white_wool",
                "yyyyy.G/......./yyyyy.G", "rrrr.../rrrrff./rrrr...", "rrrr.../rgbr.../rrrr...", "w....../wp...../w......");
        add(HARD, "Políčko se strašákem", "Scarecrow Field", "ddddddd/dfffffd/dfffffd/dffpffd/dfffffd/dfffffd/ddddddd", "d=coarse_dirt f=farmland[moisture=7] p=dirt o=oak_fence w=wheat[age=7] c=carrots[age=7] b=beetroots[age=3] h=hay_block[axis=y] k=carved_pumpkin[facing=south] G=oak_fence_gate[facing=south] a=birch_fence",
                "ooooooo/owwwwwo/occccco/obbabbo/occccco/owwwwwo/oooGooo", "......./......./......./...h.../......./......./.......", "......./......./......./..aha../......./......./.......", "......./......./......./...k.../......./......./.......");
        add(HARD, "Loď v lahvi", "Ship in a Bottle", "spruce_planks", "g=glass b=blue_concrete o=spruce_planks c=brown_wool f=oak_fence w=white_wool",
                "gggggg./gbbbbg./gggggg.", "gggggg./g.oo.g./gggggg.", "gggggg./g.f..gc/gggggg.", "gggggg./g.ww.g./gggggg.", "gggggg.");
        add(HARD, "Stodola", "Barn", "", "r=red_concrete w=white_concrete h=hay_block[axis=y] C=mob:COW P=mob:PIG d=dark_oak_planks G=oak_fence_gate[facing=south]",
                "wrrrrrw/r.....r/r.C.h.r/r...P.r/wrwGwrw/......./.......", "wrrrrrw/r.....r/r.....r/r.....r/wrwwwrw/......./.......", "ddddddd/ddddddd/ddddddd/ddddddd/ddddddd/......./.......", ".ddddd./.ddddd./.ddddd./.ddddd./.wrwrw./......./.......", "..ddd../..ddd../..ddd../..ddd../..www../......./.......");
    }
}
