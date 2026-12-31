package com.gimmy.player.account;

import org.json.JSONException;
import org.json.JSONObject;

/** A signed-in account. The access token lasts about an hour; the refresh token gets the next one. */
public record Session(String accessToken, String refreshToken, long expiresAt, String userId, String email) {
    static Session from(JSONObject reply, long now) throws JSONException {
        JSONObject user = reply.getJSONObject("user");
        return new Session(reply.getString("access_token"), reply.getString("refresh_token"),
                now + reply.optLong("expires_in", 3600) * 1000, user.getString("id"), user.optString("email"));
    }

    JSONObject json() throws JSONException {
        return new JSONObject().put("access_token", accessToken).put("refresh_token", refreshToken)
                .put("expires_at", expiresAt).put("user_id", userId).put("email", email);
    }

    static Session saved(JSONObject json) throws JSONException {
        return new Session(json.getString("access_token"), json.getString("refresh_token"),
                json.getLong("expires_at"), json.getString("user_id"), json.getString("email"));
    }

    /** Leaves the tokens out, so they cannot reach a log. */
    @Override public String toString() {
        return "Session[" + userId + "]";
    }
}
