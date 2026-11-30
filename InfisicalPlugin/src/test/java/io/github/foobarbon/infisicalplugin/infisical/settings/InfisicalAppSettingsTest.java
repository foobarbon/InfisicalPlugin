package io.github.foobarbon.infisicalplugin.infisical.settings;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InfisicalAppSettingsTest {

    @Test
    void normalizeBaseUrl_httpsHost_staysUnchanged() {
        assertEquals("https://infisical.example.com", InfisicalAppSettings.normalizeBaseUrl("https://infisical.example.com"));
    }

    @Test
    void normalizeBaseUrl_trailingSlashesAndWhitespace_areStripped() {
        assertEquals("https://infisical.example.com", InfisicalAppSettings.normalizeBaseUrl("  https://infisical.example.com// "));
    }

    @Test
    void normalizeBaseUrl_portAndPathPrefix_areKept() {
        assertEquals("https://secrets.example.com:8443/infisical",
                InfisicalAppSettings.normalizeBaseUrl("HTTPS://Secrets.Example.com:8443/infisical/"));
    }

    @Test
    void normalizeBaseUrl_httpOnLocalhost_isAllowed() {
        assertEquals("http://localhost:8080", InfisicalAppSettings.normalizeBaseUrl("http://localhost:8080"));
    }

    @Test
    void normalizeBaseUrl_httpOnRemoteHost_isRejected() {
        assertThrows(IllegalArgumentException.class, () -> InfisicalAppSettings.normalizeBaseUrl("http://infisical.example.com"));
    }

    @Test
    void normalizeBaseUrl_missingScheme_isRejected() {
        assertThrows(IllegalArgumentException.class, () -> InfisicalAppSettings.normalizeBaseUrl("infisical.example.com"));
    }

    @Test
    void normalizeBaseUrl_queryOrUserInfo_isRejected() {
        assertThrows(IllegalArgumentException.class, () -> InfisicalAppSettings.normalizeBaseUrl("https://infisical.example.com?x=1"));
        assertThrows(IllegalArgumentException.class, () -> InfisicalAppSettings.normalizeBaseUrl("https://user:pw@infisical.example.com"));
    }

    @Test
    void normalizeBaseUrl_blank_isRejected() {
        assertThrows(IllegalArgumentException.class, () -> InfisicalAppSettings.normalizeBaseUrl("  "));
    }
}
