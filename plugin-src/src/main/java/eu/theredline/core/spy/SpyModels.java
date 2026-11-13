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

        Map<String, String> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(k, v.json()));
        return out;
    }
}
