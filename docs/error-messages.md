# Error messages

**TL;DR:** Overview of all error messages the plugin shows as IDE notifications, with
their meaning and trigger.

## Context

All errors go through `ErrorNotifier` (`errorMessages/ErrorNotifier.java`) and are shown as an
IntelliJ notification with the title **Infisical** and type `ERROR`. The actual translation into
user-facing text for HTTP errors lives in `InfisicalHttpException.getUserMessage()`.

Notifications for HTTP errors (`InfisicalHttpException`) get an **Open settings** button, because
auth and network errors are often caused by a wrong instance URL. Auth errors (401, 403, or 404
with "Session not found") also delete the stored token, so the login button appears again, and
their notification gets a **Log in** button as well.

## Overview

| Message | Meaning | Triggered by |
|---|---|---|
| Invalid or expired token. Please log in again. | The stored JWT has expired or was rejected by Infisical (HTTP 401/403). | `InfisicalHttpException.getUserMessage()` for status code 401/403; the notification offers **Log in** and **Open settings** |
| No valid JWT given: user not logged in or token expired | No token is stored yet, or `TokenManager.isTokenValid()` detected it as expired *before* any request was sent to Infisical. | The injection points (`InjectIntoGradleProcess`, `InjectSecretsRunConfigurationExtensionJUnit`, `InjectSecretsRunConfigurationExtensionSpringBoot`, `InjectIntoNpmProcess`) via `ErrorNotifier.notifyNotLoggedIn(...)`, which adds a **Log in** action and an **Edit run configuration** link (opens that run configuration, or the run configurations dialog when it is unknown, as for Gradle); the run configuration editors and the Nx dialog show it without a link |
| Infisical is not reachable (network error). | The connection to Infisical failed (timeout, DNS, server down, no network). | `InfisicalHttpException.getUserMessage()` for status code -1 (wrapped `IOException`/`InterruptedException` from `InfisicalHttpClient`) |
| Infisical request failed (status X). | Infisical responded with an error status other than 401/403 (e.g. 500 for a server error). A 404 with "Session not found" also shows this text, but is treated as an auth error (token deleted). | `InfisicalHttpException.getUserMessage()`, fallback case |
| No Infisical project/environment selected. Select one in the Infisical settings of the run configuration. | The run configuration has no saved project/environment, and there is no `.infisical.json` default either. | `Cache.loadSecrets(...)` throws `MissingSelectionException`, shown as is by `ErrorNotifier` |
| Could not read the Infisical configuration (.infisical.json): ... | The optional `.infisical.json` in the project root exists, but is unreadable or not valid JSON. | `ErrorNotifier`, `IOException` case from `Cache.readInfisicalJsonDefaults(...)` |
| Login could not start: port 8010 is already in use. Another IDE may still be waiting for a browser login: finish it there, or wait N minutes and try again. | The local login callback port is taken, usually by another IDE whose browser login is still pending. | `LoginUser.login(...)`, `BindException` |
| Login could not start the local callback server: ... | The callback server could not be started for another I/O reason. | `LoginUser.login(...)`, other `IOException` |
| Unexpected error: ... | Catches every other exception that is not handled specifically. | `ErrorNotifier`, fallback case for all other `Throwable` types |
