package eu.theredline.core;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The little pictures (8 x 8) in front of the lines of the board on the right. A line asks for one by its name:
 * {@code "@clock Čas\t5:30"}, see {@link Sidebar}.
 */
final class SideIcons {
    private SideIcons() {}

    static final List<String> NAMES = new ArrayList<>();
    private static final List<String[]> ROWS = new ArrayList<>();
    private static final Map<Character, Integer> INK = new HashMap<>();

    private static void add(String name, String... rows) {
        NAMES.add(name);
        ROWS.add(rows);
    }

    static {
        String ink = "wF4F4F4 sCDD5DF g9AA4B2 x5E6878 k2A2630 rF03A44 RFF9096 dA01222 yFFC21A YFFEEA8 hC08A00 n3CCB5A NB0F5BE m1E8A3A b3FA0FF BB0DAFF u1F62B8 pB070FF PE2CCFF q6E36B4 "
                + "c4FE3D8 CC8FFF8 t1E9C9A oF28A2A OFFC888 e8A5A30 EC08A50 iF0B890 lFF7ACD";
        for (String s : ink.split(" ")) INK.put(s.charAt(0), 0xFF000000 | Integer.parseInt(s.substring(1), 16));
        // the profile
        add("rank", "y..YY..y", "yy.yy.yy", "yyyyyyyy", "yyyyyyyy", "yryybyyh", "yyyyyyyh", "hhhhhhhh", "........");
        add("coin", "..YYYy..", ".Yyyyyyy", "YyyhhYyh", "YyhyyYyh", "YyhyyYyh", "yyyYYyyh", ".yyyyyh.", "..hhhh..");
        add("star", "...YY...", "...Yy...", "YYYyyyyy", ".Yyyyyy.", "..yyyy..", ".yyyyyy.", ".yyhhyy.", "yh....hy");
        add("boost", "....YYy.", "...YYy..", "..YYy...", ".YYyyyy.", "...Yyy..", "..Yyh...", ".Yyh....", ".yh.....");
        add("people", "..ii....", "..ii.gg.", ".bbbbgg.", "bbbbbbxx", "bbbbbbxx", "bbbbbbxx", ".uu.uu..", ".uu.uu..");
        add("pad", "........", ".ssssss.", "ssssssss", "sxssssrs", "xxxssbsy", "sxssssns", "ssg..gss", ".g....g.");
        add("tree", "...nn...", "..NNnn..", ".NNnnnm.", ".Nnnnnm.", ".nnnnmm.", "..mEem..", "...Ee...", "..eeee..");
        add("clock", "..ssss..", ".swwwws.", "swwkwwwg", "swwkwwwg", "swwkkkwg", "swwwwwwg", ".gwwwwg.", "..gggg..");
        add("globe", "..bbbb..", ".bNNbbb.", "bNNnbbNu", "bbnnbNnu", "bbbnbnnu", "bbbbbnbu", ".ubbbbu.", "..uuuu..");
        add("lock", "..ssss..", ".ss..ss.", ".ss..ss.", "yyyyyyyy", "yyykkyyh", "yyykkyyh", "yyyyyyyh", "hhhhhhhh");
        add("door", "EEEEEEEE", "Eeeeeeee", "Eekeeeee", "Eeeeeeee", "Eeeeeyee", "Eeeeeeee", "Eekkkkee", "Eeeeeeee");
        add("map", "EE....EE", "EYYEEYYE", "YYrYYYYE", "YYYnYYYE", "YbYYnYYE", "YbbYYnYE", "EYYEEYYE", "EE....EE");
        add("eye", "........", "..wwww..", ".wwbbww.", "wwbkkbww", "wwbkkbww", ".wwbbww.", "..wwww..", "........");
        add("list", ".EEEEEE.", ".wwwwww.", ".nwxxxw.", ".wwwwww.", ".nwxxxw.", ".wwwwww.", ".nwxxxw.", ".EEEEEE.");
        add("flag", "g.......", "grrrrr..", "grrrrrrr", "grrrrrr.", "gdddd...", "g.......", "g.......", "g.......");
        add("trophy", "yyyyyyyy", "y.Yyyy.y", "y.Yyyy.y", ".yYyyhy.", "...yh...", "...yh...", "..yyhh..", "..hhhh..");
        add("target", "..rrrr..", ".rwwwwr.", "rwrrrrwr", "rwrwwrwr", "rwrwwrwr", "rwrrrrwr", ".rwwwwr.", "..rrrr..");
        add("gift", ".yy..yy.", "..yyyy..", "rrryyrrr", "rrryyrrr", "dddyyddd", "rrryyrrr", "rrryyrrr", "dddyyddd");
        add("up", "...nn...", "..NNnn..", ".NNnnnn.", "NNnnnnnm", "..Nnnm..", "..Nnnm..", "..Nnnm..", "..mmmm..");
        add("chart", ".......n", "......nn", "....n.n.", "...nnn..", "x.nn.n..", "xnn.....", "x.......", "xxxxxxxx");
        add("check", "........", ".......n", "......nn", "n....nn.", "nn..nn..", ".nnnn...", "..nn....", "........");
        add("cross", "........", ".rr..rr.", ".rrrrrr.", "..rrrr..", "..rrrr..", ".rrrrrr.", ".rr..rr.", "........");
        add("dot", "........", "........", "..yyyy..", "..yYYy..", "..yYYy..", "..yyyy..", "........", "........");
        add("none", "........", "........", "........", "..xxxx..", "..xxxx..", "........", "........", "........");
        // fighting
        add("sword", "......ss", ".....sws", "....sws.", "e..sws..", ".esws...", "..es....", ".Ee.e...", "Ee......");
        add("skull", ".wwwwww.", "wwwwwwws", "wkkwwkks", "wkkwwkks", "wwwkkwws", ".wwwwss.", ".wkwkws.", "........");
        add("heart", ".rr..rr.", "rRRrrrrr", "rRrrrrrr", "rrrrrrrd", ".rrrrrd.", "..rrrd..", "...rd...", "........");
        add("heart0", ".xx..xx.", "x..xx..x", "x......x", "x......x", ".x....x.", "..x..x..", "...xx...", "........");
        add("shield", "ssssssss", "sbbbBBBs", "sbbbBBBs", "sbbbBBBs", "suuubbbs", ".suubbs.", "..subs..", "...ss...");
        add("bed", "e.......", "e.......", "ewwrrrrr", "ewwrrrrr", "esdddddd", "eeeeeeee", "e......e", "e......e");
        add("trap", "........", "s..s..s.", "sg.sg.sg", "sg.sg.sg", "ssgssgss", "xxxxxxxx", "gggggggg", "........");
        add("fist", "........", ".iiiiii.", "iiEiEiEi", "iiEiEiEi", "iiiiiiii", "iiiiiiiE", ".EEEEEE.", "..rrrr..");
        add("core", "...rr...", "..rRRr..", ".rRwwRr.", "rRwwwwRr", "rRwwwwRr", ".rRwwRr.", "..rRRr..", "...rr...");
        add("tile", ".wwwwww.", "wwwwwwww", "wwwwwwws", "wwwwwwws", "wwwwwwws", "wwwwwwws", "wsssssss", ".ssssss.");
        add("diamond", "........", ".CCCCcc.", "CCCccccc", "tcccccct", ".tcccct.", "..tcct..", "...tt...", "........");
        add("emerald", "...NN...", "..NNnn..", ".NNnnnm.", ".Nnnnnm.", ".Nnnnnm.", ".nnnnmm.", "..nnmm..", "...mm...");
        // games
        add("dice", ".wwwwww.", "wkwwwwkw", "wwwwwwww", "wwwkkwww", "wwwkkwws", "wwwwwwws", "wkwwwwks", ".ssssss.");
        add("brush", "......EE", ".....EEe", "....EEe.", "...sse..", "..lss...", ".lll....", "llll....", "ll......");
        add("hammer", "..ssss..", ".sssssg.", ".sgsssgg", "...Eeg..", "...Ee...", "...Ee...", "...Ee...", "...ee...");
        add("house", "...rr...", "..rrrr..", ".rrrrrr.", "rrrrrrrr", ".wwwwww.", ".wbwees.", ".wwwees.", ".wwwees.");
        add("boot", ".eee....", ".EEe....", ".EEe....", ".EEe....", ".EEEeee.", ".EEEEEEe", ".xxxxxxx", "........");
        add("spark", "...Y....", "...Y....", "..YyY...", "YYyyyYY.", "..YyY...", "...Y..y.", "...Y.yyy", "......y.");
        add("hourglass", "EEEEEEEE", ".wYYYYw.", ".wyyyyw.", "..wyyw..", "..w.yw..", ".w.y..w.", ".wyyyyw.", "EEEEEEEE");
        add("wand", "......y.", "..p..yYy", "......y.", "....EE..", ".p..EE..", "...EE...", "..EE..p.", ".EE.....");
        add("gear", "...ss...", ".s.ss.s.", "..ssss..", "sss..sss", "sss..sss", "..gggg..", ".g.gg.g.", "...gg...");
        add("deal", "........", "ii....bb", "iii..bbb", ".iiiibb.", "..iiibb.", ".iiibii.", "..i.i...", "........");
        add("police", "...yy...", "y.yyyy.y", "yyyyyyyy", ".yybbyy.", ".yybbyy.", ".yyyyyh.", "..yyyh..", "...hh...");
        add("spy", "..kkkk..", "..xxxx..", "..rrrr..", "xxxxxxxx", "..iiii..", ".kkiikk.", ".xkiikx.", ".xxxxxx.");
        add("cuffs", "........", ".ss..ss.", "s..ss..s", "s..xx..s", "s..xx..s", "s..xx..s", ".gg..gg.", "........");
        add("token", "..PPPp..", ".PppppP.", "PppPpppq", "PpPPPppq", "PppPpppq", "ppppppqq", ".ppppqq.", "..qqqq..");
        add("meteor", ".......o", ".....oOo", "...oOYo.", "..EEOo..", ".EeeEo..", ".eEeee..", ".eeeEe..", "..eee...");
        add("fire", "...r....", "...rr...", "..rrr.r.", ".rroorr.", ".roooor.", ".royyor.", ".royYor.", "..ryyr..");
        add("tower", "s.s..s.s", "ssssssss", ".ssssgg.", ".sskksg.", ".ssssgg.", ".ssssgg.", ".sskkgg.", "ssskkggg");
        add("gate", "..ssss..", ".sNNNNs.", "sNNnnNNs", "sNnnnnNs", "sNnnnnNs", "sNnnnnNs", "sNnnnnNs", "sNnnnnNs");
        add("shard", "....C...", "...CCc..", "..CCcc..", "..Cccc..", ".CCcct..", ".Cccct..", "..cct...", "...t....");
        add("island", "...nn...", "..nNnn..", "nnnnnnnn", "eEEEEEEe", ".eEEEEe.", "..eEEe..", "...ee...", "........");
        add("pick", "..sssss.", ".....sss", "......ss", ".....Ess", "....E..s", "...E....", "..E.....", ".E......");
        add("bubble", "..PPPp..", ".PwwppP.", "pwwppppp", "Pwpppppq", "pppppppq", "ppkppkpq", ".ppppqq.", "..qqqq..");
        // the factory
        add("cash", "mmmmmmmm", "mnnnnnnm", "mnnNNnnm", "mnNnnNnm", "mnNnnNnm", "mnnNNnnm", "mnnnnnnm", "mmmmmmmm");
        add("vault", "xxxxxxxx", "xggggggx", "xggssggx", "xgsxxsgx", "xgsxxsgy", "xggssggx", "xggggggx", "xx....xx");
        add("factory", "..x.....", "..x..x..", "..x..x..", "r.rr.rr.", "rrrrrrrr", "ryyryyrd", "rrrrrrrd", "dddddddd");
        add("again", "..pppp.p", ".pp..ppp", "pp...ppp", "p.......", ".......p", "ppp...pp", "ppp..pp.", "p.pppp..");
        add("bag", "..eeee..", ".e....e.", ".EEEEEE.", "EEEEEEEe", "EEyyyyEe", "EEEEEEEe", "EEEEEEEe", ".eeeeee.");
        add("truck", "........", "oooooo..", "ooooooss", "oooooosb", "oooooosb", "ooooooss", "eeeeeexx", ".kk..kk.");
        add("siren", "y..yy..y", "..rrrr..", ".rRRrrr.", "yrRrrrry", ".rrrrrr.", ".rrrrrd.", "gggggggg", "xxxxxxxx");
        add("book", ".eeeeee.", "eOOOOOOe", "eOkkkkOe", "eOOOOOOe", "eOkkkOOe", "eOOOOOOe", "eeeeeeee", ".ssssss.");
        add("box", "...EE...", ".EEEEEE.", "EEEyyEEe", "eEEyyEee", "eeeEeeee", "eeeeeeee", ".eeeeee.", "...ee...");
        add("warn", "...yy...", "...yy...", "..ykky..", "..ykky..", ".yykkyy.", ".yyyyyy.", "yyykkyyy", "yyyyyyyy");
        add("moon", "..YYY...", ".YYy....", "YYy.....", "YYy.....", "YYy....y", "YYyy..yy", ".YYyyyy.", "..YYyy..");
        add("rain", "..sss...", ".sssssg.", "sssssssg", "gggggggg", "........", "b..b..b.", ".b..b..b", "........");
        add("storm", "..ggg...", ".gggggx.", "gggggggx", "xxxxxxxx", "...yy...", "..yyy...", "...yy...", "..y.....");
        add("snow", "...B....", ".B.B.B..", "..BBB...", "BBBwBBB.", "..BBB...", ".B.B.B..", "...B....", "........");
        add("coffee", "..s.s...", "...s.s..", "wwwwww..", "wwwwwwww", "wwwwww.w", "wwwwwwww", ".wwww...", "ssssss..");
        add("lemon", ".....nn.", "..yyyn..", ".yYYyyy.", "yYYyyyyh", "yYyyyyyh", "yyyyyyhh", ".yyyyhh.", "..hhhh..");
        add("cake", "...r....", "...rr...", "wwwwwwww", "wlwwlwwl", "EEEEEEEE", "wwwwwwww", "EEEEEEEE", "eeeeeeee");
        // the best three
        for (int k = 0; k < 3; k++) {
            String a = "yos".charAt(k == 0 ? 0 : k == 1 ? 2 : 1) + "", b = k == 0 ? "h" : k == 1 ? "g" : "e";
            String[][] d = {{".k.", "kk.", ".k.", "kkk"}, {"kk.", "..k", ".k.", "kkk"}, {"kkk", ".kk", "..k", "kk."}};
            String[] r = new String[8];
            r[0] = ".." + a.repeat(4) + "..";
            r[1] = "." + a.repeat(6) + ".";
            for (int y = 0; y < 4; y++) r[2 + y] = a.repeat(2) + d[k][y].replace(".", a) + a.repeat(2) + b;
            r[6] = "." + a.repeat(5) + b + ".";
            r[7] = ".." + b.repeat(4) + "..";
            add("top" + (k + 1), r);
        }
        // the connection: 1 to 4 bars
        for (int k = 1; k <= 4; k++) {
            String on = k >= 3 ? "n" : k == 2 ? "y" : "r";
            String[] r = new String[8];
            for (int y = 0; y < 8; y++) {
                StringBuilder s = new StringBuilder();
                for (int b = 0; b < 4; b++) s.append(y >= 6 - 2 * b ? (b < k ? on : "x") : ".").append('.');
                r[y] = s.toString();
            }
            add("ping" + k, r);
        }
    }

    static BufferedImage sheet() {
        BufferedImage i = new BufferedImage(8 * ROWS.size(), 8, BufferedImage.TYPE_INT_ARGB);
        for (int k = 0; k < ROWS.size(); k++) {
            String[] r = ROWS.get(k);
            if (r.length != 8) throw new IllegalStateException("icon " + NAMES.get(k));
            for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
                char c = r[y].charAt(x);
                if (c != '.') i.setRGB(8 * k + x, y, INK.get(c));
            }
            // every one takes the same room: a pixel nobody sees in the last column
            if ((i.getRGB(8 * k + 7, 7) >>> 24) == 0) i.setRGB(8 * k + 7, 7, 0x01000000);
        }
        return i;
    }
}
