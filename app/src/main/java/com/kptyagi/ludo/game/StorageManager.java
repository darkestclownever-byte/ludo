package com.kptyagi.ludo.game;

import android.content.Context;
import android.content.SharedPreferences;

import com.kptyagi.ludo.game.GameTypes.AIDifficulty;
import com.kptyagi.ludo.game.GameTypes.BoardMode;
import com.kptyagi.ludo.game.GameTypes.GamePhase;
import com.kptyagi.ludo.game.GameTypes.GameRules;
import com.kptyagi.ludo.game.GameTypes.GameState;
import com.kptyagi.ludo.cloud.CloudSync;
import com.kptyagi.ludo.game.GameTypes.LifetimeStats;
import com.kptyagi.ludo.game.GameTypes.LogEntry;
import com.kptyagi.ludo.game.GameTypes.LogKind;
import com.kptyagi.ludo.game.GameTypes.MatchRecord;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerConfig;
import com.kptyagi.ludo.game.GameTypes.PlayerKind;
import com.kptyagi.ludo.game.GameTypes.PlayerState;
import com.kptyagi.ludo.game.GameTypes.PlayerStats;
import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.TokenState;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SharedPreferences JSON persistence using built-in org.json (zero external dependencies).
 */
public final class StorageManager {

    private static final String PREF_NAME = "ludo_with_friendzzz_prefs";
    private static final String KEY_SAVED_GAME = "saved_game_v1";
    private static final String KEY_PREFS = "user_prefs_v1";
    private static final String KEY_SETUP_PLAYERS = "setup_players_v1";
    private static final String KEY_SETUP_RULES = "setup_rules_v1";
    private static final String KEY_STATS = "lifetime_stats_v1";

    private final SharedPreferences prefs;
    private final Context appContext;

    public StorageManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public UserPreferences loadPreferences() {
        UserPreferences p = new UserPreferences();
        String raw = prefs.getString(KEY_PREFS, null);
        if (raw == null) return p;
        try {
            JSONObject obj = new JSONObject(raw);
            p.soundEnabled = obj.optBoolean("soundEnabled", true);
            p.theme = TableTheme.fromId(obj.optString("theme", "daylight"));
            p.autoMoveSingle = obj.optBoolean("autoMoveSingle", true);
            p.fastAnimations = obj.optBoolean("fastAnimations", false);
        } catch (JSONException ignored) {
        }
        return p;
    }

    public void savePreferences(UserPreferences p) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("soundEnabled", p.soundEnabled);
            obj.put("theme", p.theme.id);
            obj.put("autoMoveSingle", p.autoMoveSingle);
            obj.put("fastAnimations", p.fastAnimations);
            prefs.edit().putString(KEY_PREFS, obj.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    public List<PlayerConfig> loadSetupPlayers() {
        String raw = prefs.getString(KEY_SETUP_PLAYERS, null);
        if (raw == null) return GameTypes.defaultPlayerConfigs();
        try {
            JSONArray arr = new JSONArray(raw);
            if (arr.length() != 4) return GameTypes.defaultPlayerConfigs();
            List<PlayerConfig> list = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new PlayerConfig(
                        PlayerColor.fromId(o.optString("color", PlayerColor.ORDER[i].id)),
                        o.optString("name", PlayerColor.ORDER[i].label),
                        PlayerKind.fromId(o.optString("kind", "human")),
                        AIDifficulty.fromId(o.optString("difficulty", "medium")),
                        o.optBoolean("enabled", true)));
            }
            return list;
        } catch (JSONException ignored) {
            return GameTypes.defaultPlayerConfigs();
        }
    }

    public void saveSetupPlayers(List<PlayerConfig> players) {
        try {
            JSONArray arr = new JSONArray();
            for (PlayerConfig pc : players) {
                JSONObject o = new JSONObject();
                o.put("color", pc.color.id);
                o.put("name", pc.name);
                o.put("kind", pc.kind.id);
                o.put("difficulty", pc.difficulty.id);
                o.put("enabled", pc.enabled);
                arr.put(o);
            }
            prefs.edit().putString(KEY_SETUP_PLAYERS, arr.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    public GameRules loadSetupRules() {
        GameRules rules = new GameRules();
        String raw = prefs.getString(KEY_SETUP_RULES, null);
        if (raw == null) return rules;
        try {
            JSONObject o = new JSONObject(raw);
            rules.mode = BoardMode.fromId(o.optString("mode", "classic"));
            rules.tripleSixForfeit = o.optBoolean("tripleSixForfeit", true);
            rules.enableBlockades = o.optBoolean("enableBlockades", false);
            rules.bonusOnCapture = o.optBoolean("bonusOnCapture", true);
            rules.bonusOnFinish = o.optBoolean("bonusOnFinish", true);
            rules.teamMode = o.optBoolean("teamMode", false);
        } catch (JSONException ignored) {
        }
        return rules;
    }

    public void saveSetupRules(GameRules rules) {
        try {
            JSONObject o = rulesToJson(rules);
            prefs.edit().putString(KEY_SETUP_RULES, o.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    private static JSONObject rulesToJson(GameRules r) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("mode", r.mode.id);
        o.put("tripleSixForfeit", r.tripleSixForfeit);
        o.put("enableBlockades", r.enableBlockades);
        o.put("bonusOnCapture", r.bonusOnCapture);
        o.put("bonusOnFinish", r.bonusOnFinish);
        o.put("teamMode", r.teamMode);
        return o;
    }

    private static GameRules rulesFromJson(JSONObject o) {
        GameRules r = new GameRules();
        r.mode = BoardMode.fromId(o.optString("mode", "classic"));
        r.tripleSixForfeit = o.optBoolean("tripleSixForfeit", true);
        r.enableBlockades = o.optBoolean("enableBlockades", false);
        r.bonusOnCapture = o.optBoolean("bonusOnCapture", true);
        r.bonusOnFinish = o.optBoolean("bonusOnFinish", true);
        r.teamMode = o.optBoolean("teamMode", false);
        return r;
    }

    public void saveGame(GameState state) {
        if (state == null || state.phase == GamePhase.FINISHED) {
            clearSavedGame();
            return;
        }
        try {
            JSONObject root = new JSONObject();
            root.put("id", state.id);
            root.put("rules", rulesToJson(state.rules));
            root.put("tokensPerPlayer", state.tokensPerPlayer);
            root.put("activePlayerIndex", state.activePlayerIndex);
            root.put("phase", state.phase.id);
            if (state.diceValue != null) root.put("diceValue", state.diceValue);
            root.put("consecutiveSixes", state.consecutiveSixes);
            root.put("turnNumber", state.turnNumber);
            root.put("startedAt", state.startedAt);
            if (state.endedAt != null) root.put("endedAt", state.endedAt);
            root.put("nextLogId", state.nextLogId);
            if (state.lastBanner != null) root.put("lastBanner", state.lastBanner);

            JSONArray legalArr = new JSONArray();
            for (String id : state.legalTokenIds) legalArr.put(id);
            root.put("legalTokenIds", legalArr);

            JSONArray rankArr = new JSONArray();
            for (PlayerColor c : state.rankings) rankArr.put(c.id);
            root.put("rankings", rankArr);

            JSONArray playersArr = new JSONArray();
            for (PlayerState p : state.players) {
                JSONObject po = new JSONObject();
                po.put("color", p.color.id);
                po.put("name", p.name);
                po.put("kind", p.kind.id);
                po.put("difficulty", p.difficulty.id);
                if (p.rank != null) po.put("rank", p.rank);
                po.put("strikes", p.strikes);
                po.put("eliminated", p.eliminated);
                po.put("eliminatedTurn", p.eliminatedTurn);

                JSONObject so = new JSONObject();
                so.put("rolls", p.stats.rolls);
                so.put("sixesRolled", p.stats.sixesRolled);
                so.put("captures", p.stats.captures);
                so.put("timesCaptured", p.stats.timesCaptured);
                so.put("movesMade", p.stats.movesMade);
                so.put("turnsTaken", p.stats.turnsTaken);
                so.put("blockedSkips", p.stats.blockedSkips);
                po.put("stats", so);

                JSONArray tokensArr = new JSONArray();
                for (TokenState t : p.tokens) {
                    JSONObject to = new JSONObject();
                    to.put("id", t.id);
                    to.put("color", t.color.id);
                    to.put("slot", t.slot);
                    to.put("step", t.step);
                    tokensArr.put(to);
                }
                po.put("tokens", tokensArr);
                playersArr.put(po);
            }
            root.put("players", playersArr);

            JSONArray logArr = new JSONArray();
            int start = Math.max(0, state.log.size() - 30);
            for (int i = start; i < state.log.size(); i++) {
                LogEntry le = state.log.get(i);
                JSONObject lo = new JSONObject();
                lo.put("id", le.id);
                lo.put("turn", le.turn);
                if (le.color != null) lo.put("color", le.color.id);
                lo.put("kind", le.kind.id);
                lo.put("text", le.text);
                lo.put("timestamp", le.timestamp);
                logArr.put(lo);
            }
            root.put("log", logArr);

            prefs.edit().putString(KEY_SAVED_GAME, root.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    public GameState loadSavedGame() {
        String raw = prefs.getString(KEY_SAVED_GAME, null);
        if (raw == null) return null;
        try {
            JSONObject root = new JSONObject(raw);
            GamePhase phase = GamePhase.fromId(root.optString("phase", "awaiting_roll"));
            if (phase == GamePhase.FINISHED) return null;

            GameState g = new GameState();
            g.id = root.getString("id");
            g.rules = rulesFromJson(root.getJSONObject("rules"));
            g.tokensPerPlayer = root.getInt("tokensPerPlayer");
            g.activePlayerIndex = root.getInt("activePlayerIndex");
            g.phase = phase;
            g.diceValue = root.has("diceValue") ? root.getInt("diceValue") : null;
            g.consecutiveSixes = root.optInt("consecutiveSixes", 0);
            g.turnNumber = root.optInt("turnNumber", 1);
            g.startedAt = root.optLong("startedAt", System.currentTimeMillis());
            g.endedAt = root.has("endedAt") ? root.getLong("endedAt") : null;
            g.nextLogId = root.optInt("nextLogId", 1);
            g.lastBanner = root.has("lastBanner") ? root.getString("lastBanner") : null;

            g.legalTokenIds = new ArrayList<>();
            JSONArray legalArr = root.optJSONArray("legalTokenIds");
            if (legalArr != null) {
                for (int i = 0; i < legalArr.length(); i++) {
                    g.legalTokenIds.add(legalArr.getString(i));
                }
            }

            g.rankings = new ArrayList<>();
            JSONArray rankArr = root.optJSONArray("rankings");
            if (rankArr != null) {
                for (int i = 0; i < rankArr.length(); i++) {
                    g.rankings.add(PlayerColor.fromId(rankArr.getString(i)));
                }
            }

            g.players = new ArrayList<>();
            JSONArray playersArr = root.getJSONArray("players");
            if (playersArr.length() < 2) return null;
            for (int i = 0; i < playersArr.length(); i++) {
                JSONObject po = playersArr.getJSONObject(i);
                JSONObject so = po.optJSONObject("stats");
                PlayerStats st = new PlayerStats();
                if (so != null) {
                    st.rolls = so.optInt("rolls", 0);
                    st.sixesRolled = so.optInt("sixesRolled", 0);
                    st.captures = so.optInt("captures", 0);
                    st.timesCaptured = so.optInt("timesCaptured", 0);
                    st.movesMade = so.optInt("movesMade", 0);
                    st.turnsTaken = so.optInt("turnsTaken", 0);
                    st.blockedSkips = so.optInt("blockedSkips", 0);
                }
                List<TokenState> tokens = new ArrayList<>();
                JSONArray tokensArr = po.getJSONArray("tokens");
                for (int j = 0; j < tokensArr.length(); j++) {
                    JSONObject to = tokensArr.getJSONObject(j);
                    tokens.add(new TokenState(
                            to.getString("id"),
                            PlayerColor.fromId(to.getString("color")),
                            to.getInt("slot"),
                            to.getInt("step")));
                }
                Integer rank = po.has("rank") ? po.getInt("rank") : null;
                PlayerState ps = new PlayerState(
                        PlayerColor.fromId(po.getString("color")),
                        po.getString("name"),
                        PlayerKind.fromId(po.optString("kind", "human")),
                        AIDifficulty.fromId(po.optString("difficulty", "medium")),
                        tokens,
                        rank,
                        st);
                ps.strikes = po.optInt("strikes", 0);
                ps.eliminated = po.optBoolean("eliminated", false);
                ps.eliminatedTurn = po.optInt("eliminatedTurn", 0);
                g.players.add(ps);
            }

            g.log = new ArrayList<>();
            JSONArray logArr = root.optJSONArray("log");
            if (logArr != null) {
                for (int i = 0; i < logArr.length(); i++) {
                    JSONObject lo = logArr.getJSONObject(i);
                    PlayerColor c = lo.has("color") ? PlayerColor.fromId(lo.getString("color")) : null;
                    g.log.add(new LogEntry(
                            lo.optInt("id", i + 1),
                            lo.optInt("turn", 1),
                            c,
                            LogKind.fromId(lo.optString("kind", "system")),
                            lo.optString("text", ""),
                            lo.optLong("timestamp", System.currentTimeMillis())));
                }
            }
            return g;
        } catch (JSONException ignored) {
            return null;
        }
    }

    public boolean hasSavedGame() {
        return loadSavedGame() != null;
    }

    public void clearSavedGame() {
        prefs.edit().remove(KEY_SAVED_GAME).apply();
    }

    public LifetimeStats loadStats() {
        LifetimeStats st = new LifetimeStats();
        String raw = prefs.getString(KEY_STATS, null);
        if (raw == null) return st;
        try {
            JSONObject root = new JSONObject(raw);
            st.gamesPlayed = root.optInt("gamesPlayed", 0);
            st.humanWins = root.optInt("humanWins", 0);
            st.aiWins = root.optInt("aiWins", 0);
            st.totalCaptures = root.optInt("totalCaptures", 0);
            st.totalSixes = root.optInt("totalSixes", 0);
            st.totalTurns = root.optInt("totalTurns", 0);
            JSONObject wbc = root.optJSONObject("winsByColor");
            if (wbc != null) {
                for (PlayerColor c : PlayerColor.ORDER) {
                    st.winsByColor.put(c, wbc.optInt(c.id, 0));
                }
            }
            JSONArray recent = root.optJSONArray("recentMatches");
            if (recent != null) {
                for (int i = 0; i < recent.length(); i++) {
                    JSONObject ro = recent.getJSONObject(i);
                    MatchRecord r = new MatchRecord();
                    r.id = ro.optString("id", "");
                    r.date = ro.optLong("date", 0L);
                    r.mode = BoardMode.fromId(ro.optString("mode", "classic"));
                    r.playerCount = ro.optInt("playerCount", 4);
                    r.winnerColor = PlayerColor.fromId(ro.optString("winnerColor", "red"));
                    r.winnerName = ro.optString("winnerName", "Winner");
                    r.winnerKind = PlayerKind.fromId(ro.optString("winnerKind", "human"));
                    r.turns = ro.optInt("turns", 0);
                    r.durationSec = ro.optInt("durationSec", 1);
                    st.recentMatches.add(r);
                }
            }
        } catch (JSONException ignored) {
        }
        return st;
    }

    /**
     * Records a finished match. Bot seats are only written when {@code countBots} is true
     * (online battle matches); Offline Battle matches leave bot profiles untouched.
     */
    public LifetimeStats recordFinishedGame(GameState state, boolean countBots) {
        LifetimeStats st = loadStats();
        if (state.rankings.isEmpty()) return st;

        for (MatchRecord r : st.recentMatches) {
            if (state.id.equals(r.id)) return st;
        }

        PlayerColor winnerColor = state.rankings.get(0);
        PlayerState winner = null;
        for (PlayerState p : state.players) {
            if (p.color == winnerColor) {
                winner = p;
                break;
            }
        }
        if (winner == null) return st;

        st.gamesPlayed += 1;
        st.winsByColor.put(winnerColor, st.winsByColor.get(winnerColor) + 1);
        if (winner.kind == PlayerKind.HUMAN) st.humanWins += 1;
        else if (!countBots) st.aiWins += 1; // online bot matches count only in bot profiles

        for (PlayerState p : state.players) {
            st.totalCaptures += p.stats.captures;
            st.totalSixes += p.stats.sixesRolled;
        }
        st.totalTurns += state.turnNumber;

        long endMs = state.endedAt != null ? state.endedAt : System.currentTimeMillis();
        MatchRecord rec = new MatchRecord();
        rec.id = state.id;
        rec.date = endMs;
        rec.mode = state.rules.mode;
        rec.playerCount = state.players.size();
        rec.winnerColor = winner.color;
        rec.winnerName = winner.name;
        rec.winnerKind = winner.kind;
        rec.turns = state.turnNumber;
        rec.durationSec = Math.max(1, (int) Math.round((endMs - state.startedAt) / 1000.0));
        st.recentMatches.add(0, rec);
        while (st.recentMatches.size() > 10) {
            st.recentMatches.remove(st.recentMatches.size() - 1);
        }

        saveStats(st);
        CloudSync.pushStats(appContext, st);
        if (countBots) CloudSync.recordBotMatch(botOutcomes(state, winnerColor));
        return st;
    }

    /** Win/loss per bot seat. In team mode, bots on the winning team count as winners too. */
    private static Map<String, Boolean> botOutcomes(GameState state, PlayerColor winnerColor) {
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (PlayerState p : state.players) {
            if (p.kind != PlayerKind.AI) continue;
            boolean won = p.color == winnerColor
                    || (state.rules.teamMode && isTeamA(p.color) == isTeamA(winnerColor));
            out.put(p.name, won);
        }
        return out;
    }

    /** Team mode pairs Red+Green against Yellow+Blue. */
    private static boolean isTeamA(PlayerColor c) {
        return c == PlayerColor.RED || c == PlayerColor.GREEN;
    }

    public void saveStats(LifetimeStats st) {
        try {
            JSONObject root = new JSONObject();
            root.put("gamesPlayed", st.gamesPlayed);
            root.put("humanWins", st.humanWins);
            root.put("aiWins", st.aiWins);
            root.put("totalCaptures", st.totalCaptures);
            root.put("totalSixes", st.totalSixes);
            root.put("totalTurns", st.totalTurns);
            JSONObject wbc = new JSONObject();
            for (PlayerColor c : PlayerColor.ORDER) {
                wbc.put(c.id, st.winsByColor.get(c));
            }
            root.put("winsByColor", wbc);
            JSONArray recent = new JSONArray();
            for (MatchRecord r : st.recentMatches) {
                JSONObject ro = new JSONObject();
                ro.put("id", r.id);
                ro.put("date", r.date);
                ro.put("mode", r.mode.id);
                ro.put("playerCount", r.playerCount);
                ro.put("winnerColor", r.winnerColor.id);
                ro.put("winnerName", r.winnerName);
                ro.put("winnerKind", r.winnerKind.id);
                ro.put("turns", r.turns);
                ro.put("durationSec", r.durationSec);
                recent.put(ro);
            }
            root.put("recentMatches", recent);
            prefs.edit().putString(KEY_STATS, root.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    public void resetStats() {
        prefs.edit().remove(KEY_STATS).apply();
    }
}
