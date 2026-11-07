package eu.theredline.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 3D hat models for the resource pack, built from boxes that use vanilla block textures.
 * Model space: 16 units = one block. A player's head sits at x/z 1.6..14.4, y 1.6..14.4
 * (front = north = low z), so hats sit on top from y = 14.4 upwards.
 */
public final class HatModels {
    private HatModels() {}

    private record Box(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {}

    private static final class Model {
        final List<Box> boxes = new ArrayList<>();

        Model box(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
            boxes.add(new Box(x1, y1, z1, x2, y2, z2, tex));
            return this;
        }

        /** The same box mirrored to the other side of the head (x -> 16 - x). */
        Model pair(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
            box(x1, y1, z1, x2, y2, z2, tex);
            return box(16 - x2, y1, z1, 16 - x1, y2, z2, tex);
        }

        /** A square ring (band) around the head. */
        Model ring(double y1, double y2, double inset, double thick, String tex) {
            double a = inset, b = 16 - inset;
            box(a, y1, a, b, y2, a + thick, tex);
            box(a, y1, b - thick, b, y2, b, tex);
            box(a, y1, a + thick, a + thick, y2, b - thick, tex);
            return box(b - thick, y1, a + thick, b, y2, b - thick, tex);
        }
    }

    /** id -> model (only hats with a custom model are listed). */
    public static Map<String, String> all() {
        Map<String, String> out = new LinkedHashMap<>();
        Map<String, Model> m = new LinkedHashMap<>();

        String gold = "block/gold_block", diamond = "block/diamond_block", ruby = "block/redstone_block", emerald = "block/emerald_block";

        Model crown = new Model().ring(14, 17, 1, 1.2, gold);
        for (double x : new double[]{1, 7, 13}) {
            double h = x == 7 ? 21 : 19.5;
            crown.box(x, 17, 1, x + 2, h, 2.2, gold).box(x, 17, 13.8, x + 2, h, 15, gold);
        }
        crown.box(1, 17, 7, 2.2, 19.5, 9, gold).box(13.8, 17, 7, 15, 19.5, 9, gold);
        crown.box(7.2, 15, 0.4, 8.8, 16.6, 1, diamond).box(3.5, 15, 0.4, 4.7, 16.2, 1, ruby).box(11.3, 15, 0.4, 12.5, 16.2, 1, ruby);
        crown.box(0.4, 15, 7.4, 1, 16.6, 8.6, emerald).box(15, 15, 7.4, 15.6, 16.6, 8.6, emerald);
        m.put("golden_crown", crown);

        String ice = "block/packed_ice", blue = "block/blue_ice", snow = "block/snow";
        Model iceCrown = new Model().ring(14, 16.5, 1, 1.2, ice);
        double[][] spikes = {{1, 4.5}, {4, 7}, {7, 8.5}, {10, 6.5}, {13, 4}};
        for (double[] s : spikes) {
            iceCrown.box(s[0], 16.5, 1, s[0] + 2, 16.5 + s[1], 2, blue).box(s[0] + 0.5, 16.5 + s[1], 1.2, s[0] + 1.5, 17.5 + s[1], 1.8, snow);
            iceCrown.box(s[0], 16.5, 14, s[0] + 2, 15 + s[1] * 0.7, 15, blue);
        }
        iceCrown.box(1, 16.5, 5, 2, 20, 7, blue).box(1, 16.5, 9, 2, 21.5, 11, blue).box(14, 16.5, 5, 15, 21.5, 7, blue).box(14, 16.5, 9, 15, 20, 11, blue);
        iceCrown.box(7, 15, 0.4, 9, 16.6, 1, diamond).box(3.2, 15, 0.4, 4.4, 16.2, 1, diamond).box(11.6, 15, 0.4, 12.8, 16.2, 1, diamond);
        m.put("ice_crown", iceCrown);

        Model royal = new Model().ring(14, 16.5, 1, 1.2, gold).box(2.2, 15, 2.2, 13.8, 19, 13.8, "block/red_wool");
        royal.box(7.4, 16.5, 1, 8.6, 21, 15, gold).box(1, 16.5, 7.4, 15, 21, 8.6, gold).box(6.5, 20.5, 6.5, 9.5, 22, 9.5, gold);
        royal.box(7.5, 22, 7.5, 8.5, 26, 8.5, gold).box(6.3, 24, 7.5, 9.7, 25, 8.5, gold);
        royal.box(7, 15, 0.4, 9, 16.6, 1, ruby).box(3.4, 15, 0.4, 4.6, 16.2, 1, diamond).box(11.4, 15, 0.4, 12.6, 16.2, 1, emerald);
        m.put("royal_crown", royal);

        Model halo = new Model();
        halo.box(3, 20, 3, 13, 21, 4, gold).box(3, 20, 12, 13, 21, 13, gold).box(3, 20, 4, 4, 21, 12, gold).box(12, 20, 4, 13, 21, 12, gold);
        halo.box(4, 20.1, 2.4, 12, 20.9, 3, "block/glowstone").box(4, 20.1, 13, 12, 20.9, 13.6, "block/glowstone");
        m.put("halo", halo);

        String black = "block/black_wool";
        m.put("top_hat", new Model().box(-0.5, 14, -0.5, 16.5, 15, 16.5, black).box(3, 15, 3, 13, 25, 13, black).ring(15, 17, 2.9, 0.3, "block/red_wool"));

        String purple = "block/purple_wool";
        m.put("witch_hat", new Model().box(-1.5, 14, -1.5, 17.5, 15, 17.5, black).box(3, 15, 3, 13, 18, 13, black).ring(15, 16, 2.9, 0.3, purple)
                .box(7, 15, 2.6, 9, 16.4, 2.9, gold).box(4.5, 18, 4.5, 11.5, 21, 11.5, black).box(6, 21, 6.5, 10, 24, 10.5, black)
                .box(7, 24, 8, 9, 26.5, 10.5, black).box(7.5, 26.5, 9.5, 8.5, 28, 11.5, purple));

        String brown = "block/brown_wool";
        m.put("cowboy_hat", new Model().box(-1.5, 14, 1, 17.5, 15, 15, brown).pair(-2.5, 15, 1, -0.5, 17, 15, brown)
                .box(3, 15, 3, 13, 20, 13, brown).ring(15, 16, 2.9, 0.3, black).box(6.5, 19.5, 3, 9.5, 20.1, 13, "block/dark_oak_planks"));

        String bone = "block/bone_block_side", iron = "block/iron_block";
        m.put("viking_helmet", new Model().box(1.2, 13.5, 1.2, 14.8, 17, 14.8, iron).box(3, 17, 3, 13, 19, 13, iron).ring(13.5, 14.6, 0.9, 0.4, gold)
                .box(7, 9, 0.6, 9, 14, 1.4, iron).pair(-2.5, 15, 7, 1.2, 17, 9, bone).pair(-3.5, 17, 7, -1.5, 21, 9, bone).pair(-3.2, 21, 7.3, -1.8, 23, 8.7, "block/white_wool"));

        m.put("pirate_hat", new Model().box(0, 14, 1.5, 16, 17, 14.5, black).box(3, 17, 3, 13, 19, 13, black).box(1, 17, 0.5, 15, 19.5, 2, black)
                .box(6.5, 15, 0.9, 9.5, 17.5, 1.5, "block/white_wool").box(7.4, 15.4, 0.6, 8.6, 16.2, 0.9, black).ring(14, 14.6, 0.2, 0.4, gold));

        String red = "block/red_concrete";
        m.put("devil_horns", new Model().pair(3, 14, 6, 5, 16, 9, red).pair(2.5, 16, 6.5, 4.5, 18, 8.5, red).pair(2, 18, 7, 3.6, 20, 8.2, red)
                .pair(1.8, 20, 7.2, 3, 21.5, 8, "block/black_concrete"));

        String orange = "block/orange_wool", pink = "block/pink_wool";
        m.put("cat_ears", new Model().pair(2, 14, 5, 5.5, 16, 7, orange).pair(2.5, 16, 5.3, 5, 18, 6.7, orange).pair(3, 18, 5.6, 4.5, 19.3, 6.4, orange)
                .pair(3, 14.6, 4.7, 4.5, 17, 5, pink));

        String band = "block/black_concrete", cup = "block/red_concrete";
        m.put("headphones", new Model().box(1, 15, 7, 15, 16.2, 9, band).pair(0, 8, 7, 1.6, 16, 9, band).pair(-1.4, 6, 5.5, 1.6, 11, 10.5, cup)
                .pair(-1.6, 7, 6.5, -1.4, 10, 9.5, "block/white_concrete"));

        Model flowers = new Model().ring(14, 15.4, 1, 1, "block/moss_block");
        String[] petals = {"block/red_wool", "block/yellow_wool", "block/pink_wool", "block/white_wool", "block/light_blue_wool", "block/magenta_wool"};
        double[][] spots = {{2, 0.6}, {6, 0.6}, {10, 0.6}, {13.4, 3}, {13.4, 8}, {13.4, 12}, {10, 13.4}, {5, 13.4}, {0.6, 11}, {0.6, 6}};
        for (int i = 0; i < spots.length; i++) flowers.box(spots[i][0], 14.6, spots[i][1], spots[i][0] + 2, 16.4, spots[i][1] + 2, petals[i % petals.length]);
        m.put("flower_crown", flowers);

        m.put("party_hat", new Model().box(4.5, 14, 4.5, 11.5, 17, 11.5, "block/magenta_wool").box(5.5, 17, 5.5, 10.5, 20, 10.5, "block/yellow_wool")
                .box(6.5, 20, 6.5, 9.5, 23, 9.5, "block/light_blue_wool").box(7.2, 23, 7.2, 8.8, 24.5, 8.8, "block/lime_wool")
                .box(6.6, 24.5, 6.6, 9.4, 26.5, 9.4, "block/white_wool"));

        m.put("chef_hat", new Model().box(2, 14, 2, 14, 17, 14, "block/white_concrete").box(0.8, 17, 0.8, 15.2, 22, 15.2, "block/white_wool")
                .box(2, 22, 2, 14, 23.5, 14, "block/white_wool"));

        // Christmas 2026
        String white = "block/white_wool", redWool = "block/red_wool", green = "block/lime_wool", darkGreen = "block/green_wool";
        m.put("santa_hat", new Model().ring(14, 16, 0.6, 1.4, white).box(2, 14, 2, 14, 18.5, 14, redWool).box(3.5, 18.5, 4, 12.5, 21.5, 13, redWool)
                .box(5, 21.5, 6.5, 11, 23.5, 13.5, redWool).box(6.5, 23.5, 10, 9.5, 24.5, 15, redWool).box(7, 22.5, 14.5, 9, 23.8, 17, redWool)
                .box(6.2, 20.6, 16.2, 9.8, 24, 19.6, white));
        m.put("elf_hat", new Model().ring(14, 15.6, 0.8, 1.2, "block/red_wool").box(2.5, 14, 2.5, 13.5, 18, 13.5, darkGreen)
                .box(4.5, 18, 4.5, 11.5, 21.5, 11.5, darkGreen).box(6, 21.5, 6, 10, 25, 10, green).box(7, 25, 7, 9, 28, 9, green)
                .box(7.2, 28, 7.2, 8.8, 29.6, 8.8, "block/gold_block"));
        String antler = "block/stripped_spruce_log";
        m.put("reindeer_antlers", new Model().pair(3.5, 14, 7, 5, 17, 8.6, antler).pair(2.5, 17, 7, 4, 20, 8.6, antler).pair(1, 20, 7, 2.6, 23.5, 8.6, antler)
                .pair(-0.5, 19, 7, 2.5, 20.4, 8.6, antler).pair(-1.8, 20.4, 7, -0.4, 22.6, 8.6, antler).pair(3.9, 20, 7, 5.4, 22.4, 8.6, antler)
                .pair(0.6, 23.5, 7, 2, 25, 8.6, antler).box(7.2, 15.2, 0.2, 8.8, 16.8, 0.8, "block/redstone_block"));
        String star = "block/gold_block", glow = "block/glowstone";
        m.put("star_topper", new Model().box(6.5, 22, 7.2, 9.5, 25, 8.8, glow).box(7.2, 25, 7.4, 8.8, 28.5, 8.6, star).box(7.2, 18.5, 7.4, 8.8, 22, 8.6, star)
                .box(3, 22.8, 7.4, 6.5, 24.2, 8.6, star).box(9.5, 22.8, 7.4, 13, 24.2, 8.6, star).box(4.3, 19.8, 7.4, 6.3, 22, 8.6, star)
                .box(9.7, 19.8, 7.4, 11.7, 22, 8.6, star).box(7.6, 16, 7.6, 8.4, 18.5, 8.4, "block/iron_block"));

        m.forEach((id, model) -> out.put(id, json(model)));
        return out;
    }

    private static String num(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    private static String json(Model model) {
        Map<String, String> texIds = new LinkedHashMap<>();
        for (Box b : model.boxes) texIds.putIfAbsent(b.tex, String.valueOf(texIds.size()));
        StringBuilder sb = new StringBuilder("{\"textures\":{");
        texIds.forEach((tex, id) -> sb.append('"').append(id).append("\":\"minecraft:").append(tex).append("\","));
        sb.append("\"particle\":\"minecraft:").append(model.boxes.get(0).tex).append("\"},\"elements\":[");
        for (int i = 0; i < model.boxes.size(); i++) {
            Box b = model.boxes.get(i);
            String t = "#" + texIds.get(b.tex);
            if (i > 0) sb.append(',');
            sb.append("{\"from\":[").append(num(b.x1)).append(',').append(num(b.y1)).append(',').append(num(b.z1))
                    .append("],\"to\":[").append(num(b.x2)).append(',').append(num(b.y2)).append(',').append(num(b.z2)).append("],\"faces\":{");
            String[] faces = {"north", "south", "east", "west", "up", "down"};
            for (int f = 0; f < faces.length; f++) {
                if (f > 0) sb.append(',');
                sb.append('"').append(faces[f]).append("\":{\"texture\":\"").append(t).append("\"}");
            }
            sb.append("}}");
        }
        // on the head: as modelled; in menus: tilted like a block and moved down so the hat is centred
        sb.append("],\"display\":{\"gui\":{\"rotation\":[25,200,0],\"translation\":[0,-9,0],\"scale\":[0.75,0.75,0.75]},")
                .append("\"ground\":{\"translation\":[0,-6,0],\"scale\":[0.5,0.5,0.5]},")
                .append("\"fixed\":{\"translation\":[0,-8,0],\"scale\":[0.8,0.8,0.8]}}}");
        return sb.toString();
    }
}
