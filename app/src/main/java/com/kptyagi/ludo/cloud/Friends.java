package com.kptyagi.ludo.cloud;

import android.util.Log;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Friends for Google-linked accounts. Each user has a 6-character friend code on their
 * users/{uid} document. Friends are stored one-way under users/{uid}/friends/{friendUid}.
 * Presence is a lastSeen timestamp refreshed when the lobby opens.
 */
public final class Friends {

    private static final String TAG = "Friends";
    private static final String USERS = "users";
    private static final String FRIENDS = "friends";
    private static final String CODE_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int CODE_LEN = 6;
    private static final long ONLINE_WINDOW_MS = 3 * 60 * 1000L;
    private static final SecureRandom RANDOM = new SecureRandom();

    public interface Callback {
        void onResult(boolean ok, String message);
    }

    public interface CodeCallback {
        void onResult(String code, boolean ok);
    }

    public interface ListCallback {
        void onResult(List<Map<String, Object>> rows, boolean ok);
    }

    private Friends() {
    }

    public static boolean isLinked() {
        return current() != null;
    }

    private static FirebaseUser current() {
        return FirebaseAuth.getInstance().getCurrentUser();
    }

    private static FirebaseFirestore db() {
        return FirebaseFirestore.getInstance();
    }

    /**
     * Makes sure the user doc has a friend code and a fresh lastSeen (presence).
     * Returns the code through cb (may be null when not linked or on failure).
     */
    public static void ensureProfile(CodeCallback cb) {
        FirebaseUser u = current();
        if (u == null) {
            if (cb != null) cb.onResult(null, false);
            return;
        }
        DocumentReference ref = db().collection(USERS).document(u.getUid());
        ref.get().addOnSuccessListener(doc -> {
            String code = doc.getString("friendCode");
            Map<String, Object> m = new HashMap<>();
            m.put("lastSeen", FieldValue.serverTimestamp());
            String name = u.getDisplayName();
            if (name != null && !name.isEmpty()) m.put("displayName", name);
            if (code == null || code.isEmpty()) {
                code = randomCode();
                m.put("friendCode", code);
            }
            final String finalCode = code;
            ref.set(m, SetOptions.merge())
                    .addOnSuccessListener(x -> {
                        if (cb != null) cb.onResult(finalCode, true);
                    })
                    .addOnFailureListener(e -> {
                        Log.w(TAG, "profile write failed", e);
                        if (cb != null) cb.onResult(null, false);
                    });
        }).addOnFailureListener(e -> {
            Log.w(TAG, "profile read failed", e);
            if (cb != null) cb.onResult(null, false);
        });
    }

    /** Adds the user with this friend code. */
    public static void addByCode(String raw, Callback cb) {
        FirebaseUser u = current();
        if (u == null) {
            cb.onResult(false, "Sign in with Google to add friends.");
            return;
        }
        String code = raw == null ? "" : raw.trim().toUpperCase(Locale.US);
        if (code.length() != CODE_LEN) {
            cb.onResult(false, "A friend code has 6 characters.");
            return;
        }
        db().collection(USERS).whereEqualTo("friendCode", code).limit(1).get()
                .addOnSuccessListener(qs -> {
                    if (qs.isEmpty()) {
                        cb.onResult(false, "No player with that code.");
                        return;
                    }
                    DocumentSnapshot other = qs.getDocuments().get(0);
                    if (other.getId().equals(u.getUid())) {
                        cb.onResult(false, "That is your own code.");
                        return;
                    }
                    String name = nameOf(other);
                    Map<String, Object> m = new HashMap<>();
                    m.put("name", name);
                    m.put("addedAt", FieldValue.serverTimestamp());
                    db().collection(USERS).document(u.getUid())
                            .collection(FRIENDS).document(other.getId())
                            .set(m)
                            .addOnSuccessListener(x -> cb.onResult(true, "Added " + name + "."))
                            .addOnFailureListener(e -> {
                                Log.w(TAG, "add failed", e);
                                cb.onResult(false, "Could not add friend.");
                            });
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "lookup failed", e);
                    cb.onResult(false, "Lookup failed. Check your connection.");
                });
    }

    /** Lists friends with their name, lifetime human wins and online flag, sorted by name. */
    public static void list(ListCallback cb) {
        FirebaseUser u = current();
        if (u == null) {
            cb.onResult(new ArrayList<>(), false);
            return;
        }
        db().collection(USERS).document(u.getUid()).collection(FRIENDS).get()
                .addOnSuccessListener(qs -> {
                    List<DocumentSnapshot> refs = qs.getDocuments();
                    if (refs.isEmpty()) {
                        cb.onResult(new ArrayList<>(), true);
                        return;
                    }
                    List<Map<String, Object>> rows = new ArrayList<>();
                    int[] pending = {refs.size()};
                    for (DocumentSnapshot ref : refs) {
                        String fid = ref.getId();
                        String storedName = ref.getString("name");
                        db().collection(USERS).document(fid).get()
                                .addOnSuccessListener(doc -> {
                                    Map<String, Object> r = new HashMap<>();
                                    r.put("uid", fid);
                                    r.put("name", doc.exists() ? nameOf(doc) : (storedName == null ? "Player" : storedName));
                                    r.put("humanWins", doc.exists() ? num(doc, "humanWins") : 0);
                                    r.put("online", doc.exists() && isOnline(doc));
                                    rows.add(r);
                                    if (--pending[0] == 0) finish(rows, cb);
                                })
                                .addOnFailureListener(e -> {
                                    Map<String, Object> r = new HashMap<>();
                                    r.put("uid", fid);
                                    r.put("name", storedName == null ? "Player" : storedName);
                                    r.put("humanWins", 0);
                                    r.put("online", false);
                                    rows.add(r);
                                    if (--pending[0] == 0) finish(rows, cb);
                                });
                    }
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "list failed", e);
                    cb.onResult(new ArrayList<>(), false);
                });
    }

    private static void finish(List<Map<String, Object>> rows, ListCallback cb) {
        Comparator<Map<String, Object>> byName = (a, b) ->
                String.valueOf(a.get("name")).compareToIgnoreCase(String.valueOf(b.get("name")));
        Collections.sort(rows, byName);
        cb.onResult(rows, true);
    }

    public static void remove(String friendUid, Callback cb) {
        FirebaseUser u = current();
        if (u == null) {
            cb.onResult(false, "Sign in with Google first.");
            return;
        }
        db().collection(USERS).document(u.getUid()).collection(FRIENDS).document(friendUid).delete()
                .addOnSuccessListener(x -> cb.onResult(true, "Friend removed."))
                .addOnFailureListener(e -> cb.onResult(false, "Could not remove friend."));
    }

    private static String nameOf(DocumentSnapshot d) {
        String n = d.getString("displayName");
        return (n == null || n.isEmpty()) ? "Player" : n;
    }

    private static boolean isOnline(DocumentSnapshot d) {
        Timestamp t = d.getTimestamp("lastSeen");
        return t != null && System.currentTimeMillis() - t.toDate().getTime() < ONLINE_WINDOW_MS;
    }

    private static int num(DocumentSnapshot d, String key) {
        Long v = d.getLong(key);
        return v == null ? 0 : v.intValue();
    }

    private static String randomCode() {
        StringBuilder sb = new StringBuilder(CODE_LEN);
        for (int i = 0; i < CODE_LEN; i++) {
            sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }
}
