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
import com.kptyagi.ludo.game.BotRoster;
import com.google.firebase.firestore.WriteBatch;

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
 * users/{uid} document.
 *
 * Friendship is mutual and needs approval: sending a request writes users/{to}/friendRequests/{from}
 * and users/{from}/friendOut/{to}. Only when the receiver accepts are both
 * users/{a}/friends/{b} and users/{b}/friends/{a} written. Presence is a lastSeen timestamp.
 */
public final class Friends {

    private static final String TAG = "Friends";
    private static final String USERS = "users";
    private static final String FRIENDS = "friends";
    private static final String REQUESTS = "friendRequests";
    private static final String SENT = "friendOut";
    private static final String CODE_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int CODE_LEN = 6;
    private static final long ONLINE_WINDOW_MS = 3 * 60 * 1000L;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static volatile String cachedCode;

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

    /** This phone's friend code if it is known yet, else null. Sent to the server on hello. */
    public static String cachedCode() {
        return cachedCode;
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
                        cachedCode = finalCode;
                        com.kptyagi.ludo.online.OnlineSession.setFriendCode(finalCode);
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

    /**
     * Sends a friend request to the user with this code. If that user already asked us, the
     * request is accepted instead. The friendship exists only after the other side accepts.
     */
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
        // Bots: no request needed, they are friends straight away.
        String botName = BotRoster.nameForCode(code);
        if (botName != null) {
            Map<String, Object> bm = new HashMap<>();
            bm.put("name", botName);
            bm.put("addedAt", FieldValue.serverTimestamp());
            db().collection(USERS).document(u.getUid()).collection(FRIENDS).document(CloudSync.botId(botName))
                    .set(bm)
                    .addOnSuccessListener(x -> cb.onResult(true, "Added " + botName + " as a friend."))
                    .addOnFailureListener(e -> cb.onResult(false, "Could not add friend."));
            return;
        }
        db().collection(USERS).whereEqualTo("friendCode", code).limit(1).get()
                .addOnSuccessListener(qs -> {
                    if (qs.isEmpty()) {
                        cb.onResult(false, "No player with that code.");
                        return;
                    }
                    DocumentSnapshot other = qs.getDocuments().get(0);
                    String otherUid = other.getId();
                    if (otherUid.equals(u.getUid())) {
                        cb.onResult(false, "That is your own code.");
                        return;
                    }
                    String name = nameOf(other);
                    DocumentReference me = db().collection(USERS).document(u.getUid());
                    me.collection(FRIENDS).document(otherUid).get().addOnSuccessListener(f -> {
                        if (f.exists()) {
                            cb.onResult(false, "You are already friends with " + name + ".");
                            return;
                        }
                        me.collection(REQUESTS).document(otherUid).get().addOnSuccessListener(inc -> {
                            if (inc.exists()) {
                                accept(otherUid, (ok, msg) -> cb.onResult(ok,
                                        ok ? "You are now friends with " + name + "." : msg));
                                return;
                            }
                            me.collection(SENT).document(otherUid).get().addOnSuccessListener(out -> {
                                if (out.exists()) {
                                    cb.onResult(false, "Request already sent to " + name + ".");
                                    return;
                                }
                                String myName = u.getDisplayName();
                                if (myName == null || myName.isEmpty()) myName = "Player";
                                Map<String, Object> incoming = new HashMap<>();
                                incoming.put("name", myName);
                                incoming.put("createdAt", FieldValue.serverTimestamp());
                                Map<String, Object> outgoing = new HashMap<>();
                                outgoing.put("name", name);
                                outgoing.put("createdAt", FieldValue.serverTimestamp());
                                WriteBatch b = db().batch();
                                b.set(db().collection(USERS).document(otherUid)
                                        .collection(REQUESTS).document(u.getUid()), incoming);
                                b.set(me.collection(SENT).document(otherUid), outgoing);
                                b.commit()
                                        .addOnSuccessListener(x -> cb.onResult(true,
                                                "Request sent to " + name + ". They need to accept."))
                                        .addOnFailureListener(e -> {
                                            Log.w(TAG, "request failed", e);
                                            cb.onResult(false, "Could not send request.");
                                        });
                            }).addOnFailureListener(e -> cb.onResult(false, "Could not send request."));
                        }).addOnFailureListener(e -> cb.onResult(false, "Could not send request."));
                    }).addOnFailureListener(e -> cb.onResult(false, "Could not send request."));
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "lookup failed", e);
                    cb.onResult(false, "Lookup failed. Check your connection.");
                });
    }

    /** Incoming requests waiting for this user's answer. Rows: uid, name. */
    public static void listRequests(ListCallback cb) {
        listPending(REQUESTS, cb);
    }

    /** Requests this user sent that are still pending. Rows: uid, name. */
    public static void listSent(ListCallback cb) {
        listPending(SENT, cb);
    }

    private static void listPending(String sub, ListCallback cb) {
        FirebaseUser u = current();
        if (u == null) {
            cb.onResult(new ArrayList<>(), false);
            return;
        }
        db().collection(USERS).document(u.getUid()).collection(sub).get()
                .addOnSuccessListener(qs -> {
                    List<Map<String, Object>> rows = new ArrayList<>();
                    for (DocumentSnapshot d : qs.getDocuments()) {
                        Map<String, Object> r = new HashMap<>();
                        r.put("uid", d.getId());
                        String n = d.getString("name");
                        r.put("name", n == null ? "Player" : n);
                        rows.add(r);
                    }
                    Collections.sort(rows, (a, b) ->
                            String.valueOf(a.get("name")).compareToIgnoreCase(String.valueOf(b.get("name"))));
                    cb.onResult(rows, true);
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "pending list failed", e);
                    cb.onResult(new ArrayList<>(), false);
                });
    }

    /** Receiver accepts: friendship is written on both sides and both requests are cleared. */
    public static void accept(String fromUid, Callback cb) {
        FirebaseUser u = current();
        if (u == null) {
            cb.onResult(false, "Sign in with Google first.");
            return;
        }
        DocumentReference me = db().collection(USERS).document(u.getUid());
        me.collection(REQUESTS).document(fromUid).get().addOnSuccessListener(req -> {
            String fromName = req.exists() ? req.getString("name") : null;
            String myName = u.getDisplayName();
            if (myName == null || myName.isEmpty()) myName = "Player";
            WriteBatch b = db().batch();
            Map<String, Object> mine = new HashMap<>();
            mine.put("name", fromName == null ? "Player" : fromName);
            mine.put("addedAt", FieldValue.serverTimestamp());
            Map<String, Object> theirs = new HashMap<>();
            theirs.put("name", myName);
            theirs.put("addedAt", FieldValue.serverTimestamp());
            b.set(me.collection(FRIENDS).document(fromUid), mine);
            b.set(db().collection(USERS).document(fromUid).collection(FRIENDS).document(u.getUid()), theirs);
            b.delete(me.collection(REQUESTS).document(fromUid));
            b.delete(db().collection(USERS).document(fromUid).collection(SENT).document(u.getUid()));
            b.commit()
                    .addOnSuccessListener(x -> cb.onResult(true, "Friend request accepted."))
                    .addOnFailureListener(e -> {
                        Log.w(TAG, "accept failed", e);
                        cb.onResult(false, "Could not accept request.");
                    });
        }).addOnFailureListener(e -> cb.onResult(false, "Could not accept request."));
    }

    /** Receiver declines: the request disappears on both sides. */
    public static void decline(String fromUid, Callback cb) {
        FirebaseUser u = current();
        if (u == null) {
            cb.onResult(false, "Sign in with Google first.");
            return;
        }
        WriteBatch b = db().batch();
        b.delete(db().collection(USERS).document(u.getUid()).collection(REQUESTS).document(fromUid));
        b.delete(db().collection(USERS).document(fromUid).collection(SENT).document(u.getUid()));
        b.commit()
                .addOnSuccessListener(x -> cb.onResult(true, "Request declined."))
                .addOnFailureListener(e -> cb.onResult(false, "Could not decline request."));
    }

    /** Sender cancels a pending request. */
    public static void cancelSent(String toUid, Callback cb) {
        FirebaseUser u = current();
        if (u == null) {
            cb.onResult(false, "Sign in with Google first.");
            return;
        }
        WriteBatch b = db().batch();
        b.delete(db().collection(USERS).document(u.getUid()).collection(SENT).document(toUid));
        b.delete(db().collection(USERS).document(toUid).collection(REQUESTS).document(u.getUid()));
        b.commit()
                .addOnSuccessListener(x -> cb.onResult(true, "Request cancelled."))
                .addOnFailureListener(e -> cb.onResult(false, "Could not cancel request."));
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
                        boolean bot = fid.endsWith("_bot");
                        (bot ? db().collection("bots").document(fid) : db().collection(USERS).document(fid))
                                .get()
                                .addOnSuccessListener(doc -> {
                                    Map<String, Object> r = new HashMap<>();
                                    r.put("uid", fid);
                                    if (bot) {
                                        r.put("name", storedName == null ? "Bot" : storedName);
                                        r.put("humanWins", doc.exists() ? num(doc, "wins") : 0);
                                    } else {
                                        r.put("name", doc.exists() ? nameOf(doc) : (storedName == null ? "Player" : storedName));
                                        r.put("humanWins", doc.exists() ? num(doc, "humanWins") : 0);
                                    }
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

    /** Removes the friendship from both sides. */
    public static void remove(String friendUid, Callback cb) {
        FirebaseUser u = current();
        if (u == null) {
            cb.onResult(false, "Sign in with Google first.");
            return;
        }
        WriteBatch b = db().batch();
        b.delete(db().collection(USERS).document(u.getUid()).collection(FRIENDS).document(friendUid));
        // Bots have no user document on the other side, so only this side is removed.
        if (!friendUid.endsWith("_bot")) {
            b.delete(db().collection(USERS).document(friendUid).collection(FRIENDS).document(u.getUid()));
        }
        b.commit()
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
        // Every friend code starts with "KP". Random part avoids 0 and 1, so bot codes (KP00xx) never clash.
        StringBuilder sb = new StringBuilder(CODE_LEN);
        sb.append("KP");
        for (int i = 2; i < CODE_LEN; i++) {
            sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }
}
