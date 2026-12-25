package eu.theredline.core.spy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Find the Spy's furniture for the resource pack: desks with computers, office chairs, microscopes, flasks, server
 * racks, sofas, plants, drink machines, hospital beds, consoles, village tables, carts, cryo pods... Built from
 * boxes with vanilla block textures. Model space: 16 units = one block, the base on y = 0, centred on x/z = 8, the
 * front (where you stand or sit) facing south (+z). Shown by item displays (no display transform), scale 1.
 */
final class SpyModels {
    private SpyModels() {}

    private record Box(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {}

    private static final class Model {
        final List<Box> boxes = new ArrayList<>();

        Model box(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
            boxes.add(new Box(x1, y1, z1, x2, y2, z2, tex));
            return this;
        }

        /** The same box mirrored left and right (x -> 16 - x). */
        Model pair(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
            box(x1, y1, z1, x2, y2, z2, tex);
            return box(16 - x2, y1, z1, 16 - x1, y2, z2, tex);
        }

        String json() {
            Map<String, String> tex = new LinkedHashMap<>();
            for (Box b : boxes) tex.putIfAbsent(b.tex(), String.valueOf(tex.size()));
            StringBuilder sb = new StringBuilder("{\"textures\":{");
            for (var t : tex.entrySet()) sb.append('"').append(t.getValue()).append("\":\"minecraft:").append(t.getKey()).append("\",");
            sb.append("\"particle\":\"minecraft:").append(boxes.get(0).tex()).append("\"},\"elements\":[");
            for (int i = 0; i < boxes.size(); i++) {
                Box b = boxes.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"from\":[").append(n(b.x1())).append(',').append(n(b.y1())).append(',').append(n(b.z1())).append("],\"to\":[")
                        .append(n(b.x2())).append(',').append(n(b.y2())).append(',').append(n(b.z2())).append("],\"faces\":{");
                String v = "#" + tex.get(b.tex());
                String[] f = {"north", "south", "east", "west", "up", "down"};
                // explicit UVs inside 0..16: parts taller or wider than a block would get UVs out of range
                // (the game then throws the whole model away and shows the purple "missing" cube)
                double sx = b.x2() - b.x1(), sy = b.y2() - b.y1(), sz = b.z2() - b.z1();
                double[][] dims = {{sx, sy}, {sx, sy}, {sz, sy}, {sz, sy}, {sx, sz}, {sx, sz}};
                for (int k = 0; k < f.length; k++) {
                    double u = Math.max(0.01, Math.min(16, dims[k][0])), w = Math.max(0.01, Math.min(16, dims[k][1]));
                    sb.append(k > 0 ? "," : "").append('"').append(f[k]).append("\":{\"uv\":[0,0,").append(n(u)).append(',').append(n(w))
                            .append("],\"texture\":\"").append(v).append("\"}");
                }
                sb.append("}}");
            }
            return sb.append("]}").toString();
        }

        private static String n(double v) {
            return String.valueOf(Math.round(v * 100) / 100.0);
        }
    }

    // vanilla textures
    private static final String WHITE = "block/white_concrete", BLACK = "block/black_concrete", GRAY = "block/gray_concrete", LGRAY = "block/light_gray_concrete",
            SCREEN = "block/light_blue_concrete", SCREEN2 = "block/cyan_concrete", IRON = "block/iron_block", QUARTZ = "block/quartz_block_side",
            OAK = "block/oak_planks", SPRUCE = "block/spruce_planks", DARK = "block/dark_oak_planks", LOG = "block/spruce_log", WOOL_DARK = "block/black_wool",
            WOOL_GRAY = "block/gray_wool", WOOL_RED = "block/red_wool", WOOL_BLUE = "block/light_blue_wool", WOOL_WHITE = "block/white_wool",
            LEAVES = "block/azalea_leaves", FLOWERS = "block/flowering_azalea_leaves", POT = "block/terracotta", LIME = "block/lime_concrete",
            RED = "block/red_concrete", ORANGE = "block/orange_concrete", YELLOW = "block/yellow_concrete", GLASS = "block/glass",
            GLOW = "block/sea_lantern", HAY = "block/hay_block_side", BARREL = "block/barrel_side", APPLE = "block/red_terracotta",
            MAGENTA = "block/magenta_concrete", BLUE = "block/blue_concrete", GOLD = "block/gold_block", MOSS = "block/moss_block";

    static Map<String, String> all() {
        Map<String, Model> m = new LinkedHashMap<>();

        // a desk with a computer: top, legs, a monitor with a stand, a keyboard and a mouse
        m.put("spy_desk", new Model().box(0, 11, 2, 16, 12, 14, QUARTZ).pair(0.5, 0, 2.5, 1.5, 11, 13.5, GRAY)
                .box(1.5, 4, 3, 14.5, 5, 4, GRAY)
                .box(7, 12, 5, 9, 13.5, 7, GRAY).box(7.5, 13.5, 5.5, 8.5, 16, 6.5, GRAY)
                .box(2.5, 15, 4.6, 13.5, 23, 5.6, BLACK).box(3, 15.5, 5.6, 13, 22.5, 5.8, SCREEN).box(4, 17, 5.8, 9, 18, 5.9, SCREEN2).box(4, 19, 5.8, 11, 20, 5.9, SCREEN2)
                .box(4, 12, 8.5, 12, 12.5, 11, LGRAY).box(13, 12, 9, 14.2, 12.6, 10.8, BLACK));
        // an office chair: star base, gas spring, seat, back
        m.put("spy_chair", new Model().box(2, 0, 7, 14, 1, 9, BLACK).box(7, 0, 2, 9, 1, 14, BLACK)
                .box(7.4, 1, 7.4, 8.6, 7, 8.6, GRAY).box(3, 7, 3, 13, 9, 13, WOOL_DARK).box(3.5, 9, 12, 12.5, 20, 13.5, WOOL_DARK)
                .pair(2.5, 9, 5, 3.5, 12, 11, BLACK));
        // a microscope (stands on a counter)
        m.put("spy_microscope", new Model().box(4, 0, 4, 12, 1.5, 12, WHITE).box(9, 1.5, 7, 11, 11, 9, LGRAY)
                .box(5.5, 4, 6, 10, 5, 10, BLACK).box(6.5, 7, 7, 8.5, 13, 9, BLACK).box(6.8, 13, 7.3, 8.2, 15, 8.7, GRAY)
                .box(6.3, 5.5, 7.5, 8.3, 7, 8.5, LGRAY));
        // a rack of flasks with coloured liquids (on a counter)
        m.put("spy_flasks", new Model().box(2, 0, 5, 14, 1, 11, WHITE).box(2, 4, 7.5, 14, 4.6, 8.5, LGRAY)
                .box(3, 1, 6.5, 5.5, 6, 9.5, LIME).box(3.6, 6, 7.4, 4.9, 8, 8.6, GLASS)
                .box(6.8, 1, 6.5, 9.2, 5, 9.5, MAGENTA).box(7.4, 5, 7.4, 8.6, 8, 8.6, GLASS)
                .box(10.5, 1, 6.5, 13, 7, 9.5, SCREEN2).box(11.1, 7, 7.4, 12.4, 9, 8.6, GLASS));
        // a server rack, two blocks tall, with rows of status lights
        Model rack = new Model().box(1, 0, 2, 15, 31, 14, BLACK).box(1.5, 31, 2.5, 14.5, 32, 13.5, GRAY);
        for (int y = 3; y < 30; y += 3) {
            rack.box(2.5, y, 14, 13.5, y + 2, 14.3, GRAY);
            rack.box(3, y + 0.6, 14.3, 4, y + 1.4, 14.5, (y / 3) % 3 == 0 ? RED : LIME);
            rack.box(5, y + 0.6, 14.3, 6, y + 1.4, 14.5, LIME);
        }
        m.put("spy_rack", rack);
        // a sofa two blocks wide (cells x and x + 1), with cushions and armrests
        m.put("spy_sofa", new Model().box(1, 0, 1, 31, 3, 15, BLACK).box(1, 3, 1, 31, 7, 15, WOOL_GRAY).box(1, 7, 1, 31, 18, 5, WOOL_GRAY)
                .box(0, 3, 1, 3, 12, 15, WOOL_GRAY).box(29, 3, 1, 32, 12, 15, WOOL_GRAY)
                .box(3.5, 7, 5, 15.5, 9, 14.5, WOOL_WHITE).box(16.5, 7, 5, 28.5, 9, 14.5, WOOL_WHITE));
        // a big potted plant
        m.put("spy_plant", new Model().box(4, 0, 4, 12, 8, 12, POT).box(4.5, 8, 4.5, 11.5, 8.5, 11.5, MOSS).box(7.5, 8, 7.5, 8.5, 14, 8.5, LOG)
                .box(3, 13, 3, 13, 22, 13, LEAVES).box(5, 21, 5, 11, 26, 11, FLOWERS).box(1.5, 15, 6, 4, 20, 10, LEAVES).box(12, 15, 6, 14.5, 20, 10, LEAVES));
        // a drink machine two blocks tall: a glass front with bottles, buttons, the slot
        Model vend = new Model().box(1, 0, 2, 15, 31, 14, RED).box(2, 9, 14, 11, 29, 14.3, GLASS);
        for (int y = 10; y < 28; y += 4)
            for (int x = 3; x < 10; x += 2) vend.box(x, y, 12.5, x + 1, y + 2.5, 13.5, (x + y) % 3 == 0 ? BLUE : (x + y) % 3 == 1 ? ORANGE : LIME);
        vend.box(11.5, 18, 14, 14, 26, 14.3, BLACK).box(12, 23, 14.3, 13.5, 24.5, 14.5, LIME).box(12, 20, 14.3, 13.5, 21.5, 14.5, YELLOW)
                .box(3, 3, 14, 10, 6, 14.4, BLACK);
        m.put("spy_vending", vend);
        // a water cooler
        m.put("spy_cooler", new Model().box(4, 0, 4, 12, 14, 12, WHITE).box(5, 14, 5, 11, 15, 11, LGRAY).box(5, 15, 5, 11, 24, 11, SCREEN)
                .box(6, 24, 6, 10, 25, 10, SCREEN2).box(6, 9, 12, 7, 11, 13, BLUE).box(9, 9, 12, 10, 11, 13, RED));
        // a hospital bed, two blocks long (cells z and z + 1), the raised head end against the wall (z = 0)
        m.put("spy_bed", new Model().pair(1, 0, 1, 2, 6, 2, IRON).pair(1, 0, 30, 2, 6, 31, IRON)
                .box(1, 6, 1, 15, 8, 31, IRON).box(1.5, 8, 2, 14.5, 10, 30, WOOL_WHITE).box(1.5, 8, 2, 14.5, 14, 9, WOOL_WHITE)
                .box(3, 14, 2.5, 13, 16, 7, WOOL_BLUE).box(1, 8, 0, 15, 18, 1, IRON).box(1.5, 10, 16, 14.5, 10.8, 30, WOOL_BLUE));
        // a control console: a sloping desk full of lights and two screens
        m.put("spy_console", new Model().box(0, 0, 3, 16, 10, 13, GRAY).box(0, 10, 3, 16, 12, 9, BLACK).box(0, 10, 9, 16, 11, 14, BLACK)
                .box(1, 12, 3.5, 7.5, 20, 4.5, BLACK).box(1.5, 12.5, 4.5, 7, 19.5, 4.7, SCREEN).box(8.5, 12, 3.5, 15, 20, 4.5, BLACK).box(9, 12.5, 4.5, 14.5, 19.5, 4.7, SCREEN2)
                .box(2, 11, 10, 3, 11.5, 11, RED).box(4, 11, 10, 5, 11.5, 11, LIME).box(6, 11, 10, 7, 11.5, 11, YELLOW).box(9, 11, 10, 14, 11.3, 12.5, LGRAY));
        // a filing cabinet with drawers
        m.put("spy_cabinet", new Model().box(2, 0, 3, 14, 18, 13, LGRAY).box(3, 2, 13, 13, 5.5, 13.3, GRAY).box(3, 7, 13, 13, 10.5, 13.3, GRAY)
                .box(3, 12, 13, 13, 15.5, 13.3, GRAY).box(6.5, 3.5, 13.3, 9.5, 4.2, 13.8, IRON).box(6.5, 8.5, 13.3, 9.5, 9.2, 13.8, IRON).box(6.5, 13.5, 13.3, 9.5, 14.2, 13.8, IRON));
        // a whiteboard on legs, scribbled on
        m.put("spy_board", new Model().pair(0.5, 0, 7, 1.5, 26, 9, GRAY).box(0, 10, 7.5, 16, 26, 8.5, IRON).box(0.5, 10.5, 8.5, 15.5, 25.5, 8.7, WHITE)
                .box(2, 22, 8.7, 10, 22.6, 8.8, BLUE).box(2, 19, 8.7, 13, 19.6, 8.8, BLACK).box(2, 16, 8.7, 8, 16.6, 8.8, RED).box(9, 13, 8.7, 14, 17, 8.8, BLACK));
        // the village: a table, a chair, crates, sacks, a cart, a basket of apples
        m.put("spy_table", new Model().box(0, 12, 0, 16, 14, 16, OAK).pair(1, 0, 1, 3, 12, 3, LOG).pair(1, 0, 13, 3, 12, 15, LOG)
                .box(6, 14, 6, 10, 15, 10, WOOL_WHITE));
        m.put("spy_stool", new Model().box(3, 8, 3, 13, 10, 13, OAK).pair(3.5, 0, 3.5, 5, 8, 5, LOG).pair(3.5, 0, 11, 5, 8, 12.5, LOG).box(3, 10, 3, 13, 20, 4.5, OAK));
        m.put("spy_crates", new Model().box(0, 0, 0, 16, 10, 16, SPRUCE).box(-0.2, 4, -0.2, 16.2, 6, 16.2, DARK).box(3, 10, 3, 13, 18, 13, BARREL)
                .box(3, 18, 3, 13, 18.5, 13, SPRUCE));
        m.put("spy_sacks", new Model().box(1, 0, 2, 8, 9, 10, WOOL_WHITE).box(2, 9, 3, 7, 11, 9, HAY).box(8.5, 0, 4, 15, 8, 12, WOOL_WHITE)
                .box(9.5, 8, 5, 14, 10, 11, HAY).box(4, 9, 9, 12, 15, 15, HAY));
        // a hay cart two blocks long (cells x and x + 1), the shafts towards +x
        m.put("spy_cart", new Model().box(0, 7, 1, 26, 9, 15, SPRUCE).box(0, 9, 1, 26, 14, 2, SPRUCE).box(0, 9, 14, 26, 14, 15, SPRUCE)
                .box(0, 9, 1, 1, 14, 15, SPRUCE).box(25, 9, 1, 26, 14, 15, SPRUCE).box(1, 9, 2, 25, 16, 14, HAY)
                .box(8, 0, -0.5, 16, 8, 1, LOG).box(8, 0, 15, 16, 8, 16.5, LOG).box(26, 6, 5, 32, 7, 6, LOG).box(26, 6, 10, 32, 7, 11, LOG));
        m.put("spy_apples", new Model().box(2, 0, 2, 14, 6, 14, HAY).box(3, 6, 3, 13, 8, 13, APPLE).box(4, 8, 4, 8, 9.5, 8, RED).box(8.5, 8, 7, 12, 9.5, 11, RED));
        // the space station: a cryo pod, a bunk bed, a robot arm
        m.put("spy_cryopod", new Model().box(1, 0, 1, 15, 3, 15, IRON).box(2, 3, 2, 14, 28, 3, IRON).box(2, 3, 13, 14, 28, 14, GLASS)
                .box(2, 3, 3, 3, 28, 13, GLASS).box(13, 3, 3, 14, 28, 13, GLASS).box(1, 28, 1, 15, 31, 15, IRON).box(4, 29, 4, 12, 31.5, 12, GLOW)
                .box(5, 3, 5, 11, 20, 10, SCREEN2));
        // a bunk bed two blocks long (cells z and z + 1), pillows against the wall (z = 0)
        m.put("spy_bunk", new Model().pair(0, 0, 0, 1.5, 30, 1.5, IRON).pair(0, 0, 30.5, 1.5, 30, 32, IRON)
                .box(0, 4, 0, 16, 6, 32, IRON).box(0.5, 6, 0.5, 15.5, 8, 31.5, WOOL_GRAY).box(3, 8, 1, 13, 9.5, 5, WOOL_WHITE)
                .box(0, 18, 0, 16, 20, 32, IRON).box(0.5, 20, 0.5, 15.5, 22, 31.5, WOOL_GRAY).box(3, 22, 1, 13, 23.5, 5, WOOL_WHITE));
        m.put("spy_arm", new Model().box(3, 0, 3, 13, 3, 13, ORANGE).box(6, 3, 6, 10, 12, 10, IRON).box(5.5, 11, 5.5, 10.5, 14, 10.5, BLACK)
                .box(6.5, 13, 7, 9.5, 16, 18, ORANGE).box(6, 12, 16, 10, 15, 19, BLACK).pair(6, 9, 18, 7, 13, 20, IRON));
        // a golden statue on a plinth for the atrium of the station and the lab
        m.put("spy_globe", new Model().box(3, 0, 3, 13, 4, 13, BLACK).box(7, 4, 7, 9, 10, 9, GOLD).box(3, 10, 3, 13, 20, 13, BLUE)
                .box(2, 13, 4, 14, 17, 12, LIME).box(5, 11, 2, 11, 19, 14, BLUE).box(4, 18, 4, 9, 20, 9, WOOL_WHITE));

        more(m);
        machines(m);
        airport(m);
        winter(m);

        Map<String, String> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(k, v.json()));
        return out;
    }

    private static final String GREEN = "block/green_concrete", BRASS = "block/raw_gold_block", CARPET = "block/red_wool", LEATHER = "block/brown_wool",
            NEEDLES = "block/green_wool", SNOW = "block/snow", PINK = "block/pink_concrete", BIRCH = "block/birch_planks", PAPER = "block/white_wool",
            BLUE_WOOL = "block/blue_wool", SLIME = "block/lime_stained_glass";

    /** Small things that make the rooms, corridors and streets lived in. */
    private static void more(Map<String, Model> m) {
        m.put("spy_bin", new Model().box(4, 0, 4, 12, 11, 12, GRAY).box(3.5, 11, 3.5, 12.5, 12.5, 12.5, BLACK).box(5.5, 12.5, 6, 9, 14, 9, PAPER).box(8, 12.5, 8, 11, 13.5, 11, YELLOW));
        m.put("spy_lamp", new Model().box(5, 0, 5, 11, 1, 11, BLACK).box(7.5, 1, 7.5, 8.5, 22, 8.5, BRASS).box(4, 21, 4, 12, 28, 12, "block/ochre_froglight_side"));
        // a coffee machine and a printer (on a counter)
        m.put("spy_coffee", new Model().box(3, 0, 4, 13, 2, 12, BLACK).box(3, 2, 4, 13, 12, 8, RED).box(3, 9, 8, 13, 12, 12, RED).box(5, 8, 9, 6.5, 9, 10.5, IRON).box(9.5, 8, 9, 11, 9, 10.5, IRON)
                .box(4.8, 2, 8.7, 6.8, 5, 10.7, PAPER).box(9.2, 2, 8.7, 11.2, 5, 10.7, PAPER).box(4, 10, 12, 8, 11, 12.2, LIME));
        m.put("spy_printer", new Model().box(2, 0, 3, 14, 6, 13, LGRAY).box(3, 6, 3, 13, 7, 6, GRAY).box(4, 7, 3.5, 12, 11, 4, PAPER).box(4, 2, 13, 12, 2.5, 16, PAPER).box(10, 5, 13, 13, 5.8, 13.2, LIME));
        // the gym: a treadmill two blocks long, a rack of weights
        m.put("spy_treadmill", new Model().box(1, 0, 1, 15, 3, 31, GRAY).box(3, 3, 4, 13, 3.5, 30, BLACK).pair(1, 3, 1, 2.5, 18, 2.5, IRON).box(1, 17, 0.5, 15, 23, 2, BLACK)
                .box(4, 18, 2, 12, 22, 2.2, SCREEN2).pair(1, 14, 2.5, 2.5, 15.5, 12, BLACK));
        m.put("spy_weights", new Model().pair(0, 0, 4, 1.5, 16, 12, GRAY).box(1.5, 6, 5, 14.5, 7, 11, IRON).box(1.5, 13, 5, 14.5, 14, 11, IRON)
                .box(3, 7, 6, 6, 11, 10, BLACK).box(10, 7, 6, 13, 11, 10, BLACK).box(6, 8.5, 7.5, 10, 9.5, 8.5, IRON).box(3, 14, 6, 5.5, 18, 10, RED).box(10.5, 14, 6, 13, 18, 10, RED).box(5.5, 15.5, 7.5, 10.5, 16.5, 8.5, IRON));
        m.put("spy_telescope", new Model().pair(3, 0, 3, 4, 13, 4, DARK).box(7.5, 0, 12, 8.5, 13, 13, DARK).box(6, 13, 6, 10, 15, 10, BRASS).box(5.5, 15, 1, 10.5, 20, 12, BLUE).box(5, 14.5, -5, 11, 20.5, 1, BRASS).box(7, 16.5, 12, 9, 18.5, 16, BLACK));
        // a specimen tank, two blocks tall, with something floating in it
        m.put("spy_tank", new Model().box(1, 0, 1, 15, 5, 15, BLACK).box(2, 5, 2, 14, 27, 14, SLIME).box(1, 27, 1, 15, 31, 15, GRAY).box(6, 11, 6, 10, 17, 10, PINK).box(5, 17, 5, 11, 22, 11, PINK)
                .box(6, 19, 11, 7.3, 20.3, 11.2, BLACK).box(8.7, 19, 11, 10, 20.3, 11.2, BLACK).box(3, 2, 15, 6, 3.5, 15.3, LIME).box(8, 2, 15, 13, 3.5, 15.3, SCREEN2));
        // an upright piano two blocks wide
        m.put("spy_piano", new Model().box(1, 0, 1, 31, 20, 8, DARK).box(1, 9, 8, 31, 11, 14, DARK).pair(1, 0, 12, 2.5, 9, 14, DARK).box(29.5, 0, 12, 31, 9, 14, DARK).box(3, 11, 9, 29, 11.6, 14, PAPER)
                .box(4, 11.6, 9, 5, 12, 12, BLACK).box(7, 11.6, 9, 8, 12, 12, BLACK).box(10, 11.6, 9, 11, 12, 12, BLACK).box(14, 11.6, 9, 15, 12, 12, BLACK).box(17, 11.6, 9, 18, 12, 12, BLACK)
                .box(20, 11.6, 9, 21, 12, 12, BLACK).box(24, 11.6, 9, 25, 12, 12, BLACK).box(12, 14, 8, 20, 19, 8.4, PAPER).box(24, 20, 3, 27, 24, 6, GOLD));
        m.put("spy_bench", new Model().pair(2, 0, 4, 3.5, 7, 13, BLACK).box(28.5, 0, 4, 30, 7, 13, BLACK).box(0, 7, 4, 32, 8.5, 8, SPRUCE).box(0, 7, 9, 32, 8.5, 13, SPRUCE)
                .box(0, 11, 2, 32, 14, 3.5, SPRUCE).box(0, 15, 1.5, 32, 18, 3, SPRUCE).box(2, 8, 2.5, 3.5, 17, 4, BLACK).box(28.5, 8, 2.5, 30, 17, 4, BLACK));
        m.put("spy_scarecrow", new Model().box(7.3, 0, 7.3, 8.7, 24, 8.7, LOG).box(-6, 19, 7.4, 22, 20.5, 8.6, LOG).box(4, 11, 5.5, 12, 21, 10.5, ORANGE).box(-4, 17.5, 6, 4, 21.5, 10, ORANGE)
                .box(12, 17.5, 6, 20, 21.5, 10, ORANGE).box(4.5, 21, 4.5, 11.5, 28, 11.5, HAY).box(3, 27.5, 3, 13, 28.5, 13, LEATHER).box(5, 28.5, 5, 11, 31.5, 11, LEATHER)
                .box(5.8, 24.5, 11.5, 7, 25.7, 11.8, BLACK).box(9, 24.5, 11.5, 10.2, 25.7, 11.8, BLACK));
        m.put("spy_signpost", new Model().box(7, 0, 7, 9, 28, 9, LOG).box(2, 22, 9, 15, 26, 10, OAK).box(1, 17, 6, 13, 21, 7, BIRCH).box(4, 12, 9, 16, 16, 10, SPRUCE).box(4, 23.7, 10, 12, 24.3, 10.1, BLACK).box(6, 13.7, 10, 14, 14.3, 10.1, BLACK));
        m.put("spy_flowerbox", new Model().box(0, 0, 4, 16, 7, 12, SPRUCE).box(1, 7, 5, 15, 7.5, 11, MOSS).box(1.5, 7.5, 5.5, 5.5, 13, 10.5, FLOWERS).box(6, 7.5, 5.5, 10, 11, 10.5, LEAVES).box(10.5, 7.5, 5.5, 14.5, 13, 10.5, FLOWERS)
                .box(7, 11, 7, 9, 13.5, 9, RED).box(2.5, 13, 7, 4.5, 14.5, 9, YELLOW).box(11.5, 13, 7, 13.5, 14.5, 9, MAGENTA));
        // on a wall (the back at z = 0): a fire extinguisher, a clock, a screen, a noticeboard
        m.put("spy_extinguisher", new Model().box(4, 2, 0, 12, 15, 0.6, PAPER).box(6, 3, 0.6, 10, 12, 4, RED).box(7, 12, 1.3, 9, 13.5, 3.3, BLACK).box(9, 12.5, 1.8, 11, 13.3, 2.8, BLACK).box(6.3, 6, 4, 9.7, 9, 4.1, PAPER));
        m.put("spy_clock", new Model().box(3, 3, 0, 13, 13, 1.2, BLACK).box(4, 4, 1.2, 12, 12, 1.5, PAPER).box(7.6, 8, 1.5, 8.4, 11.3, 1.7, BLACK).box(8, 7.6, 1.5, 10.6, 8.4, 1.7, RED));
        m.put("spy_screen", new Model().box(-6, 1, 0, 22, 17, 1.5, BLACK).box(-5, 2, 1.5, 21, 16, 1.7, "block/blue_concrete").box(-3, 11, 1.7, 9, 13, 1.8, PAPER).box(-3, 8, 1.7, 13, 9, 1.8, SCREEN).box(-3, 5.5, 1.7, 11, 6.5, 1.8, SCREEN)
                .box(14, 4, 1.7, 19, 13, 1.8, YELLOW));
        m.put("spy_notice", new Model().box(-2, 1, 0, 18, 15, 1, "block/birch_planks").box(-1, 2, 1, 17, 14, 1.2, LEATHER).box(1, 7, 1.2, 6, 13, 1.4, PAPER).box(8, 8, 1.2, 12, 13, 1.4, YELLOW).box(3, 3, 1.2, 9, 6, 1.4, SCREEN).box(12.5, 3, 1.2, 16, 9, 1.4, PAPER));
    }

    /** Things that move about by themselves, and the supply crate (SpyLife). The front is where they drive to. */
    private static void machines(Map<String, Model> m) {
        m.put("spy_cleaner", new Model().box(2, 1, 2, 14, 8, 14, PAPER).box(1, 0.3, 11, 15, 2, 16, YELLOW).box(3, 8, 3, 13, 11, 12, LGRAY).box(4, 5, 14, 12, 7.5, 14.3, BLACK).box(5, 5.6, 14.3, 6.5, 7, 14.5, LIME).box(9.5, 5.6, 14.3, 11, 7, 14.5, LIME)
                .box(7, 11, 7, 9, 13, 9, ORANGE).pair(1, 0, 3, 2.5, 4, 7, BLACK));
        m.put("spy_drone", new Model().box(4, 4, 4, 12, 9, 12, IRON).box(6, 5.5, 12, 10, 8, 12.6, RED).box(-2, 7, 7.3, 18, 8, 8.7, GRAY).box(7.3, 7, -2, 8.7, 8, 18, GRAY)
                .pair(-5, 8, 5, 1, 8.5, 11, SCREEN).box(5, 8, -5, 11, 8.5, 1, SCREEN).box(5, 8, 15, 11, 8.5, 21, SCREEN).box(6.5, 2, 6.5, 9.5, 4, 9.5, GLOW));
        m.put("spy_tug", new Model().box(1, 2, 0, 15, 7, 16, YELLOW).pair(0, 0, 2, 2, 4, 6, BLACK).pair(0, 0, 10, 2, 4, 14, BLACK).box(2, 7, 1, 14, 13, 8, LEATHER).box(3, 13, 2, 12, 18, 7, BLUE).box(3, 7, 9, 13, 9, 15, BLACK)
                .box(12, 9, 13, 13, 16, 14, IRON).box(11.5, 16, 12.5, 13.5, 18, 14.5, ORANGE).box(3, 4, 16, 5, 6, 16.3, GLOW).box(11, 4, 16, 13, 6, 16.3, GLOW));
        m.put("spy_supply", new Model().box(0, 0, 0, 16, 13, 16, GREEN).box(-0.5, 5, -0.5, 16.5, 7, 16.5, YELLOW).box(-0.5, 13, -0.5, 16.5, 15, 16.5, GREEN).box(6, 7, 16.5, 10, 11, 17, GOLD).pair(2, 0, -0.4, 4, 13, 16.4, BLACK)
                .box(4, 15, 4, 12, 15.5, 12, PAPER).box(7, 15.5, 5, 9, 15.8, 11, RED).box(5, 15.5, 7, 11, 15.8, 9, RED));
    }

    private static void airport(Map<String, Model> m) {
        m.put("spy_seats", new Model().box(1, 0, 6, 3, 7, 10, IRON).box(29, 0, 6, 31, 7, 10, IRON).box(0, 6, 6, 32, 7, 10, IRON).box(0.5, 7, 3, 10, 9, 14, BLUE_WOOL).box(11, 7, 3, 21, 9, 14, BLUE_WOOL).box(22, 7, 3, 31.5, 9, 14, BLUE_WOOL)
                .box(0.5, 9, 1.5, 10, 19, 3.5, BLUE_WOOL).box(11, 9, 1.5, 21, 19, 3.5, BLUE_WOOL).box(22, 9, 1.5, 31.5, 19, 3.5, BLUE_WOOL).box(10, 9, 3, 11, 12, 13, IRON).box(21, 9, 3, 22, 12, 13, IRON));
        m.put("spy_luggage", new Model().box(1, 0.8, 3, 8, 14, 8, RED).pair(2, 0, 4, 3, 0.8, 7, BLACK).box(3, 14, 5, 4, 18, 6, IRON).box(6, 14, 5, 7, 18, 6, IRON).box(3, 18, 5, 7, 19, 6, BLACK)
                .box(8.5, 0, 5, 15, 9, 12, LEATHER).box(10.5, 9, 8, 13, 10.5, 9, DARK).box(2, 0, 9, 8, 6, 15, SCREEN2).box(1, 7, 2.9, 8, 8, 8.1, BLACK));
        m.put("spy_trolley", new Model().box(2, 2, 1, 14, 3, 15, IRON).pair(2, 0, 2, 3.5, 2, 4, BLACK).pair(2, 0, 12, 3.5, 2, 14, BLACK).pair(2, 3, 1, 3, 17, 2, IRON).box(2, 16, 0, 14, 17.5, 1.5, RED)
                .box(3, 3, 3, 13, 8, 14, BLUE).box(3.5, 8, 4, 12.5, 13, 13, ORANGE).box(5, 13, 5, 11, 16, 11, LEATHER));
        // a check-in desk: the counter towards the passengers, a screen for the clerk, a scale at the side
        m.put("spy_checkin", new Model().box(0, 0, 8, 16, 15, 14, PAPER).box(0, 15, 7, 16, 16.5, 15, DARK).box(0, 3, 14, 16, 6, 14.3, BLUE).box(3, 16.5, 9, 11, 22, 10, BLACK).box(3.5, 17, 8.8, 10.5, 21.5, 9, SCREEN)
                .box(12, 16.5, 10, 14.5, 17.5, 13, YELLOW).box(0, 0, 0, 16, 3, 8, GRAY).box(1, 3, 1, 15, 3.5, 7, BLACK));
        // a walk-through metal detector: the posts stand in the cells to the left and right
        m.put("spy_detector", new Model().box(-9, 0, 3, -5, 30, 13, LGRAY).box(21, 0, 3, 25, 30, 13, LGRAY).box(-9, 28, 3, 25, 32, 13, LGRAY).box(4, 29, 13, 12, 31, 13.3, LIME).box(-5, 6, 7, -4.6, 26, 9, SCREEN2).box(20.6, 6, 7, 21, 26, 9, SCREEN2));
        m.put("spy_xray", new Model().box(1, 0, -14, 15, 8, 30, GRAY).box(2, 8, -15, 14, 9, 31, BLACK).box(0, 8, 0, 16, 22, 16, LGRAY).box(3, 9, 16, 13, 17, 16.2, BLACK).box(3, 9, -0.2, 13, 17, 0, BLACK).box(16, 13, 3, 16.4, 20, 13, SCREEN2)
                .box(4, 9, 19, 12, 14, 25, RED).box(5, 9, -12, 11, 12, -5, LEATHER).box(2, 22, 6, 5, 24, 9, ORANGE));
        m.put("spy_belt", new Model().box(0, 0, 0, 16, 6, 16, IRON).box(0.5, 6, 0.5, 15.5, 7, 15.5, BLACK));
        m.put("spy_belt_red", new Model().box(0, 0, 0, 16, 6, 16, IRON).box(0.5, 6, 0.5, 15.5, 7, 15.5, BLACK).box(3, 7, 4, 13, 13, 12, RED).box(6, 13, 7, 10, 14, 9, BLACK));
        m.put("spy_belt_brown", new Model().box(0, 0, 0, 16, 6, 16, IRON).box(0.5, 6, 0.5, 15.5, 7, 15.5, BLACK).box(4, 7, 2, 12, 12, 13, LEATHER).box(3.9, 7, 5, 12.1, 12.1, 6, DARK));
        // the departures board, two blocks wide and two tall
        Model board = new Model().box(3, 0, 6, 5, 12, 10, GRAY).box(27, 0, 6, 29, 12, 10, GRAY).box(0, 12, 6, 32, 32, 10, BLACK).box(1, 28, 10, 31, 31, 10.2, YELLOW);
        for (int y = 14; y < 27; y += 3) board.box(2, y, 10, 10, y + 1.5, 10.2, PAPER).box(12, y, 10, 22, y + 1.5, 10.2, YELLOW).box(24, y, 10, 30, y + 1.5, 10.2, y % 2 == 0 ? LIME : RED);
        m.put("spy_departures", board);
        // a shop shelf, two blocks tall, full of boxes and bottles
        Model shelf = new Model().pair(0, 0, 2, 1, 30, 14, BIRCH).box(1, 0, 2, 15, 30, 3, BIRCH);
        String[] goods = {RED, YELLOW, SCREEN2, MAGENTA, LIME, ORANGE, BLUE, PINK};
        for (int y = 1, i = 0; y < 28; y += 7) {
            shelf.box(1, y - 1, 3, 15, y, 14, BIRCH);
            for (double x = 1.8; x < 13; x += 3.3) shelf.box(x, y, 6, x + 2.4, y + 3 + (i % 3), 12, goods[i++ * 5 % goods.length]);
        }
        m.put("spy_shelf", shelf);
        m.put("spy_perfume", new Model().box(1, 0, 3, 15, 1, 13, GLASS).box(2, 1, 5, 5, 5, 8, PINK).box(3, 5, 6, 4, 6.5, 7, GOLD).box(6.5, 1, 7, 9.5, 7, 10, SCREEN).box(7.5, 7, 8, 8.5, 8.5, 9, GOLD).box(11, 1, 5, 14, 4, 8, MAGENTA).box(12, 4, 6, 13, 5.5, 7, GOLD));
    }

    private static void winter(Map<String, Model> m) {
        // a decorated tree two blocks tall
        m.put("spy_xmastree", new Model().box(6.5, 0, 6.5, 9.5, 5, 9.5, LOG).box(0.5, 5, 0.5, 15.5, 11, 15.5, NEEDLES).box(2.5, 11, 2.5, 13.5, 17, 13.5, NEEDLES).box(4.5, 17, 4.5, 11.5, 23, 11.5, NEEDLES).box(6.3, 23, 6.3, 9.7, 27, 9.7, NEEDLES)
                .box(6.8, 27, 7.3, 9.2, 31, 8.7, GOLD).box(2, 7, 15.5, 4, 9, 16.6, RED).box(10, 6, 15.5, 12, 8, 16.6, GOLD).box(6, 13, 13.5, 8, 15, 14.6, SCREEN).box(8, 19, 11.5, 10, 21, 12.6, RED)
                .box(15.5, 7, 4, 16.6, 9, 6, SCREEN).box(-0.6, 7, 9, 0.5, 9, 11, GOLD).box(13.5, 13, 7, 14.6, 15, 9, RED).box(1.4, 13, 5, 2.5, 15, 7, MAGENTA).box(3, 7, -0.6, 5, 9, 0.5, RED));
        m.put("spy_gifts", new Model().box(1, 0, 2, 9, 7, 10, RED).box(4.2, 0, 1.9, 5.8, 7.2, 10.1, GOLD).box(0.9, 0, 5.2, 9.1, 7.2, 6.8, GOLD).box(9.5, 0, 6, 15.5, 5, 13, GREEN).box(11.8, 0, 5.9, 13.2, 5.2, 13.1, PAPER)
                .box(2, 7, 3, 7, 11, 8, SCREEN2).box(4, 7, 2.9, 5, 11.2, 8.1, PAPER).box(3, 0, 11, 8, 4, 15, MAGENTA).box(5, 0, 10.9, 6, 4.2, 15.1, GOLD));
        m.put("spy_snowman", new Model().box(1, 0, 1, 15, 12, 15, SNOW).box(3, 12, 3, 13, 21, 13, SNOW).box(4, 21, 4, 12, 28, 12, SNOW).box(3, 27.5, 3, 13, 28.5, 13, BLACK).box(5, 28.5, 5, 11, 32, 11, BLACK).box(3.5, 20, 3.5, 12.5, 22, 12.5, CARPET)
                .box(10, 13, 12.5, 12, 21, 13.8, CARPET).box(7.3, 23.5, 12, 8.7, 24.8, 16, ORANGE).box(5.4, 25, 12, 6.6, 26.2, 12.3, BLACK).box(9.4, 25, 12, 10.6, 26.2, 12.3, BLACK)
                .box(7.4, 17.5, 13, 8.6, 18.7, 13.4, BLACK).box(7.4, 14, 13, 8.6, 15.2, 13.4, BLACK).box(-6, 17, 7.4, 3, 18.2, 8.6, LOG).box(13, 17, 7.4, 22, 18.2, 8.6, LOG));
        m.put("spy_sled", new Model().pair(2, 0, 0, 3.5, 1.5, 16, RED).pair(2.2, 1.5, 3, 3.3, 5, 4, SPRUCE).pair(2.2, 1.5, 12, 3.3, 5, 13, SPRUCE).box(2, 5, 1, 5.5, 6, 15, OAK).box(6.2, 5, 1, 9.8, 6, 15, OAK).box(10.5, 5, 1, 14, 6, 15, OAK).box(1, 4, 14.5, 15, 5, 16, SPRUCE));
        // Santa's sleigh: three cells wide, the sack behind the seat; the front towards +z
        m.put("spy_sleigh", new Model().box(-6, 0, -12, -4, 2, 30, GOLD).box(20, 0, -12, 22, 2, 30, GOLD).box(-5, 2, -10, 21, 5, 24, RED).box(-6, 5, -12, -4, 14, 22, RED).box(20, 5, -12, 22, 14, 22, RED).box(-6, 5, -13, 22, 20, -11, RED)
                .box(-6, 5, 22, 22, 13, 24, RED).box(-6.5, 14, -12, -3.5, 15.5, 23, GOLD).box(19.5, 14, -12, 22.5, 15.5, 23, GOLD).box(-4, 5, 2, 20, 10, 10, LEATHER).box(-4, 10, 0, 20, 19, 2.5, LEATHER)
                .box(0, 5, -10, 16, 21, -1, "block/brown_wool").box(3, 21, -8, 9, 25, -3, GREEN).box(9, 20, -7, 14, 24, -2, SCREEN2).box(-6, 2, 28, -4, 10, 30, GOLD).box(20, 2, 28, 22, 10, 30, GOLD));
        // toys and hot chocolate (on a counter), a rocking horse
        m.put("spy_toys", new Model().box(1, 0, 4, 6, 5, 9, RED).box(6.5, 0, 3, 11, 4.5, 7.5, YELLOW).box(3.5, 5, 4, 8.5, 9.5, 8.5, BLUE).box(10, 0, 9, 14, 5, 12, LEATHER).box(10.5, 5, 9, 13.5, 8.5, 12, LEATHER).box(10.3, 8, 9.8, 11.3, 9.5, 11, LEATHER).box(12.7, 8, 9.8, 13.7, 9.5, 11, LEATHER)
                .box(2, 1, 11, 8, 4, 14, GREEN).box(2.5, 0, 10.8, 4, 1.4, 14.2, BLACK).box(6, 0, 10.8, 7.5, 1.4, 14.2, BLACK));
        m.put("spy_cocoa", new Model().box(5, 0, 4, 12, 9, 11, IRON).box(4.5, 9, 3.5, 12.5, 10, 11.5, BLACK).box(8, 10, 7, 9, 11.5, 8, BLACK).box(1, 0, 10, 4, 4, 13, RED).box(1.4, 4, 10.4, 3.6, 4.5, 12.6, PAPER).box(11, 0, 12, 14, 4, 15, GREEN).box(11.4, 4, 12.4, 13.6, 4.5, 14.6, PAPER));
        m.put("spy_horse", new Model().pair(3, 0, 0, 4.5, 1.5, 16, RED).pair(3.2, 1.5, 4, 4.8, 8, 5.5, OAK).pair(3.2, 1.5, 11, 4.8, 8, 12.5, OAK).box(4, 8, 3, 12, 13, 13, OAK).box(5.5, 13, 11, 10.5, 20, 14.5, OAK).box(6, 17, 14, 10, 20.5, 19, OAK).box(7, 13, 10, 9, 21, 11, LEATHER)
                .box(4.5, 13, 5, 11.5, 14, 10, RED).box(7, 8, 1.5, 9, 13, 3, LEATHER));
        Model cane = new Model();
        for (int y = 0; y < 26; y += 2) cane.box(7, y, 7, 9, y + 2, 9, y % 4 == 0 ? RED : PAPER);
        m.put("spy_candy", cane.box(5, 26, 7, 9, 28, 9, RED).box(3, 26, 7, 5, 28, 9, PAPER).box(1, 24, 7, 3, 28, 9, RED).box(1, 22, 7, 3, 24, 9, PAPER).box(5, 0, 5, 11, 1.5, 11, SNOW));
        m.put("spy_wreath", new Model().box(3, 3, 0, 13, 5.5, 2, NEEDLES).box(3, 10.5, 0, 13, 13, 2, NEEDLES).box(3, 5.5, 0, 5.5, 10.5, 2, NEEDLES).box(10.5, 5.5, 0, 13, 10.5, 2, NEEDLES).box(6.5, 2, 2, 9.5, 5, 3, RED).box(4, 11, 2, 5, 12, 2.6, GOLD).box(11, 11, 2, 12, 12, 2.6, GOLD).box(11, 6, 2, 12, 7, 2.6, RED).box(4, 6, 2, 5, 7, 2.6, RED));
        m.put("spy_mailbox", new Model().box(4, 0, 4, 12, 18, 12, RED).box(3.5, 18, 3.5, 12.5, 20, 12.5, RED).box(5, 13.5, 12, 11, 15, 12.3, BLACK).box(5, 7, 12, 11, 11, 12.3, PAPER).box(3.5, 0, 3.5, 12.5, 2, 12.5, BLACK).box(4, 20, 4, 12, 21, 12, SNOW));
    }
}
