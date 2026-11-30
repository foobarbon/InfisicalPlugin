package io.github.foobarbon.infisicalplugin.infisical.http;

public class InfisicalHttpException extends Exception {

    private final int statusCode;
    private final String responseBody;

    public InfisicalHttpException(int statusCode, String responseBody) {
        super("Infisical API request failed with status " + statusCode + ", response body: " + responseBody);
        this.statusCode = statusCode;
        this.responseBody = responseBody;
    }

    public InfisicalHttpException(String message, Throwable cause) {
        super(message, cause);
        this.statusCode = -1;
        this.responseBody = null;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getResponseBody() {
        return responseBody;
    }


    public String getUserMessage() {
        if (statusCode == 401 || statusCode == 403) {
            return "Invalid or expired token. Please log in again.";
        }
        if (statusCode == -1) {
            return "Infisical is not reachable (network error).";
        }
        return "Infisical request failed (status " + statusCode + ").";
    }

    public boolean isAuthError() {
        if (statusCode == 401 || statusCode == 403) {
            return true;
        }
        return statusCode == 404 && responseBody != null && responseBody.contains("Session not found");
    }
}
