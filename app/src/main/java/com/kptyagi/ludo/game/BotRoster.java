package com.kptyagi.ludo.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Fixed roster of 40 bot profiles (36 female, 4 male). Bot seats pick distinct names from here,
 * and each name has its own cloud record in the Firestore "bots" collection.
 */
public final class BotRoster {

    public static final class BotProfile {
        public final String name;
        public final String gender;

        BotProfile(String name, String gender) {
            this.name = name;
            this.gender = gender;
        }
    }

    private static final List<BotProfile> ALL = Collections.unmodifiableList(Arrays.asList(
            new BotProfile("Meera", "female"),
            new BotProfile("Diya", "female"),
            new BotProfile("Anya", "female"),
            new BotProfile("Sara", "female"),
            new BotProfile("Noor", "female"),
            new BotProfile("Priya", "female"),
            new BotProfile("Aisha", "female"),
            new BotProfile("Zara", "female"),
            new BotProfile("Riya", "female"),
            new BotProfile("Isha", "female"),
            new BotProfile("Kavya", "female"),
            new BotProfile("Ananya", "female"),
            new BotProfile("Tara", "female"),
            new BotProfile("Mira", "female"),
            new BotProfile("Nisha", "female"),
            new BotProfile("Pooja", "female"),
            new BotProfile("Sneha", "female"),
            new BotProfile("Aditi", "female"),
            new BotProfile("Neha", "female"),
            new BotProfile("Kiara", "female"),
            new BotProfile("Leela", "female"),
            new BotProfile("Heer", "female"),
            new BotProfile("Sana", "female"),
            new BotProfile("Ira", "female"),
            new BotProfile("Lara", "female"),
            new BotProfile("Maya", "female"),
            new BotProfile("Tanvi", "female"),
            new BotProfile("Shreya", "female"),
            new BotProfile("Jiya", "female"),
            new BotProfile("Rhea", "female"),
            new BotProfile("Asha", "female"),
            new BotProfile("Farah", "female"),
            new BotProfile("Sia", "female"),
            new BotProfile("Divya", "female"),
            new BotProfile("Esha", "female"),
            new BotProfile("Gauri", "female"),
            new BotProfile("Kabir", "male"),
            new BotProfile("Ravi", "male"),
            new BotProfile("Dev", "male"),
            new BotProfile("Ishaan", "male")
    ));

    private BotRoster() {
    }

    public static List<BotProfile> all() {
        return ALL;
    }

    /** Returns {@code count} distinct bot names, chosen at random. */
    public static List<String> pickNames(int count, Random rng) {
        List<String> pool = new ArrayList<>();
        for (BotProfile b : ALL) pool.add(b.name);
        Collections.shuffle(pool, rng);
        return new ArrayList<>(pool.subList(0, Math.min(count, pool.size())));
    }

    /** Fixed friend code for a bot, e.g. "KP0001". Null if the name is not in the roster. */
    public static String codeOf(String name) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).name.equals(name)) return String.format(Locale.ROOT, "KP%04d", i + 1);
        }
        return null;
    }

    /** Bot name for a bot friend code, or null if the code is not a bot code. */
    public static String nameForCode(String code) {
        if (code == null) return null;
        for (int i = 0; i < ALL.size(); i++) {
            if (code.equals(String.format(Locale.ROOT, "KP%04d", i + 1))) return ALL.get(i).name;
        }
        return null;
    }

    /** Gender for a bot name from the roster, or "female" when unknown. */
    public static String genderOf(String name) {
        for (BotProfile b : ALL) {
            if (b.name.equals(name)) return b.gender;
        }
        return "female";
    }
}
