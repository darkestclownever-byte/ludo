package com.kptyagi.ludo.cloud;

import android.content.Context;
import android.util.Log;

import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.kptyagi.ludo.game.GameTypes.LifetimeStats;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.StorageManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cloud copy of the lifetime stats, keyed by the Firebase user id.
 *
 * Only Google-linked accounts sync (they get a Firebase user on sign-in). Local email
 * accounts keep stats on the device. Each finished game pushes the full totals; on sign-in
 * the cloud totals are adopted when they are ahead of the device, so a new phone restores them.
 */
public final class CloudSync {

    private static final String TAG = "CloudSync";
    private static final String USERS = "users";
    private static final int LEADERBOARD_SIZE = 20;

    public interface LeaderboardCallback {
        void onResult(List<Map<String, Object>> rows, boolean ok);
    }

    private CloudSync() {
    }

    public static boolean isLinked() {
        return FirebaseAuth.getInstance().getCurrentUser() != null;
    }

    /** Signs in to Firebase with the Google ID token, then restores and pushes stats. */
    public static void linkGoogle(Context ctx, String idToken) {
        if (idToken == null || idToken.isEmpty()) return;
        AuthCredential cred = GoogleAuthProvider.getCredential(idToken, null);
        FirebaseAuth.getInstance().signInWithCredential(cred)
                .addOnSuccessListener(result -> restore(ctx))
                .addOnFailureListener(e -> Log.w(TAG, "firebase sign-in failed", e));
    }

    public static void unlink() {
        FirebaseAuth.getInstance().signOut();
    }

    /** Pulls cloud totals if they are ahead of this device, then pushes the merged totals. */
    private static void restore(Context ctx) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        FirebaseFirestore.getInstance().collection(USERS).document(user.getUid()).get()
                .addOnSuccessListener(doc -> {
                    StorageManager storage = new StorageManager(ctx);
                    LifetimeStats local = storage.loadStats();
                    if (doc.exists() && num(doc, "gamesPlayed") > local.gamesPlayed) {
                        applyCloud(doc, local);
                        storage.saveStats(local);
                    }
                    pushStats(ctx, local);
                    Friends.ensureProfile(null);
                })
                .addOnFailureListener(e -> Log.w(TAG, "restore failed", e));
    }

    private static void applyCloud(DocumentSnapshot doc, LifetimeStats st) {
        st.gamesPlayed = num(doc, "gamesPlayed");
        st.humanWins = num(doc, "humanWins");
        st.aiWins = num(doc, "aiWins");
        st.totalCaptures = num(doc, "totalCaptures");
        st.totalSixes = num(doc, "totalSixes");
        st.totalTurns = num(doc, "totalTurns");
        for (PlayerColor c : PlayerColor.ORDER) {
            st.winsByColor.put(c, num(doc, "win_" + c.id));
        }
    }

    /** Writes the full totals for the signed-in user. Safe to call when not linked (no-op). */
    public static void pushStats(Context ctx, LifetimeStats st) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        Map<String, Object> m = new HashMap<>();
        m.put("gamesPlayed", st.gamesPlayed);
        m.put("humanWins", st.humanWins);
        m.put("aiWins", st.aiWins);
        m.put("totalCaptures", st.totalCaptures);
        m.put("totalSixes", st.totalSixes);
        m.put("totalTurns", st.totalTurns);
        for (PlayerColor c : PlayerColor.ORDER) {
            Integer w = st.winsByColor.get(c);
            m.put("win_" + c.id, w == null ? 0 : w);
        }
        String name = user.getDisplayName();
        if (name != null && !name.isEmpty()) m.put("displayName", name);
        m.put("updatedAt", FieldValue.serverTimestamp());

        FirebaseFirestore.getInstance().collection(USERS).document(user.getUid())
                .set(m, SetOptions.merge())
                .addOnFailureListener(e -> Log.w(TAG, "push failed", e));
    }

    /** Top players by human wins. Rows have keys: name, humanWins, gamesPlayed. */
    public static void fetchLeaderboard(LeaderboardCallback cb) {
        FirebaseFirestore.getInstance().collection(USERS)
                .orderBy("humanWins", Query.Direction.DESCENDING)
                .limit(LEADERBOARD_SIZE)
                .get()
                .addOnSuccessListener(qs -> {
                    List<Map<String, Object>> rows = new ArrayList<>();
                    for (DocumentSnapshot d : qs.getDocuments()) {
                        Map<String, Object> r = new HashMap<>();
                        String name = d.getString("displayName");
                        r.put("name", name == null ? "Player" : name);
                        r.put("humanWins", num(d, "humanWins"));
                        r.put("gamesPlayed", num(d, "gamesPlayed"));
                        rows.add(r);
                    }
                    cb.onResult(rows, true);
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "leaderboard failed", e);
                    cb.onResult(new ArrayList<>(), false);
                });
    }

    private static int num(DocumentSnapshot d, String key) {
        Long v = d.getLong(key);
        return v == null ? 0 : v.intValue();
    }
}
