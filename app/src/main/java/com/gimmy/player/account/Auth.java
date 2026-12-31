package com.gimmy.player.account;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import org.json.JSONException;
import org.json.JSONObject;

/** Supabase Auth requests. Links that return to the app carry a one-time code that only this phone can use (PKCE). */
public final class Auth {
    /** Where the browser hands control back. Each address must be allowed in the Supabase dashboard. */
    public static final String GOOGLE = "com.gimmy.player://auth/google";
    public static final String CONFIRM = "com.gimmy.player://auth/confirm";
    public static final String RESET = "com.gimmy.player://auth/reset";

    private Auth() {}

    public static String newVerifier() {
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    static String challenge(String verifier) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    /** Returns null when the project asks people to confirm their email before they can sign in. */
    public static Session signUp(String name, String email, String password, String verifier) throws CloudException {
        return request("/signup?redirect_to=" + encode(CONFIRM), json("email", email, "password", password)
                .with("data", json("name", name).value).challenge(verifier));
    }

    public static Session signIn(String email, String password) throws CloudException {
        return request("/token?grant_type=password", json("email", email, "password", password));
    }

    public static Session exchange(String code, String verifier) throws CloudException {
        return request("/token?grant_type=pkce", json("auth_code", code, "code_verifier", verifier));
    }

    static Session refresh(String refreshToken) throws CloudException {
        return request("/token?grant_type=refresh_token", json("refresh_token", refreshToken));
    }

    public static void sendReset(String email, String verifier) throws CloudException {
        Cloud.call("POST", "/auth/v1/recover?redirect_to=" + encode(RESET), null,
                json("email", email).challenge(verifier).value);
    }

    public static void changePassword(Session session, String password) throws CloudException {
        Cloud.call("PUT", "/auth/v1/user", session.accessToken(), json("password", password).value);
    }

    /** Ends this phone's session only. */
    static void signOut(Session session) throws CloudException {
        Cloud.call("POST", "/auth/v1/logout?scope=local", session.accessToken(), null);
    }

    /** Checked first because the browser would otherwise show an error page when Google is switched off. */
    public static boolean googleEnabled() throws CloudException {
        try {
            JSONObject external = new JSONObject(Cloud.call("GET", "/auth/v1/settings", null, null))
                    .optJSONObject("external");
            return external != null && external.optBoolean("google");
        } catch (JSONException unexpected) {
            throw CloudException.unexpected(unexpected);
        }
    }

    public static String googleAddress(String verifier) {
        return Cloud.url() + "/auth/v1/authorize?provider=google&redirect_to=" + encode(GOOGLE)
                + "&code_challenge=" + challenge(verifier) + "&code_challenge_method=s256";
    }

    private static Session request(String path, Body body) throws CloudException {
        long now = System.currentTimeMillis();
        try {
            JSONObject reply = new JSONObject(Cloud.call("POST", "/auth/v1" + path, null, body.value));
            return reply.has("access_token") ? Session.from(reply, now) : null;
        } catch (JSONException unexpected) {
            throw CloudException.unexpected(unexpected);
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static Body json(String... pairs) {
        Body body = new Body(new JSONObject());
        for (int i = 0; i < pairs.length; i += 2) body.with(pairs[i], pairs[i + 1]);
        return body;
    }

    private record Body(JSONObject value) {
        Body with(String name, Object content) {
            try {
                value.put(name, content);
                return this;
            } catch (JSONException impossible) {
                throw new AssertionError(impossible);
            }
        }

        Body challenge(String verifier) {
            return with("code_challenge", Auth.challenge(verifier)).with("code_challenge_method", "s256");
        }
    }
}
