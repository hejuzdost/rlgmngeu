package eu.theredline.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lobby furniture for the resource pack: benches, lamps, tables, planters, bins, signposts, the
 * gazebo and the carousel. Built from boxes that use vanilla block textures. Model space: 16 units
 * = one block, the base sits on y = 0 and the piece is centred on x/z = 8; the front (where you sit
 * or look from) faces south (+z). Shown by item displays, scaled per piece where needed.
 */
public final class DecorModels {
    private DecorModels() {}

    private record Box(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {}

    private static final class Model {
        final List<Box> boxes = new ArrayList<>();
        /** How it is held and shown (the JSON of "display"); null = only the menu view. */
        String display;

        Model display(String json) {
            display = json;
            return this;
        }

        Model box(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
            boxes.add(new Box(x1, y1, z1, x2, y2, z2, tex));
            return this;
        }

        /** The same box on both sides (x -> 16 - x). */
        Model pair(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
            box(x1, y1, z1, x2, y2, z2, tex);
            return box(16 - x2, y1, z1, 16 - x1, y2, z2, tex);
        }
    }

    private static final String IRON = "block/black_concrete", OAK = "block/spruce_planks", LIGHT = "block/glowstone", GOLD = "block/gold_block",
            WHITE = "block/white_concrete", RED = "block/red_concrete", STONE = "block/polished_andesite", MOSS = "block/moss_block";

    public static Map<String, String> all() {
        Map<String, Model> m = new LinkedHashMap<>();

        // Bublina's body, a round ball around the middle of the model, big eyes in front (south, +z)
        // and one model for every skin that can be bought for her
        for (BubbleLook.Skin s : BubbleLook.SKINS) {
            Model ball = new Model();
            String body = s.body(), eye = "block/white_concrete", pupil = "block/black_concrete";
            ball.box(5, 1, 5, 11, 15, 11, body).box(3, 3, 3, 13, 13, 13, body).box(1, 5, 5, 15, 11, 11, body).box(5, 5, 1, 11, 11, 15, body);
            ball.box(2, 4, 4, 14, 12, 12, body).box(4, 4, 2, 12, 12, 14, body).box(4, 2, 4, 12, 14, 12, body);
            ball.box(6, 13, 6, 10, 15.4, 10, s.tuft());
            ball.pair(3.5, 7, 13.5, 7.5, 12, 15.2, eye).pair(4.5, 7.6, 15.2, 6.5, 10.4, 15.6, pupil);
            ball.box(6.5, 3.6, 13, 9.5, 5, 14.8, pupil);
            m.put(s.model(), ball);
            Model bare = new Model();
            bare.box(5, 1, 5, 11, 15, 11, body).box(3, 3, 3, 13, 13, 13, body).box(1, 5, 5, 15, 11, 11, body).box(5, 5, 1, 11, 11, 15, body);
            bare.box(2, 4, 4, 14, 12, 12, body).box(4, 4, 2, 12, 12, 14, body).box(4, 2, 4, 12, 14, 12, body);
            bare.box(6, 13, 6, 10, 15.4, 10, s.tuft());
            m.put(s.bodyModel(), bare);
        }
        // her faces: the same space as the ball, drawn over the body
        String eyeWhite = "block/white_concrete", black = "block/black_concrete";
        m.put("bublina_face_open", new Model().pair(3.5, 7, 13.5, 7.5, 12, 15.2, eyeWhite).pair(4.5, 7.6, 15.2, 6.5, 10.4, 15.6, black)
                .box(6.5, 3.6, 13, 9.5, 5, 14.8, black));
        m.put("bublina_face_blink", new Model().pair(3.5, 9, 14, 7.5, 9.8, 15.3, black).box(6.5, 3.6, 13, 9.5, 5, 14.8, black));
        m.put("bublina_face_happy", new Model().pair(3.5, 9, 14.5, 4.7, 10, 15.3, black).pair(4.5, 10, 14.5, 6.5, 11, 15.3, black).pair(6.3, 9, 14.5, 7.5, 10, 15.3, black)
                .box(5.5, 3.6, 13, 10.5, 4.8, 15, black).pair(4.5, 4.8, 13, 5.5, 6.2, 15.2, black));
        m.put("bublina_face_sad", new Model().pair(3.5, 7, 13.5, 7.5, 10.5, 15.2, eyeWhite).pair(4.5, 7.3, 15.2, 6.5, 9.4, 15.6, black)
                .pair(3.2, 10.8, 14, 5.2, 11.6, 15.4, black).pair(5.2, 11.6, 14, 7.6, 12.4, 15.4, black)
                .box(6, 4.2, 13, 10, 5, 14.8, black).pair(5, 3.2, 13, 6, 4.2, 14.8, black));
        m.put("bublina_face_cross", new Model().pair(3.5, 7, 13.5, 7.5, 10.5, 15.2, eyeWhite).pair(4.5, 7.3, 15.2, 6.5, 9.4, 15.6, black)
                .pair(3.2, 11.6, 14, 5.2, 12.4, 15.4, black).pair(5.2, 10.8, 14, 7.6, 11.6, 15.4, black)
                .box(6, 4.2, 13, 10, 5, 14.8, black));
        m.put("bublina_face_sleep", new Model().pair(3.5, 8.5, 14, 7.5, 9.2, 15.3, black).box(7, 4, 13, 9, 5, 14.8, black));

        // park bench, two blocks wide: cast iron sides, wooden slats, a backrest at the back (north)
        Model bench = new Model();
        bench.pair(-7, 0, 3, -5, 7, 13, IRON).pair(-7, 7, 11, -5, 13, 13, IRON).pair(-7, 10, 3, -5, 11.5, 13, IRON);
        for (double z : new double[]{4, 6.8, 9.6}) bench.box(-8, 7, z, 24, 8.5, z + 2.4, OAK);
        for (double y : new double[]{9.5, 12.5}) bench.box(-8, y, 11.5, 24, y + 2, 13, OAK);
        m.put("decor_bench", bench);

        // street lamp (shown 1.5x): pole on a base, a glass lantern with a warm light, a cap
        Model lamp = new Model().box(5, 0, 5, 11, 2, 11, IRON).box(7, 2, 7, 9, 24, 9, IRON).box(6.5, 12, 6.5, 9.5, 13, 9.5, GOLD)
                .box(4.5, 24, 4.5, 11.5, 25, 11.5, IRON).box(5.5, 25, 5.5, 10.5, 30, 10.5, LIGHT)
                .pair(4.5, 25, 4.5, 5.5, 30, 5.5, IRON).pair(4.5, 25, 10.5, 5.5, 30, 11.5, IRON)
                .box(4, 30, 4, 12, 31, 12, IRON).box(6.5, 31, 6.5, 9.5, 32, 9.5, IRON);
        m.put("decor_lamp", lamp);

        // picnic table with a bench on each long side
        Model picnic = new Model().box(-8, 11, 2, 24, 13, 14, OAK)
                .pair(-5, 0, 5, -3, 11, 7, OAK).pair(-5, 0, 9, -3, 11, 11, OAK)
                .box(-8, 6, -6, 24, 7.5, -2, OAK).box(-8, 6, 18, 24, 7.5, 22, OAK)
                .pair(-5, 0, -5, -3, 6, -3, OAK).pair(-5, 0, 19, -3, 6, 21, OAK)
                .box(-5, 4, -4, 21, 5, 20, OAK);
        m.put("decor_picnic", picnic);

        // planter: a wooden box with moss and flowers
        Model planter = new Model().box(1, 0, 1, 15, 7, 15, "block/stripped_dark_oak_log").box(2, 7, 2, 14, 8, 14, "block/rooted_dirt")
                .box(3, 8, 3, 13, 11, 13, MOSS)
                .box(4, 11, 4, 6, 13, 6, "block/red_wool").box(9, 11, 5, 11, 13.5, 7, "block/yellow_wool")
                .box(5, 11, 9, 7, 13.5, 11, "block/white_wool").box(10, 11, 10, 12, 12.5, 12, "block/pink_wool")
                .box(7, 11.5, 7, 9, 14, 9, "block/light_blue_wool");
        m.put("decor_planter", planter);

        // bin: green with a black rim and lid
        Model bin = new Model().box(4, 0, 4, 12, 11, 12, "block/green_concrete").box(3.5, 11, 3.5, 12.5, 12, 12.5, IRON)
                .box(4.5, 12, 4.5, 11.5, 13, 11.5, IRON).box(7, 13, 7, 9, 14, 9, IRON);
        m.put("decor_bin", bin);

        // signpost: a post with three boards pointing different ways
        Model sign = new Model().box(7, 0, 7, 9, 30, 9, "block/stripped_spruce_log")
                .box(9, 24, 7.3, 18, 27, 8.7, OAK).box(-2, 19, 7.3, 7, 22, 8.7, OAK).box(7.3, 14, 9, 8.7, 17, 18, OAK)
                .box(17, 24.5, 7.1, 18, 26.5, 8.9, RED).box(-2, 19.5, 7.1, -1, 21.5, 8.9, RED).box(7.1, 14.5, 17, 8.9, 16.5, 18, RED)
                .box(6.5, 30, 6.5, 9.5, 31, 9.5, GOLD);
        m.put("decor_signpost", sign);

        // gazebo: floor (shown 3x), white posts (1.5x) and a stepped red roof (3x)
        m.put("decor_gazebo_floor", new Model().box(-8, 0, -8, 24, 1, 24, "block/stripped_spruce_log").box(-7, 1, -7, 23, 1.3, 23, OAK));
        m.put("decor_gazebo_post", new Model().box(6.5, 0, 6.5, 9.5, 2, 9.5, STONE).box(7, 2, 7, 9, 30, 9, WHITE).box(6.5, 30, 6.5, 9.5, 32, 9.5, STONE));
        m.put("decor_gazebo_roof", new Model().box(-8, 0, -8, 24, 1.2, 24, "block/dark_oak_planks").box(-6, 1.2, -6, 22, 2.8, 22, "block/red_terracotta")
                .box(-3, 2.8, -3, 19, 4.4, 19, "block/red_terracotta").box(0, 4.4, 0, 16, 6, 16, "block/red_terracotta")
                .box(3, 6, 3, 13, 7.4, 13, "block/red_terracotta").box(6, 7.4, 6, 10, 9, 10, "block/red_terracotta")
                .box(7.3, 9, 7.3, 8.7, 12, 8.7, GOLD).box(6.8, 12, 6.8, 9.2, 13, 9.2, GOLD));

        // carousel: platform (4x), centre pole (2x), striped canopy (4.5x) and horses on poles
        Model platform = new Model();
        platform.box(-6, 0, -6, 22, 1.4, 22, WHITE).box(-8, 0, -3, 24, 1.4, 19, WHITE).box(-3, 0, -8, 19, 1.4, 24, WHITE);
        platform.box(-8.1, 0.4, -3, -7.9, 1, 19, RED).box(23.9, 0.4, -3, 24.1, 1, 19, RED).box(-3, 0.4, -8.1, 19, 1, -7.9, RED).box(-3, 0.4, 23.9, 19, 1, 24.1, RED);
        m.put("decor_carousel_base", platform);
        m.put("decor_carousel_pole", new Model().box(6, 0, 6, 10, 32, 10, "block/white_concrete").box(5.5, 14, 5.5, 10.5, 16, 10.5, GOLD).box(5.5, 30, 5.5, 10.5, 32, 10.5, GOLD));
        Model canopy = new Model();
        String[] stripes = {RED, WHITE};
        for (int i = 0; i < 6; i++) {
            double inset = i * 2.6;
            canopy.box(-8 + inset, i * 1.4, -8 + inset, 24 - inset, i * 1.4 + 1.4, 24 - inset, stripes[i % 2]);
        }
        canopy.box(-8.2, -1.6, -8.2, 24.2, 0, 24.2, RED);
        canopy.box(7, 8.4, 7, 9, 11, 9, GOLD).box(6.5, 11, 6.5, 9.5, 12.5, 9.5, GOLD);
        m.put("decor_carousel_canopy", canopy);
        Model horse = new Model();
        horse.box(7.4, -10, 7.4, 8.6, 26, 8.6, GOLD);                       // pole through the horse
        horse.box(5.5, 6, 2, 10.5, 11, 14, WHITE);                           // body (head towards -z)
        horse.box(6, 10, 0, 10, 15, 3.5, WHITE).box(6.3, 13, -3, 9.7, 16, 1, WHITE);   // neck and head
        horse.box(7.2, 12, 2.5, 8.8, 17, 4.5, "block/brown_wool");          // mane
        horse.box(5.4, 10.9, 6, 10.6, 11.6, 10, RED).box(5.6, 8, 6.5, 10.4, 10.9, 9.5, RED); // saddle
        horse.pair(6, 2, 3, 7.5, 6, 4.5, WHITE).pair(6, 2, 11.5, 7.5, 6, 13, WHITE);   // legs
        horse.box(7.2, 6, 13.5, 8.8, 9.5, 16, "block/brown_wool");          // tail
        m.put("decor_carousel_horse", horse);

        // ---- Christmas: presents, candy cane, snowman, tree star, reindeer
        String[][] presents = {{"red", "block/red_wool", "block/white_wool"}, {"green", "block/green_wool", "block/gold_block"},
                {"blue", "block/blue_wool", "block/white_wool"}, {"gold", "block/yellow_wool", "block/red_wool"}};
        for (String[] pr : presents) {
            Model g = new Model().box(2, 0, 2, 14, 10, 14, pr[1]).box(1.5, 10, 1.5, 14.5, 12, 14.5, pr[1])
                    .box(7, 0, 1.9, 9, 12.1, 14.1, pr[2]).box(1.9, 0, 7, 14.1, 12.1, 9, pr[2])
                    .box(4.5, 12, 7, 7.5, 14.5, 9, pr[2]).box(8.5, 12, 7, 11.5, 14.5, 9, pr[2]).box(7, 12, 7, 9, 13.5, 9, pr[2]);
            m.put("xmas_present_" + pr[0], g);
        }
        Model cane = new Model();
        for (int y = 0; y < 22; y += 2) cane.box(7, y, 7, 9, y + 2, 9, (y / 2) % 2 == 0 ? RED : WHITE);
        cane.box(7, 22, 7, 9, 24, 9, WHITE).box(9, 22.5, 7, 11, 24.5, 9, RED).box(11, 21, 7, 13, 23.5, 9, WHITE).box(11, 19, 7, 13, 21, 9, RED);
        m.put("xmas_candycane", cane);
        String SNOW = "block/snow", COAL = "block/coal_block", STICK = "block/stripped_spruce_log";
        m.put("xmas_snowman", new Model()
                .box(3, 0, 3, 13, 9, 13, SNOW).box(4.5, 9, 4.5, 11.5, 15, 11.5, SNOW).box(5.5, 15, 5.5, 10.5, 20, 10.5, SNOW)
                .box(4.5, 20, 4.5, 11.5, 20.8, 11.5, "block/black_wool").box(6, 20.8, 6, 10, 25, 10, "block/black_wool").box(5.9, 21, 5.9, 10.1, 22, 10.1, RED)
                .box(7.5, 16.8, 10.5, 8.5, 17.8, 13.5, "block/orange_concrete")
                .box(6.4, 18, 10.4, 7.2, 18.8, 10.7, COAL).box(8.8, 18, 10.4, 9.6, 18.8, 10.7, COAL)
                .box(5.3, 14.4, 5.3, 10.7, 15.6, 10.7, RED).box(9.2, 11.5, 11.3, 10.6, 14.4, 12, RED)
                .box(7.5, 10.5, 11.4, 8.5, 11.5, 11.8, COAL).box(7.5, 12.8, 11.4, 8.5, 13.8, 11.8, COAL).box(7.6, 5, 12.9, 8.4, 6, 13.2, COAL)
                .box(-2, 12.5, 7.5, 4.5, 13.5, 8.5, STICK).box(11.5, 12.5, 7.5, 18, 13.5, 8.5, STICK)
                .box(-2, 13.5, 7.5, -1, 15.5, 8.5, STICK).box(17, 13.5, 7.5, 18, 15.5, 8.5, STICK));
        m.put("xmas_star", new Model()
                .box(5.5, 5.5, 7, 10.5, 10.5, 9, GOLD).box(7, 10.5, 7.3, 9, 15, 8.7, GOLD).box(1, 7, 7.3, 5.5, 9, 8.7, GOLD)
                .box(10.5, 7, 7.3, 15, 9, 8.7, GOLD).box(4, 1.5, 7.3, 6.5, 5.5, 8.7, GOLD).box(9.5, 1.5, 7.3, 12, 5.5, 8.7, GOLD)
                .box(7, 7, 6.6, 9, 9, 9.4, LIGHT));
        String FUR = "block/brown_terracotta", ANTLER = "block/stripped_oak_log";
        m.put("xmas_reindeer", new Model()
                .box(4, 8, 3, 12, 14, 14, FUR).box(4.5, 0, 4, 6.5, 8, 6, FUR).box(9.5, 0, 4, 11.5, 8, 6, FUR)
                .box(4.5, 0, 11, 6.5, 8, 13, FUR).box(9.5, 0, 11, 11.5, 8, 13, FUR)
                .box(6, 12, 1, 10, 19, 5, FUR).box(5.5, 17, -4, 10.5, 21, 2, FUR).box(7, 17.5, -5.2, 9, 19.5, -4, "block/redstone_block")
                .box(6, 19.5, -2, 6.6, 20.2, -1.6, COAL).box(9.4, 19.5, -2, 10, 20.2, -1.6, COAL)
                .box(5, 21, -1, 6, 26, 0, ANTLER).box(10, 21, -1, 11, 26, 0, ANTLER).box(2.5, 24, -1, 6, 25, 0, ANTLER).box(10, 24, -1, 13.5, 25, 0, ANTLER)
                .box(2.5, 25, -1, 3.5, 27, 0, ANTLER).box(12.5, 25, -1, 13.5, 27, 0, ANTLER)
                .box(4.3, 13.6, 6, 11.7, 14.2, 9, RED).box(7, 12, 14, 9, 14, 15.5, WHITE));

        // the hub's hidden presents: a box with a slightly wider lid, a ribbon round both and a bow on top
        for (String[] g : HubGifts.LOOKS) {
            String box = "block/" + g[1] + "_concrete", rib = "block/" + g[2];
            m.put("hub_gift_" + g[0], new Model()
                    .box(3, 0, 3, 13, 9, 13, box).box(2.5, 9, 2.5, 13.5, 11.5, 13.5, box)
                    .box(7, 0, 2.9, 9, 9, 13.1, rib).box(2.9, 0, 7, 13.1, 9, 9, rib)
                    .box(7, 9, 2.4, 9, 11.6, 13.6, rib).box(2.4, 9, 7, 13.6, 11.6, 9, rib)
                    .box(4, 11.6, 7.2, 7, 14, 8.8, rib).box(9, 11.6, 7.2, 12, 14, 8.8, rib).box(7, 11.6, 7, 9, 13, 9, rib)
                    .box(5, 11.6, 6.8, 6.4, 12.6, 9.2, rib).box(9.6, 11.6, 6.8, 11, 12.6, 9.2, rib));
        }

        // the Katastrofy balloon: a red balloon with a shine and a knot on a string, held up above the hand
        String red = "block/red_concrete", shine = "block/white_concrete", string = "block/white_wool";
        m.put("dis_balloon", new Model()
                .box(5, 8, 5, 11, 16, 11, red).box(4, 9, 6, 12, 15, 10, red).box(6, 9, 4, 10, 15, 12, red).box(4.5, 9.5, 4.5, 11.5, 14.5, 11.5, red)
                .box(5.5, 7.4, 5.5, 10.5, 8.2, 10.5, red).box(7.2, 6.6, 7.2, 8.8, 7.6, 8.8, red)
                .box(9.4, 13, 4.3, 10.6, 14.6, 5, shine).box(10.2, 11.6, 4.6, 10.8, 12.6, 5.2, shine)
                .box(7.75, 0, 7.75, 8.25, 6.8, 8.25, string)
                .display("\"thirdperson_righthand\":{\"rotation\":[0,0,0],\"translation\":[0,9,1],\"scale\":[0.9,0.9,0.9]},"
                        + "\"thirdperson_lefthand\":{\"rotation\":[0,0,0],\"translation\":[0,9,1],\"scale\":[0.9,0.9,0.9]},"
                        + "\"firstperson_righthand\":{\"rotation\":[0,-20,0],\"translation\":[0,5,0],\"scale\":[0.6,0.6,0.6]},"
                        + "\"firstperson_lefthand\":{\"rotation\":[0,20,0],\"translation\":[0,5,0],\"scale\":[0.6,0.6,0.6]},"
                        + "\"ground\":{\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]},"
                        + "\"gui\":{\"rotation\":[20,200,0],\"translation\":[0,-1,0],\"scale\":[0.8,0.8,0.8]}"));

        // Katastrofy: the coins on the ground (a round disc with a raised middle), the first aid kit, the umbrella
        String[][] coins = {{"bronze", "block/copper_block", "block/cut_copper"}, {"silver", "block/iron_block", "block/white_concrete"}, {"gold", "block/gold_block", "block/raw_gold_block"}};
        for (String[] c : coins) m.put("dis_coin_" + c[0], new Model()
                .box(4, 1, 7, 12, 15, 9, c[1]).box(1, 4, 7, 15, 12, 9, c[1]).box(2, 2.5, 7, 14, 13.5, 9, c[1])
                .box(5, 4, 6.4, 11, 12, 9.6, c[2]).box(4, 5, 6.4, 12, 11, 9.6, c[2]).box(7, 5.5, 6, 9, 10.5, 10, c[1]));
        m.put("dis_coin_rainbow", new Model()
                .box(4, 1, 7, 12, 3, 9, "block/purple_concrete").box(2, 3, 7, 14, 5, 9, "block/blue_concrete").box(1, 5, 7, 15, 7, 9, "block/light_blue_concrete")
                .box(1, 7, 7, 15, 9, 9, "block/lime_concrete").box(1, 9, 7, 15, 11, 9, "block/yellow_concrete").box(2, 11, 7, 14, 13, 9, "block/orange_concrete")
                .box(4, 13, 7, 12, 15, 9, "block/red_concrete")
                .box(7, 4.5, 6.2, 9, 11.5, 9.8, WHITE).box(4.5, 7, 6.2, 11.5, 9, 9.8, WHITE).box(5.8, 5.8, 6.4, 10.2, 10.2, 9.6, WHITE));
        m.put("dis_medkit", new Model().box(1, 2, 4, 15, 12, 12, WHITE).box(1.5, 6.6, 3.8, 14.5, 7.2, 12.2, "block/light_gray_concrete")
                .box(7, 3.5, 3.6, 9, 10.5, 12.4, RED).box(4.5, 6, 3.6, 11.5, 8, 12.4, RED).box(6, 12, 7, 7, 14, 9, IRON).box(9, 12, 7, 10, 14, 9, IRON).box(6, 14, 7, 10, 15, 9, IRON)
                .display("\"thirdperson_righthand\":{\"rotation\":[0,90,0],\"translation\":[0,1,1],\"scale\":[0.5,0.5,0.5]},"
                        + "\"firstperson_righthand\":{\"rotation\":[0,-60,0],\"translation\":[0,3,0],\"scale\":[0.5,0.5,0.5]},"
                        + "\"gui\":{\"rotation\":[20,200,0],\"scale\":[0.85,0.85,0.85]}"));
        Model umbrella = new Model().box(7.6, -6, 7.6, 8.4, 13, 8.4, "block/dark_oak_planks").box(7.6, -7, 7.6, 10.4, -6, 8.4, "block/dark_oak_planks").box(7.4, 14, 7.4, 8.6, 15.5, 8.6, IRON);
        for (int k = 0; k < 4; k++) {
            double r = 14 - k * 3.4, y = 10 + k * 1.1;
            umbrella.box(8 - r, y, 8 - r * 0.62, 8 + r, y + 1.1, 8 + r * 0.62, k % 2 == 0 ? RED : WHITE).box(8 - r * 0.62, y, 8 - r, 8 + r * 0.62, y + 1.1, 8 + r, k % 2 == 0 ? RED : WHITE);
        }
        String held = "\"rotation\":[0,0,0],\"translation\":[0,14,2],\"scale\":[1,1,1]";
        m.put("dis_umbrella", umbrella.display("\"thirdperson_righthand\":{" + held + "},\"thirdperson_lefthand\":{" + held + "},"
                + "\"firstperson_righthand\":{\"rotation\":[0,0,0],\"translation\":[2,9,0],\"scale\":[0.6,0.6,0.6]},\"firstperson_lefthand\":{\"rotation\":[0,0,0],\"translation\":[2,9,0],\"scale\":[0.6,0.6,0.6]},"
                + "\"gui\":{\"rotation\":[20,200,0],\"translation\":[0,-1,0],\"scale\":[0.55,0.55,0.55]}"));

        Map<String, String> out = new LinkedHashMap<>();
        m.forEach((id, model) -> out.put(id, json(model)));
        // the Party Games stadium and arenas
        out.putAll(PartyModels.all());
        // the statues of the lobby
        out.putAll(HubModels.all());
        return out;
    }

    private static String num(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(Math.round(d * 1000) / 1000.0);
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
        sb.append("],\"display\":{").append(model.display != null ? model.display : "\"gui\":{\"rotation\":[25,200,0],\"translation\":[0,-4,0],\"scale\":[0.5,0.5,0.5]}").append("}}");
        return sb.toString();
    }
}
