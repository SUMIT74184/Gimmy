package com.gimmy.player.account;

/** A request that failed, with a message that can be shown as it is. */
public final class CloudException extends Exception {
    static final String OFFLINE = "offline";
    static final String SIGNED_OUT = "signed_out";
    public final String code;
    final int status;

    CloudException(String code, int status, Throwable cause) {
        super(code + " (" + status + ")", cause);
        this.code = code;
        this.status = status;
    }

    /** The service answered with something the app does not understand. */
    public static CloudException unexpected(Throwable cause) {
        return new CloudException("unexpected_reply", 0, cause);
    }

    /** True when the same request can succeed later without the user changing anything. */
    public boolean temporary() {
        return code.equals(OFFLINE) || status == 429 || status >= 500;
    }

    public boolean signedOut() {
        return code.equals(SIGNED_OUT);
    }

    public String text() {
        return switch (code) {
            case OFFLINE -> "Could not connect. Check your internet connection and try again.";
            case SIGNED_OUT, "session_not_found", "session_expired" -> "Your session has ended. Sign in again.";
            case "invalid_credentials", "invalid_grant" -> "That email and password don’t match. Check both and try again.";
            case "email_not_confirmed" -> "Confirm your email first. Open the link we sent you, then sign in.";
            case "user_already_exists", "email_exists" -> "That email already has an account. Sign in instead.";
            case "weak_password" -> "That password is too easy to guess. Use a longer one.";
            case "same_password" -> "That is already your password. Choose a different one.";
            case "email_address_invalid", "validation_failed" -> "Check the email address and try again.";
            case "email_address_not_authorized" -> "Gimmy can’t send email to this address yet. Try Google, or tell the person who gave you the app.";
            case "signup_disabled", "email_provider_disabled" -> "New accounts are switched off right now.";
            case "over_email_send_rate_limit" -> "Too many emails were requested. Wait a while and try again.";
            case "over_request_rate_limit" -> "Too many attempts. Wait a few minutes and try again.";
            case "user_banned" -> "This account has been blocked.";
            case "bad_code_verifier", "flow_state_not_found", "flow_state_expired", "otp_expired" ->
                    "That link has expired or was already used. Try again.";
            default -> status == 429 ? "Too many attempts. Wait a few minutes and try again."
                    : temporary() ? "The account service isn’t responding. Try again later."
                    : "Something went wrong. Try again.";
        };
    }
}
