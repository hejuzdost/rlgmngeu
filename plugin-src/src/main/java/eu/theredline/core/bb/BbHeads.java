package eu.theredline.core.bb;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import eu.theredline.core.Items;
import eu.theredline.core.Lang;
import eu.theredline.core.RedlineCore;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The heads of Build Battle: our own, drawn here into the resource pack (a head's profile can name a texture of the
 * pack), Mojang's decorative ones (MHF_*), and anybody's by name or by a head code. All of them are placed like blocks.
 */
public final class BbHeads {
    enum Cat { FOOD, THINGS, ANIMALS, FACES }

    /** How the letters look: their block and their ink. */
    enum Ink {
        WOOD(0xC89A5C, 0x4A2C14, Material.OAK_PLANKS), WHITE(0xF2F2F2, 0x24242C, Material.WHITE_CONCRETE), BLACK(0x202026, 0xF6F6F6, Material.BLACK_CONCRETE),
        RED(0xC8322C, 0xFFFFFF, Material.RED_CONCRETE), GOLD(0xF2B824, 0x5A3208, Material.GOLD_BLOCK);

        final int block, ink;
        final Material icon;

        Ink(int block, int ink, Material icon) {
            this.block = block;
            this.ink = ink;
            this.icon = icon;
        }
    }

    /** Faces are 8 rows of 8 colours (see {@link #COLORS}); one letter fills the whole face. */
    record Head(String id, String cs, String en, Cat cat, String front, String side, String top, String bottom, String back) {}

    static final List<Head> ALL = new ArrayList<>();
    private static final Map<Character, Integer> COLORS = new HashMap<>();

    static {
        String c = "k1c1c22 K3c3c46 g7c7c88 lb9b9c4 wf5f5f5 rd43a32 R8e2020 of08a24 Ob85a10 yffd83a Yd09a14 n5cc23c N2f7a26 c4fd6e0 b3a78e0 B1f3f8a pb060e0 P6a2c9a if7a0c4 Id8609a "
                + "td9a566 Ta8703a D6b4220 E3f2712 sf2c8a0 Sd8a078 efff2cc mffe08a";
        for (String s : c.split(" ")) COLORS.put(s.charAt(0), Integer.parseInt(s.substring(1), 16));

        // food
        head("burger", "Hamburger", "Burger", Cat.FOOD, "tttttttt tettettt tttttetT nnnnnnnn rrnrrrnr DDDDDDDD yDDyyDDy TttttttT", "", "tttttttt tettettt tttttttt tetttett ttttettt tettttet tttetttt tttttttt", "T", "");
        head("donut", "Růžový donut", "Pink donut", Cat.FOOD, "iiiiiiii iiwiiyii iciiiiii iiiiibii tiitiiti tttttttt tttttttt TTTTTTTT", "", "iiiiiiii iwiiyiii iiiiiici ibiEEiii iiiEEiwi iyiiiiii iiiciiyi iiiiiiii", "tttttttt tttttttt tttttttt tttEEttt tttEEttt tttttttt tttttttt tttttttt", "");
        head("choc_donut", "Čokoládový donut", "Chocolate donut", Cat.FOOD, "DDDDDDDD DDwDDyDD DiDDDDcD DDDDDDDD tDDtDDtD tttttttt tttttttt TTTTTTTT", "", "DDDDDDDD DwDDyDDD DDDDDDiD DcDEEDDD DDDEEDwD DyDDDDDD DDDiDDcD DDDDDDDD", "t", "");
        head("cheese", "Sýr", "Cheese", Cat.FOOD, "yyyyyyyy yyYyyyyy yyyyyYYy yYYyyYYy yYYyyyyy yyyyyyyy yyyyYyyY YYYYYYYY", "", "yyyyyyyy yyyYyyyy yyyyyyyy yYYyyyyy yYYyyyYy yyyyyyyy yyyyYyyy yyyyyyyy", "Y", "");
        head("sushi", "Sushi", "Sushi", Cat.FOOD, "wwwwwwww NNNNNNNN NNkNNNNN NNNNNkNN NNNNNNNN NkNNNNkN NNNNNNNN wwwwwwww", "", "NNNNNNNN NwwwwwwN NwwoowwN NwooomwN NwoonnwN NwwnnwwN NwwwwwwN NNNNNNNN", "w", "");
        head("pizza", "Krabice s pizzou", "Pizza box", Cat.FOOD, "wwwwwwww wwwwwwww wrrrrrrw wrwrwrrw wrrrrrrw wwwwwwww llllllll llllllll", "w", "wwwwwwww wwtttTww wtyyrytw wtryyytw wtyyrytw wtyryytw wwttttww wwwwwwww", "l", "w");
        head("bread", "Bochník chleba", "Loaf of bread", Cat.FOOD, "TTTTTTTT TttttttT tttttttt tttttttt tettttet tettttet tttttttt TTTTTTTT", "", "TTTTTTTT TttettTT TttettTT tttttttt TtetttTT TtettttT tttttttt TTTTTTTT", "T", "");
        head("popcorn", "Popcorn", "Popcorn", Cat.FOOD, "eemeemee memeeeme rwrwrwrw rwrwrwrw rwrwrwrw rwrwrwrw rwrwrwrw rwrwrwrw", "", "emeemeee eeemeeme meeeemee eemeeeem eeeemeee emeeeeme eeemeeee meeemeem", "r", "");
        head("cola", "Kola", "Cola", Cat.FOOD, "llllllll rrrrrrrr rrrwwrrr rrwrrwrr wwrrrrww rrrrrrrr rrrrrrrr llllllll", "", "llllllll lggggggl lgllllgl lgllkkgl lglkkkgl lgllllgl lggggggl llllllll", "l", "");
        head("coffee", "Kelímek s kávou", "Cup of coffee", Cat.FOOD, "wwwwwwww llllllll eeeeeeee TTTTTTTT TTnnnnTT TTnNNnTT TTTnnTTT eeeeeeee", "wwwwwwww llllllll eeeeeeee TTTTTTTT TTTTTTTT TTTTTTTT TTTTTTTT eeeeeeee", "wwwwwwww wllllllw wlwwwwlw wlwwwwlw wlwwwwlw wlwkkwlw wllllllw wwwwwwww", "e", "");
        head("cupcake", "Muffin", "Cupcake", Cat.FOOD, "iiiriiii iiwiiiyi iiiiiiii IiiIiiIi bcbcbcbc bcbcbcbc bcbcbcbc bcbcbcbc", "", "iiiiiiii iwiiiici iiiIIiii iiIrrIii iiIrrIii iciIIiyi iiiiiiii iiiiiwii", "b", "");
        head("pancakes", "Lívance", "Pancakes", Cat.FOOD, "oooOoooo ttoOttOt TTTOTTTT tttttttt TTTTTTTT tttttttt TTTTTTTT tttttttt", "", "tooooott oooooooo oooyyooo ooyyyyoo ooyyyyoo oooyyooo tooooooo ttoooott", "T", "");
        head("orange", "Pomeranč", "Orange", Cat.FOOD, "oooooooo ooyooooo oooooooo ooooooOo oOoooooo oooooooo ooooOooo OOOOOOOO", "", "oooooooo ooooooOo ooonnooo oonNNnoo oonNNnoo ooonnooo oOoooooo oooooooo", "O", "");
        head("strawberry", "Jahoda", "Strawberry", Cat.FOOD, "nnNnnnNn rnrrnrrn ryrrrryr rrrryrrr rrrrrrrr ryrrryrr rrrrrrrr RRyRRRyR", "", "nnrnnrnn nnnnnnnn rnnNNnnr nnNNNNnn nnNNNNnn rnnNNnnr nnnnnnnn nnrnnrnn", "R", "");
        head("pineapple", "Ananas", "Pineapple", Cat.FOOD, "nNnnNnnN yOyyOyyO OyOOyOOy yOyyOyyO OyOOyOOy yOyyOyyO OyOOyOOy YYYYYYYY", "", "nNnnnnNn NnnNNnnN nnNnnNnn nNnNNnNn nNnNNnNn nnNnnNnn NnnNNnnN nNnnnnNn", "Y", "");
        head("chocolate", "Čokoláda", "Chocolate", Cat.FOOD, "DDDEDDDE DTDEDTDE DDDEDDDE EEEEEEEE rrrrrrrr ryyyyyyr rrrrrrrr RRRRRRRR", "", "DDDEDDDE DTDEDTDE DDDEDDDE EEEEEEEE DDDEDDDE DTDEDTDE DDDEDDDE EEEEEEEE", "r", "");
        head("egg", "Volské oko", "Fried egg", Cat.FOOD, "wwwwwwww wllwwwlw KKKKKKKK KKKKKKKK KKKKKKKK KKKKKKKK KKKKKKKK kkkkkkkk", "", "KwwwwwwK wwwwwwww wwyyyyww wyymyyyw wyyyyyyw wwyyyywK wwwwwwww KKwwwwwK", "k", "");
        head("jam", "Marmeláda", "Jam", Cat.FOOD, "rwrwrwrw wrwrwrwr RRRRRRRR RwwwwwwR RwwrrwwR RwwwnwwR RwwwwwwR RRRRRRRR", "rwrwrwrw wrwrwrwr RRRRRRRR RrRRRRRR RrRRRRRR RRRRRRRR RRRRRRRR RRRRRRRR", "rwrwrwrw wrwrwrwr rwrwrwrw wrwrwrwr rwrwrwrw wrwrwrwr rwrwrwrw wrwrwrwr", "R", "");

        // things
        head("tv", "Televize", "TV", Cat.THINGS, "DDDDDDDD DccccccD DcwcccyD DccccccD DnnNnnnD DNnnnNnD DDDDDDDD DkkDDrnD", "D", "DDDDDDDD DDDDDDDD DDDDDDDD DDDDDDDD DDDDDDDD DDKKKKDD DDDDDDDD DDDDDDDD", "D", "DDDDDDDD DKKKKKKD DKkKkKKD DKKKKKKD DKkKkKKD DKKKKKKD DDDDDDDD DDDDDDDD");
        head("computer", "Počítač", "Computer", Cat.THINGS, "llllllll lkkkkkkl lknkkkkl lknnkkkl lknnnkkl lkkkkkkl llllllll lgggglrl", "l", "llllllll lggllggl lggllggl llllllll llllllll llllllll llllllll llllllll", "l", "llllllll lggglggl lggglggl llllllll lkkkkkkl lkkkkkkl llllllll llllllll");
        head("radio", "Rádio", "Radio", Cat.THINGS, "RRRRRRRR ReeeeerR RrrrrrrR RkgkkgkR RgkggkgR RkgkkgkR RrryrrwR RRRRRRRR", "R", "RRRRRRRR RrrrrrrR RrkkkkrR RrrrrrrR RrrrrrrR RrrrrrrR RrrrrrrR RRRRRRRR", "R", "R");
        head("speaker", "Reproduktor", "Speaker", Cat.THINGS, "kkkkkkkk kkKggKkk kkgkkgkk kkKggKkk kKggggKk kgglwggk kggllggk kKggggKk", "k", "k", "k", "k");
        head("camera", "Fotoaparát", "Camera", Cat.THINGS, "kkkrkkkk kwwkkkkk kkkKKkkk gkKccKkg gkKwcKkg gkkKKkkg kkkkkkkk KKKKKKKK", "kkkkkkkk kkkkkkkk kkkkkkkk gggggggg gggggggg gggggggg kkkkkkkk KKKKKKKK", "kkkkkkkk krkkkklk kkkkkkkk kkkkkkkk kkkggkkk kkkggkkk kkkkkkkk kkkkkkkk", "K", "kkkkkkkk kkkkkkkk kKKKKkrk kKcbKkkk kKbcKkkk kKKKKkkk kkkkkkkk KKKKKKKK");
        head("books", "Štos knih", "Pile of books", Cat.THINGS, "RRRRRRRR RRyyyyRR RRRRRRRR BBBBBBBB BwwBBwwB NNNNNNNN NNyyyyNN NNNNNNNN", "RRRRRRRR eeeeeeee RRRRRRRR BBBBBBBB eeeeeeee NNNNNNNN eeeeeeee NNNNNNNN", "RRRRRRRR RrrrrrrR RryyyyrR RrrrrrrR RrryyrrR RrrrrrrR RrrrrrrR RRRRRRRR", "N", "RRRRRRRR eeeeeeee RRRRRRRR BBBBBBBB eeeeeeee NNNNNNNN eeeeeeee NNNNNNNN");
        for (String[] g : new String[][]{{"red", "Červený dárek", "Red present", "r", "y"}, {"green", "Zelený dárek", "Green present", "N", "w"}, {"blue", "Modrý dárek", "Blue present", "b", "w"}, {"gold", "Zlatý dárek", "Gold present", "y", "r"}, {"pink", "Růžový dárek", "Pink present", "i", "p"}}) {
            String a = g[3], b = g[4], row = a + a + a + b + b + a + a + a, all = b.repeat(8);
            head("gift_" + g[0], g[1], g[2], Cat.THINGS, String.join(" ", row, row, row, all, row, row, row, row), "",
                    String.join(" ", row, a + b + b + b + b + b + b + a, row, all, all, row, a + b + b + b + b + b + b + a, row), a, "");
        }
        head("dice", "Hrací kostka", "Dice", Cat.THINGS, "wwwwwwww wrrwwrrw wrrwwrrw wwwwwwww wwwwwwww wrrwwrrw wrrwwrrw wwwwwwww", "wwwwwwww wkkwwwww wkkwwwww wwwkkwww wwwkkwww wwwwwkkw wwwwwkkw wwwwwwww", "wwwwwwww wwwwwwww wwwwwwww wwwrrwww wwwrrwww wwwwwwww wwwwwwww wwwwwwww", "wkkwwkkw wkkwwkkw wwwwwwww wkkwwkkw wkkwwkkw wwwwwwww wkkwwkkw wkkwwkkw", "wwwwwwww wkkwwwww wkkwwwww wwwwwwww wwwwwwww wwwwwkkw wwwwwkkw wwwwwwww");
        head("cube", "Hlavolam", "Puzzle cube", Cat.THINGS, "rrkyykbb rrkyykbb kkkkkkkk wwkrrkoo wwkrrkoo kkkkkkkk nnkwwkrr nnkwwkrr", "bbkookyy bbkookyy kkkkkkkk nnkbbkww nnkbbkww kkkkkkkk rrkyyknn rrkyyknn", "yykwwknn yykwwknn kkkkkkkk ookyykrr ookyykrr kkkkkkkk bbknnkoo bbknnkoo", "wwkbbkrr wwkbbkrr kkkkkkkk yykwwkoo yykwwkoo kkkkkkkk rrknnkbb rrknnkbb", "");
        head("football", "Fotbalový míč", "Football", Cat.THINGS, "wwwwwwww wwwkkwww wwkkkkww wwkkkkww wwwkkwww wwwwwwww kwwwwwwk kkwwwwkk", "", "kwwwwwwk wwwwwwww wwwkkwww wwkkkkww wwkkkkww wwwkkwww wwwwwwww kwwwwwwk", "", "");
        head("basketball", "Basketbalový míč", "Basketball", Cat.THINGS, "oookkooo okokkoko okokkoko kkkkkkkk kkkkkkkk okokkoko okokkoko oookkooo", "", "", "", "");
        head("globe", "Glóbus", "Globe", Cat.THINGS, "bbwwwbbb bnnbbnnb bnnnbnnn bbnnbbnb bbbnbbbb bbnnnbbb bbnnbbnb bbbwwbbb", "bbbwwbbb bbnnnnbb nbbnnnnb nnbbnnbb bnnbbnbb bnbbbbbb bbbbnnbb bbwwwbbb", "wwwwwwww wwwwbwww wbwwwwww wwwwwwww wwwwwwww wwwwwwbw wwbwwwww wwwwwwww", "w", "bbbwwbbb bbbbbbbb bnnbbbbb bbnbbnnb bbbbnnnb bbbbbnbb bnbbbbbb bbwwwbbb");
        head("clock", "Hodiny", "Clock", Cat.THINGS, "TTTTTTTT TwwkwwwT TwwkwwwT TwwkwwwT TkwkkkwT TwwwwwwT TwwwkwwT TTTTTTTT", "T", "T", "T", "T");
        head("safe", "Trezor", "Safe", Cat.THINGS, "KKKKKKKK KggggggK KggllggK KglkklgK KglkklgK KggllggK KggggggK KKKKKKKK", "K", "K", "K", "K");
        head("washer", "Pračka", "Washing machine", Cat.THINGS, "wwwwwwww wlbwwwrw wwwggwww wwgccgww wgcbbcgw wgcbbcgw wwgccgww wwwggwww", "w", "w", "l", "l");
        head("oven", "Trouba", "Oven", Cat.THINGS, "gkgkgkgk llllllll kkkkkkkk kookkook kooooook kkkkkkkk llllllll gggggggg", "l", "KKKKKKKK KrrKKrrK KrrKKrrK KKKKKKKK KKKKKKKK KrrKKrrK KrrKKrrK KKKKKKKK", "g", "g");
        head("traffic", "Semafor", "Traffic light", Cat.THINGS, "kkkrrkkk kkrrrrkk kkkrrkkk kkkyykkk kkkyykkk kkknnkkk kknnnnkk kkknnkkk", "k", "k", "k", "k");
        head("drum", "Buben", "Drum", Cat.THINGS, "yyyyyyyy rwrrrrwr rrwrrwrr rrrwwrrr rrrwwrrr rrwrrwrr rwrrrrwr yyyyyyyy", "", "yyyyyyyy yeeeeeey yeeeeeey yeeeeeey yeeeeeey yeeeeeey yeeeeeey yyyyyyyy", "e", "");
        head("chest", "Truhla s pokladem", "Treasure chest", Cat.THINGS, "yTTTTTTy yTTTTTTy yTTTTTTy yyyllyyy yTTllTTy yTTTTTTy yTTTTTTy yyyyyyyy", "yTTTTTTy yTTTTTTy yTTTTTTy yyyyyyyy yTTTTTTy yTTTTTTy yTTTTTTy yyyyyyyy", "yTTTTTTy yTTTTTTy yTTTTTTy yTTTTTTy yTTTTTTy yTTTTTTy yTTTTTTy yTTTTTTy", "T", "");
        head("backpack", "Batoh", "Backpack", Cat.THINGS, "bbbbbbbb bbbbbbbb BBByyBBB bbbbbbbb bBBBBBBb bBbyybBb bBbbbbBb BBBBBBBB", "bbbbbbbb bbbbbbbb BBBBBBBB bbbbbbbb bbBBBBbb bbBBBBbb bbBBBBbb BBBBBBBB", "bbbbbbbb bbbbbbbb bbbTTbbb bbbbbbbb bbbbbbbb bbbbbbbb bbbbbbbb bbbbbbbb", "B", "bbbbbbbb bTbbbbTb bTbbbbTb bTbbbbTb bTbbbbTb bTbbbbTb bbbbbbbb BBBBBBBB");
        head("orb", "Křišťálová koule", "Crystal ball", Cat.THINGS, "PPppppPP PpwppppP pwppcppp pppcccpp ppcccppp pppcpppp PppppppP DDDDDDDD", "", "PPppppPP PppwwppP ppwpcppp ppppccpp ppccpppp pppcpppp PppppppP PPppppPP", "D", "");
        head("robot", "Robot", "Robot", Cat.FACES, "llllllll lggggggl lcclccll lkclkcll llllllll lkkkkkkl lklklkkl llllllll", "llllllll lggggggl lgkkkkgl lgkrrkgl lgkrrkgl lgkkkkgl lggggggl llllllll", "llllllll llllllll llggggll llgrrgll llgrrgll llggggll llllllll llllllll", "g", "llllllll lggggggl lgkgkggl lggggggl lgkgkggl lggggggl llllllll llllllll");

        // animals
        head("panda", "Panda", "Panda", Cat.ANIMALS, "wwwwwwww wwwwwwww wkkwwkkw kkkwwkkk kwkwwkwk wwwkkwww wwkwwkww wwwwwwww", "w", "kkwwwwkk kkwwwwkk wwwwwwww wwwwwwww wwwwwwww wwwwwwww wwwwwwww wwwwwwww", "w", "w");
        head("fox", "Liška", "Fox", Cat.ANIMALS, "oooooooo oooooooo okooooko okooooko wwooooww wwwkkwww wwwwwwww owwwwwwo", "oooooooo oooooooo oooooooo oooooooo wwoooooo wwwooooo wwwwoooo oooooooo", "kkooookk Oooooooo oooooooo oooooooo oooooooo oooooooo oooooooo oooooooo", "w", "o");
        head("penguin", "Tučňák", "Penguin", Cat.ANIMALS, "kkkkkkkk kkwkkwkk kwwwwwwk wkwwwwkw wwwoowww wwooooww wwwwwwww kwwwwwwk", "k", "k", "w", "k");
        head("owl", "Sova", "Owl", Cat.ANIMALS, "DTTTTTTD TyyTTyyT ykkyykky ykkyykky TyyooyyT TTTooTTT tTtTtTtT TtTtTtTt", "TTTTTTTT TDTTTDTT TTTTTTTT TTDTTTDT TTTTTTTT TDTTTDTT TTTTTTTT TTDTTTDT", "DTTTTTTD DDTTTTDD TTTTTTTT TTDTTDTT TTTTTTTT TDTTTTDT TTTTTTTT TTTTTTTT", "t", "TTTTTTTT TDTTTDTT TTTTTTTT TTDTTTDT TTTTTTTT TDTTTDTT TTTTTTTT TTDTTTDT");
        head("frog", "Žába", "Frog", Cat.ANIMALS, "wwwnnwww wkwnnwkw wwwnnwww nnnnnnnn NNNNNNNN nnnnnnnn mmmmmmmm mmmmmmmm", "nnnnnnnn nnnnnnnn nnNnnnnn nnnnnnNn NNNNnnnn nnnnnnnn mmmnnnnn mmmmnnnn", "nnnnnnnn nNnnnnnn nnnnnNnn nnnnnnnn nnNnnnnn nnnnnnNn nnnnnnnn nnnnnnnn", "m", "n");
        head("cat", "Kočka", "Cat", Cat.ANIMALS, "gKggggKg gggKKggg gggggggg gnkggnkg gggiiggg wgwkkwgw ggwwwwgg gggggggg", "gKgggKgg gKgggKgg gggggggg gKgggKgg gKgggKgg gggggggg gggggggg gggggggg", "KKggggKK giggggig ggKggKgg gggggggg gKggggKg gggggggg ggKggKgg gggggggg", "w", "gKgggKgg gKgggKgg gggggggg gKgggKgg gKgggKgg gggggggg gggggggg gggggggg");
        head("dog", "Pes", "Dog", Cat.ANIMALS, "tttttttt tttttttt DkttttkD DkttttkD DttwwttD twwkkwwt twwwwwwt ttwiiwtt", "tttttttt ttDDDttt ttDDDttt ttDDDttt ttDDDttt tttttttt tttttttt tttttttt", "tttttttt tttttttt DDttttDD DDttttDD tttttttt tttttttt tttttttt tttttttt", "w", "t");
        head("lion", "Lev", "Lion", Cat.ANIMALS, "OOOOOOOO OyyyyyyO OykyykyO OykyykyO OyyDDyyO OywwwwyO OywkkwyO OOOOOOOO", "OOOOOOOO OOOOOOOO OOTOOOTO OOOOOOOO OTOOOOOO OOOOTOOO OOOOOOOO OOTOOOOO", "OOOOOOOO OOTOOTOO OOOOOOOO OTOOOOTO OOOOOOOO OOTOOOOO OOOOOTOO OOOOOOOO", "O", "O");
        head("tiger", "Tygr", "Tiger", Cat.ANIMALS, "okokkoko oookkooo wkooookw okooooko kooiiook wwwkkwww wwkwwkww owwwwwwo", "okookooo okookook oooooook okookooo okookook oookoook okoooooo oooooooo", "okokkoko oookkooo okooooko oookkooo okooooko oookkooo okooooko oooooooo", "w", "okokkoko oookkooo kooooook ookkkkoo oooooooo kookkook oooooooo oooooooo");
        head("koala", "Koala", "Koala", Cat.ANIMALS, "lggggggl iggggggi gggggggg gkgkkgkg gkgkkgkg gggkkggg gggkkggg ggllllgg", "g", "g", "l", "g");
        head("bunny", "Zajíček", "Bunny", Cat.ANIMALS, "wiwwwwiw wiwwwwiw wwwwwwww wkwwwwkw wkwwwwkw iwwiiwwi wwwllwww wwwwwwww", "w", "wwwwwwww wwwwwwww wiwwwwiw wiwwwwiw wwwwwwww wwwwwwww wwwwwwww wwwwwwww", "w", "w");
        head("monkey", "Opice", "Monkey", Cat.ANIMALS, "DDDDDDDD DDDDDDDD DssDDssD ssksskss ssssssss DssDDssD sRRRRRRs ssssssss", "DDDDDDDD DDDDDDDD DDDssDDD DDsSSsDD DDsSSsDD DDDssDDD DDDDDDDD DDDDDDDD", "D", "s", "D");
        head("duck", "Kachna", "Duck", Cat.ANIMALS, "yyyyyyyy yyyyyyyy ykyyyyky ykyyyyky yyooooyy yooooooy yyOOOOyy yyyyyyyy", "y", "y", "y", "y");
        head("elephant", "Slon", "Elephant", Cat.ANIMALS, "gggggggg gggggggg gkggggkg gggllggg wggllggw wggggggw gggllggg gggggggg", "gggggggg gKKKKggg gKiiKggg gKiiKggg gKiiKggg gKKKgggg gggggggg gggggggg", "g", "g", "g");
        head("unicorn", "Jednorožec", "Unicorn", Cat.ANIMALS, "wwwyywww wwwyywww pwwyywwi pkwwwwki pwwwwwwi wwiiiiww wiIiiIiw wiiiiiiw", "wwwwwppc wwwwwpic wwwwwwpc wwwwwpic wwwwwwpi wwwwwwpc wwwwwwwi wwwwwwww", "wwppiiww wwpcciww wwpcciww wwppiiww wwpcciww wwwyywww wwwyywww wwwwwwww", "w", "wpicpicw wpicpicw wpicpicw wpicpicw wpicpicw wpicpicw wwicpicw wwwwwwww");
        head("bee", "Včela", "Bee", Cat.ANIMALS, "yyyyyyyy ykyyyyky kkyyyykk kcyyyyck yyyyyyyy yyykkyyy yyyyyyyy YYYYYYYY", "yykkyykk yykkyykk yykkyykk yykkyykk yykkyykk yykkyykk yykkyykk YYkkYYkk", "yyyyyyyy kkkkkkkk kkkkkkkk yyyyyyyy yyyyyyyy kkkkkkkk kkkkkkkk yyyyyyyy", "Y", "k");

        // faces
        head("smile", "Smajlík", "Smiley", Cat.FACES, "yyyyyyyy yyyyyyyy yykyykyy yykyykyy yyyyyyyy ykyyyyky yykkkkyy yyyyyyyy", "y", "y", "y", "y");
        head("laugh", "Smějící se smajlík", "Laughing smiley", Cat.FACES, "yyyyyyyy ykkyykky yyyyyyyy yyyyyyyy ykkkkkky ykwwwwky yyRrrRyy yyyyyyyy", "y", "y", "y", "y");
        head("cool", "Frajer", "Cool smiley", Cat.FACES, "yyyyyyyy yyyyyyyy kkkkkkkk ykwkkwky ykkyykky yyyyyyyy yyyykkyy yykkyyyy", "yyyyyyyy yyyyyyyy kkkkkkkk yyyyyyyy yyyyyyyy yyyyyyyy yyyyyyyy yyyyyyyy", "y", "y", "y");
        head("love", "Zamilovaný smajlík", "Smiley in love", Cat.FACES, "yyyyyyyy ryryyryr rrryyrrr yryyyyry yyyyyyyy ykkkkkky yykrrkyy yyykkyyy", "y", "y", "y", "y");
        head("angry", "Naštvaný smajlík", "Angry smiley", Cat.FACES, "rrrrrrrr rkrrrrkr rrkrrkrr rrkrrkrr rrrrrrrr rrkkkkrr rkrrrrkr rrrrrrrr", "r", "r", "R", "r");
        head("alien", "Mimozemšťan", "Alien", Cat.FACES, "nnnnnnnn nnnnnnnn kknnnnkk kkknnkkk nkknnkkn nnnnnnnn nnnNNnnn nnnnnnnn", "n", "n", "N", "n");
        head("snowman", "Sněhulák", "Snowman", Cat.FACES, "kkkkkkkk rrrrrrrr wwwwwwww wkwwwwkw wwwoowww wwwwwwww wkwwwwkw wwkkkkww", "kkkkkkkk rrrrrrrr wwwwwwww wwwwwwww wwwwwwww wwwwwwww wwwwwwww wwwwwwww", "k", "w", "");
        head("knight", "Rytíř", "Knight", Cat.FACES, "llllllll lggllggl llllllll kkkllkkk llllllll lklklklk llklklkl llllllll", "llllllll llllllll llllllll kkllllll llllllll llllglll llllllll llllllll", "lllrrlll lllrrlll lllrrlll lllrrlll lllrrlll lllrrlll lllrrlll lllrrlll", "g", "l");
        head("ninja", "Nindža", "Ninja", Cat.FACES, "kkkkkkkk rrrrrrrr kkkkkkkk swksskws kkkkkkkk kkkkkkkk kkkkkkkk kkkkkkkk", "kkkkkkkk rrrrrrrr kkkkkkkk kkkkkkkk kkkkkkkk kkkkkkkk kkkkkkkk kkkkkkkk", "k", "k", "kkkkkkkk rrrrrrrr kkkrrkkk kkkrkrkk kkkkkkkk kkkkkkkk kkkkkkkk kkkkkkkk");
        head("astronaut", "Astronaut", "Astronaut", Cat.FACES, "wwwwwwww wBBBBBBw BBbbBBBB BbbBBBBB BBBBBBBB BBBBBBBB wBBBBBBw wwwwwwww", "wwwwwwww wwwwwwww wwllllww wwlrrlww wwlrrlww wwllllww wwwwwwww wwwwwwww", "w", "l", "wwwwwwww wllllllw wlwwwwlw wlwbbwlw wlwbbwlw wlwwwwlw wllllllw wwwwwwww");
        head("pirate", "Pirát", "Pirate", Cat.FACES, "rrrwrrrr rwrrrrwr rrrrkkkk swBskkks ssssssss sDDDDDDs DDRRRRDD DDDDDDDD", "rrrwrrrr rwrrrrwr kkkkkkkk ssssssEE ssssssEE DDsssssE DDDsssss DDDsssss", "rrrwrrrr rwrrrrwr rrrrrrrr rrwrrwrr rrrrrrrr rwrrrrwr rrrwrrrr rrrrrrrr", "S", "rrrwrrrr rwrrrrwr rrrrrrrr EErrrrEE EEErrEEE EEEEEEEE EEEEEEEE ssssssss");
        head("clown", "Klaun", "Clown", Cat.FACES, "rwwwwwwr rwwwwwwr wbwwwwbw wkwwwwkw wwwrrwww rwwrrwwr wrrrrrrw wwrrrrww", "rrrwwwww rrrrwwww rrrrwwww rrrwwwww rrwwwwww wwwwwwww wwwwwwww wwwwwwww", "rwwwwwwr rrwwwwrr rrrwwrrr rrrwwrrr rrrwwrrr rrrwwrrr rrwwwwrr rwwwwwwr", "w", "r");
        head("santa", "Santa", "Santa", Cat.FACES, "rrrrrrrr wwwwwwww ssssssss skssssks issrrssi swwwwwws wwwRRwww wwwwwwww", "rrrrrrrr wwwwwwww ssssssss ssssssss wwssssss wwwsssss wwwwssss wwwwwsss", "rrrrrrrr rrrrrrrr rrrrrrrr rrrwwrrr rrrwwrrr rrrrrrrr rrrrrrrr rrrrrrrr", "w", "rrrrrrrr wwwwwwww wwwwwwww wwwwwwww ssssssss ssssssss ssssssss ssssssss");
        head("mummy", "Mumie", "Mummy", Cat.FACES, "eeeeeeee llllleee eeeeeeee kykkkkyk eeelllll eeeeeeee llleeeee eeeeelll", "eeeeeeee eeelllll eeeeeeee lllleeee eeeeeeee eeelllll eeeeeeee llleeeee", "eeeeeeee llllleee eeeeeeee eeelllll eeeeeeee lllleeee eeeeeeee eeeeeeee", "e", "eeeeeeee eeelllll eeeeeeee lllleeee eeeeeeee eeelllll eeeeeeee llleeeee");
        head("pumpkin", "Zlá dýně", "Evil pumpkin", Cat.FACES, "oOoooOoo okoooOko okkoOkko oOoooooo oOoOoOoo kkokkokk okkkkkko oOkOkkoo", "oOooOooO oOooOooO oOooOooO oOooOooO oOooOooO oOooOooO oOooOooO oOooOooO", "oOooooOo ooOooOoo oooNNooo OooNNooO ooONNOoo oooooooo ooOooOoo oOooooOo", "O", "");
        head("skull", "Pirátská lebka", "Pirate skull", Cat.FACES, "kkkkkkkk kkwwwwkk kwwwwwwk kwkwwkwk kwwwwwwk kkwkkwkk wkwwwwkw kwkkkkwk", "k", "k", "k", "k");
        head("ghost", "Duch", "Ghost", Cat.FACES, "wwwwwwww wwwwwwww wkkwwkkw wkkwwkkw wwwwwwww wwwkkwww wwwkkwww lwwlwwlw", "wwwwwwww wwwwwwww wwwwwwww wwwwwwww wwwwwwww wwwwwwww wwwwwwww lwwlwwlw", "w", "l", "");
    }

    private static void head(String id, String cs, String en, Cat cat, String front, String side, String top, String bottom, String back) {
        side = side.isEmpty() ? front : side;
        top = top.isEmpty() ? front : top;
        ALL.add(new Head(id, cs, en, cat, front, side, top, bottom.isEmpty() ? top : bottom, back.isEmpty() ? side : back));
    }

    // ---------------------------------------------------------------- letters

    static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!?+-.&\u2665\u2191\u2192";
    /** Five columns of seven dots for every letter, the lowest bit on top. */
    private static final String DOTS = "7E1111117E 7F49494936 3E41414122 7F4141221C 7F49494941 7F09090901 3E4149497A 7F0808087F 00417F4100 2040413F01 7F08142241 7F40404040 7F020C027F "
            + "7F0408107F 3E4141413E 7F09090906 3E4151215E 7F09192946 4649494931 01017F0101 3F4040403F 1F2040201F 3F4038403F 6314081463 0708700807 6151494543 "
            + "3E5149453E 00427F4000 4261514946 2141454B31 1814127F10 2745454539 3C4A494930 0171090503 3649494936 064949291E "
            + "00005F0000 0201510906 08083E0808 0808080808 0060600000 3649552250 0E1F3E1F0E 04027F0204 08082A1C08";

    static String letterId(int letter, Ink ink) {
        return "l" + letter + "_" + ink.name().toLowerCase();
    }

    // ---------------------------------------------------------------- the pack

    /** Every drawn head as a skin: assets/rlgmng/textures/head/&lt;id&gt;.png. */
    public static Map<String, BufferedImage> textures() {
        Map<String, BufferedImage> m = new LinkedHashMap<>();
        for (Head h : ALL) {
            BufferedImage i = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            face(i, 8, 0, h.top);
            face(i, 16, 0, h.bottom);
            face(i, 0, 8, h.side);
            face(i, 8, 8, h.front);
            face(i, 16, 8, h.side);
            face(i, 24, 8, h.back);
            m.put(h.id, i);
        }
        String[] dots = DOTS.split(" ");
        for (Ink ink : Ink.values()) for (int l = 0; l < LETTERS.length(); l++) {
            // twice as fine as a normal skin, so the letters sit in the middle
            BufferedImage i = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
            for (int[] at : new int[][]{{16, 0}, {32, 0}, {0, 16}, {16, 16}, {32, 16}, {48, 16}}) {
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    boolean edge = x == 0 || y == 0 || x == 15 || y == 15;
                    i.setRGB(at[0] + x, at[1] + y, shade(ink.block, edge ? 0.86 : 0.97 + noise(x, y) * 0.05));
                }
                if (at[1] == 0) continue;
                for (int c = 0; c < 5; c++) {
                    int col = Integer.parseInt(dots[l].substring(2 * c, 2 * c + 2), 16);
                    for (int r = 0; r < 7; r++) if ((col >> r & 1) != 0)
                        for (int k = 0; k < 4; k++) i.setRGB(at[0] + 3 + 2 * c + k % 2, at[1] + 1 + 2 * r + k / 2, 0xFF000000 | ink.ink);
                }
            }
            m.put(letterId(l, ink), i);
        }
        return m;
    }

    private static void face(BufferedImage i, int u, int v, String art) {
        String[] rows = art.split(" ");
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
            char c = rows.length == 1 ? art.charAt(0) : rows[y].charAt(x);
            i.setRGB(u + x, v + y, shade(COLORS.get(c), 0.95 + noise(u + x, v + y) * 0.08));
        }
    }

    private static double noise(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return (h >>> 24 & 255) / 255.0;
    }

    private static int shade(int rgb, double k) {
        int r = (int) Math.min(255, (rgb >> 16 & 255) * k), g = (int) Math.min(255, (rgb >> 8 & 255) * k), b = (int) Math.min(255, (rgb & 255) * k);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    // ---------------------------------------------------------------- items

    /** A head wearing a texture of the pack. It has a name and an id of its own, so nobody asks Mojang about it. */
    static ItemStack drawn(String id, String name) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        it.setData(DataComponentTypes.PROFILE, ResolvableProfile.resolvableProfile()
                .name("bb_" + (id.length() > 13 ? id.substring(0, 13) : id))
                .uuid(UUID.nameUUIDFromBytes(("bbhead:" + id).getBytes(StandardCharsets.UTF_8)))
                .skinPatch(s -> s.body(Key.key("rlgmng", "head/" + id))).build());
        return named(it, name);
    }

    /** Not through the item's meta: setting that would look the drawn heads up at Mojang. */
    private static ItemStack named(ItemStack it, String name) {
        it.setData(DataComponentTypes.CUSTOM_NAME, eu.theredline.core.Text.item("<white>" + name));
        return it;
    }

    static ItemStack skin(String key, String name, String value, String signature) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) it.getItemMeta();
        PlayerProfile prof = Bukkit.createProfile(UUID.nameUUIDFromBytes(("bbhead:" + key).getBytes(StandardCharsets.UTF_8)), key.length() > 16 ? key.substring(0, 16) : key);
        prof.setProperty(signature == null ? new ProfileProperty("textures", value) : new ProfileProperty("textures", value, signature));
        sm.setPlayerProfile(prof);
        it.setItemMeta(sm);
        return named(it, name);
    }

    /** The head of somebody on the server, as they look now (a nick's skin included); null when they have no skin. */
    static ItemStack of(Player viewer, Player p) {
        for (ProfileProperty pp : p.getPlayerProfile().getProperties())
            if (pp.getName().equals("textures")) {
                String name = eu.theredline.core.Disguise.shown(p);
                return skin(name, Lang.t(viewer, "bb.head.of", name), pp.getValue(), pp.getSignature());
            }
        return null;
    }

    private static final Pattern TEXTURE = Pattern.compile("(?:textures\\.minecraft\\.net/texture/|^)([0-9a-f]{50,64})(?![0-9a-f])");

    /** The skin's address in a head code (its Value, its link or the bare address); null when it is none. Only Mojang's own server counts. */
    static String texture(String code) {
        String s = code.trim();
        Matcher m = TEXTURE.matcher(s);
        if (m.find()) return m.group(1);
        try {
            m = TEXTURE.matcher(new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8));
            return m.find() ? m.group(1) : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static ItemStack byTexture(Player p, String hash) {
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + hash + "\"}}}";
        return skin("c" + hash.substring(0, 12), Lang.t(p, "bb.head.custom"), Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8)), null);
    }

    // ---------------------------------------------------------------- Mojang's own heads

    private record Mhf(String account, String cs, String en, Cat cat) {}

    private static final List<Mhf> MHF = new ArrayList<>();
    private static final Map<String, ItemStack[]> LOADED = new HashMap<>();
    private static boolean asked;

    static {
        String all = "Apple|Jablko|Apple|FOOD Cake|Dort|Cake|FOOD Melon|Meloun|Melon|FOOD CoconutB|Hnědý_kokos|Brown_coconut|FOOD CoconutG|Zelený_kokos|Green_coconut|FOOD "
                + "Pumpkin|Dýně|Pumpkin|THINGS TNT|TNT|TNT|THINGS TNT2|TNT_2|TNT_2|THINGS Chest|Truhla|Chest|THINGS OakLog|Dubové_poleno|Oak_log|THINGS Cactus|Kaktus|Cactus|THINGS "
                + "Present1|Dárek_1|Present_1|THINGS Present2|Dárek_2|Present_2|THINGS Pig|Prase|Pig|ANIMALS Cow|Kráva|Cow|ANIMALS Chicken|Slepice|Chicken|ANIMALS Sheep|Ovce|Sheep|ANIMALS "
                + "Squid|Oliheň|Squid|ANIMALS Ocelot|Ocelot|Ocelot|ANIMALS MushroomCow|Houbová_kráva|Mooshroom|ANIMALS Spider|Pavouk|Spider|ANIMALS CaveSpider|Jeskynní_pavouk|Cave_spider|ANIMALS Slime|Sliz|Slime|ANIMALS "
                + "Steve|Steve|Steve|FACES Alex|Alex|Alex|FACES Herobrine|Herobrine|Herobrine|FACES Villager|Vesničan|Villager|FACES Golem|Železný_golem|Iron_golem|FACES Blaze|Blaze|Blaze|FACES "
                + "Enderman|Enderman|Enderman|FACES Ghast|Ghast|Ghast|FACES LavaSlime|Magmový_sliz|Magma_cube|FACES PigZombie|Zombie_piglin|Zombified_piglin|FACES";
        for (String s : all.split(" ")) {
            String[] f = s.split("\\|");
            MHF.add(new Mhf("MHF_" + f[0], f[1].replace('_', ' '), f[2].replace('_', ' '), Cat.valueOf(f[3])));
        }
    }

    /** Asks Mojang for its heads once for every server of the game, one after another. */
    static void load() {
        if (asked) return;
        asked = true;
        RedlineCore pl = RedlineCore.get();
        int n = 0;
        for (Mhf h : MHF) Bukkit.getScheduler().runTaskLater(pl, () -> pl.disguise().fetch(h.account).thenAccept(skin -> {
            if (skin != null) Bukkit.getScheduler().runTask(pl, () -> LOADED.put(h.account, new ItemStack[]{skin(h.account, h.cs, skin.value(), skin.signature()), skin(h.account, h.en, skin.value(), skin.signature())}));
        }), 100L + 10L * n++);
    }

    /** Everything in one drawer. Our own heads only for players with the pack: the others would see a broken texture. */
    static List<ItemStack> list(Player p, Cat cat) {
        int lang = Lang.of(p) == Lang.Language.CS ? 0 : 1;
        List<ItemStack> l = new ArrayList<>();
        if (RedlineCore.get().pack().hasPack(p)) for (Head h : ALL) if (h.cat == cat) l.add(drawn(h.id, lang == 0 ? h.cs : h.en));
        for (Mhf h : MHF) if (h.cat == cat && LOADED.containsKey(h.account)) l.add(LOADED.get(h.account)[lang].clone());
        if (cat == Cat.FACES) for (Material m : new Material[]{Material.SKELETON_SKULL, Material.WITHER_SKELETON_SKULL, Material.ZOMBIE_HEAD, Material.CREEPER_HEAD, Material.PIGLIN_HEAD, Material.DRAGON_HEAD}) l.add(new ItemStack(m));
        return l;
    }

    static ItemStack letter(Player p, int letter, Ink ink) {
        return drawn(letterId(letter, ink), Lang.t(p, "bb.head.letter", LETTERS.charAt(letter)));
    }
}
