package com.kptyagi.ludo.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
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
            new BotProfile("Meera (Bot)", "female"),
            new BotProfile("Diya (Bot)", "female"),
            new BotProfile("Anya (Bot)", "female"),
            new BotProfile("Sara (Bot)", "female"),
            new BotProfile("Noor (Bot)", "female"),
            new BotProfile("Priya (Bot)", "female"),
            new BotProfile("Aisha (Bot)", "female"),
            new BotProfile("Zara (Bot)", "female"),
            new BotProfile("Riya (Bot)", "female"),
            new BotProfile("Isha (Bot)", "female"),
            new BotProfile("Kavya (Bot)", "female"),
            new BotProfile("Ananya (Bot)", "female"),
            new BotProfile("Tara (Bot)", "female"),
            new BotProfile("Mira (Bot)", "female"),
            new BotProfile("Nisha (Bot)", "female"),
            new BotProfile("Pooja (Bot)", "female"),
            new BotProfile("Sneha (Bot)", "female"),
            new BotProfile("Aditi (Bot)", "female"),
            new BotProfile("Neha (Bot)", "female"),
            new BotProfile("Kiara (Bot)", "female"),
            new BotProfile("Leela (Bot)", "female"),
            new BotProfile("Heer (Bot)", "female"),
            new BotProfile("Sana (Bot)", "female"),
            new BotProfile("Ira (Bot)", "female"),
            new BotProfile("Lara (Bot)", "female"),
            new BotProfile("Maya (Bot)", "female"),
            new BotProfile("Tanvi (Bot)", "female"),
            new BotProfile("Shreya (Bot)", "female"),
            new BotProfile("Jiya (Bot)", "female"),
            new BotProfile("Rhea (Bot)", "female"),
            new BotProfile("Asha (Bot)", "female"),
            new BotProfile("Farah (Bot)", "female"),
            new BotProfile("Sia (Bot)", "female"),
            new BotProfile("Divya (Bot)", "female"),
            new BotProfile("Esha (Bot)", "female"),
            new BotProfile("Gauri (Bot)", "female"),
            new BotProfile("Kabir (Bot)", "male"),
            new BotProfile("Ravi (Bot)", "male"),
            new BotProfile("Dev (Bot)", "male"),
            new BotProfile("Ishaan (Bot)", "male")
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

    /** Gender for a bot name from the roster, or "female" when unknown. */
    public static String genderOf(String name) {
        for (BotProfile b : ALL) {
            if (b.name.equals(name)) return b.gender;
        }
        return "female";
    }
}
