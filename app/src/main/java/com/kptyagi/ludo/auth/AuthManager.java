package com.kptyagi.ludo.auth;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import android.util.Patterns;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.kptyagi.ludo.R;
import com.kptyagi.ludo.cloud.CloudSync;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Handles authentication for Ludo:
 *  - Google sign-in (via GoogleSignInClient, needs a configured OAuth web client id)
 *  - Email / password accounts stored locally (SHA-256 hashed)
 *  - Guest sessions
 *
 * To enable Google sign-in, create res/values/google.xml with your web client id:
 *   <string name="default_web_client_id" translatable="false">YOUR_ID.apps.googleusercontent.com</string>
 * and add the matching Android OAuth client (package + SHA-1) in the Google Cloud console.
 */
public final class AuthManager {

    public static final int RC_GOOGLE_SIGN_IN = 9001;

    public enum Provider { GUEST, EMAIL, GOOGLE }

    public static class Account {
        public final Provider provider;
        public final String email;
        public final String displayName;

        public Account(Provider provider, String email, String displayName) {
            this.provider = provider;
            this.email = email;
            this.displayName = displayName;
        }

        public String greetingName() {
            if (displayName != null && !displayName.isEmpty()) return displayName;
            if (email != null && email.contains("@")) return email.split("@")[0];
            return "Player";
        }
    }

    private static final String PREF = "ludo_auth_prefs";
    private static final String KEY_SESSION = "session";
    private static final String KEY_ACCOUNTS = "accounts";

    private final Context appContext;
    private final GoogleSignInClient googleClient;
    private final boolean googleConfigured;

    public AuthManager(@NonNull Context context) {
        this.appContext = context.getApplicationContext();

        String webClientId = null;
        try {
            webClientId = appContext.getString(R.string.default_web_client_id);
        } catch (Exception ignored) {
            webClientId = null;
        }
        boolean valid = webClientId != null
                && !webClientId.isEmpty()
                && !webClientId.startsWith("REPLACE_WITH_");
        googleConfigured = valid;

        if (googleConfigured) {
            GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                    .requestIdToken(webClientId)
                    .requestEmail()
                    .build();
            googleClient = GoogleSignIn.getClient(appContext, gso);
        } else {
            googleClient = null;
        }
    }

    private SharedPreferences prefs() {
        return appContext.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public boolean isGoogleConfigured() {
        return googleConfigured;
    }

    public boolean isSignedIn() {
        return getCurrentAccount() != null;
    }

    @Nullable
    public Account getCurrentAccount() {
        String raw = prefs().getString(KEY_SESSION, null);
        if (raw == null) return null;
        try {
            JSONObject o = new JSONObject(raw);
            return new Account(
                    Provider.valueOf(o.optString("provider", "GUEST")),
                    o.optString("email", ""),
                    o.optString("displayName", ""));
        } catch (JSONException e) {
            return null;
        }
    }

    public void signOut() {
        prefs().edit().remove(KEY_SESSION).apply();
        CloudSync.unlink();
        if (googleClient != null) {
            googleClient.signOut();
        }
    }

    // ---- Email / password -------------------------------------------------

    public boolean registerEmail(@NonNull String email, @NonNull String password) {
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) return false;
        if (password.length() < 6) return false;
        JSONObject accounts = loadAccounts();
        if (accounts.has(email)) return false;
        try {
            accounts.put(email, sha256(password));
        } catch (JSONException ignored) {
            return false;
        }
        saveAccounts(accounts);
        setSession(new Account(Provider.EMAIL, email, email.split("@")[0]));
        return true;
    }

    public boolean loginEmail(@NonNull String email, @NonNull String password) {
        JSONObject accounts = loadAccounts();
        if (!accounts.has(email)) return false;
        String stored = accounts.optString(email, "");
        if (sha256(password).equals(stored)) {
            setSession(new Account(Provider.EMAIL, email, email.split("@")[0]));
            return true;
        }
        return false;
    }

    public void signInAsGuest() {
        setSession(new Account(Provider.GUEST, "", "Guest"));
    }

    // ---- Google -----------------------------------------------------------

    @Nullable
    public Intent getGoogleSignInIntent() {
        return googleClient != null ? googleClient.getSignInIntent() : null;
    }

    @Nullable
    public Account handleGoogleResult(@Nullable Intent data) {
        if (data == null || googleClient == null) return null;
        try {
            Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
            GoogleSignInAccount acct = task.getResult(ApiException.class);
            if (acct == null) return null;
            String name = acct.getDisplayName();
            String email = acct.getEmail();
            String greet = (name != null && !name.isEmpty())
                    ? name
                    : (email != null ? email.split("@")[0] : "Player");
            setSession(new Account(Provider.GOOGLE, email != null ? email : "", greet));
            CloudSync.linkGoogle(appContext, acct.getIdToken());
            return getCurrentAccount();
        } catch (ApiException e) {
            Log.w("AuthManager", "Google sign-in failed: " + e.getStatusCode());
            return null;
        }
    }

    // ---- internals --------------------------------------------------------

    private void setSession(@NonNull Account account) {
        try {
            JSONObject o = new JSONObject();
            o.put("provider", account.provider.name());
            o.put("email", account.email);
            o.put("displayName", account.displayName);
            prefs().edit().putString(KEY_SESSION, o.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    private JSONObject loadAccounts() {
        String raw = prefs().getString(KEY_ACCOUNTS, null);
        if (raw == null) return new JSONObject();
        try {
            return new JSONObject(raw);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private void saveAccounts(@NonNull JSONObject accounts) {
        prefs().edit().putString(KEY_ACCOUNTS, accounts.toString()).apply();
    }

    private static String sha256(@NonNull String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return input;
        }
    }
}
