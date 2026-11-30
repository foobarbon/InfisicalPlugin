package io.github.foobarbon.infisicalplugin.infisical.injectSecrets;

import io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.ListProjects.ListProjectsResponse;
import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Links into the Infisical web app (info / Access control buttons) need the organizations prefix.
 */
class DashboardUrlTest {

    private static final String BASE = "https://infisical.example.com";

    @Test
    void includesOrganizationPrefix() {
        assertEquals(BASE + "/organizations/org-1/projects/secret-management/proj-1/overview",
                InjectSecretsSettingsEditor.buildDashboardUrl(BASE, "org-1", "proj-1", "overview"));
    }

    @Test
    void pageWithLeadingSlash_hasNoDoubleSlash() {
        assertEquals(BASE + "/organizations/org-1/projects/secret-management/proj-1/access-management?selectedTab=members",
                InjectSecretsSettingsEditor.buildDashboardUrl(BASE, "org-1", "proj-1", "/access-management?selectedTab=members"));
    }

    @Test
    void unknownOrgOrProject_fallsBackToStartPage() {
        assertEquals(BASE, InjectSecretsSettingsEditor.buildDashboardUrl(BASE, null, "proj-1", "overview"));
        assertEquals(BASE, InjectSecretsSettingsEditor.buildDashboardUrl(BASE, "org-1", null, "overview"));
    }

    @Test
    void infoIcon_withFolder_opensFolderInSelectedEnvironment() {
        assertEquals("secrets/dev?secretPath=%2Fbackend%2Fapi",
                InjectSecretsSettingsEditor.dashboardPageFor("dev", "backend/api/"));
    }

    @Test
    void infoIcon_withoutFolder_opensProjectOverview() {
        assertEquals("overview", InjectSecretsSettingsEditor.dashboardPageFor("dev", "/"));
        assertEquals("overview", InjectSecretsSettingsEditor.dashboardPageFor("dev", ""));
    }

    @Test
    void infoIcon_withoutUsableEnvironmentOrValidPath_opensProjectOverview() {
        assertEquals("overview", InjectSecretsSettingsEditor.dashboardPageFor(null, "/backend"));
        assertEquals("overview", InjectSecretsSettingsEditor.dashboardPageFor("dev", "/a/../b"));
    }

    @Test
    void infoIcon_folderPage_buildsFullUrl() {
        assertEquals(BASE + "/organizations/org-1/projects/secret-management/proj-1/secrets/dev?secretPath=%2Fbackend",
                InjectSecretsSettingsEditor.buildDashboardUrl(BASE, "org-1", "proj-1",
                        InjectSecretsSettingsEditor.dashboardPageFor("dev", "/backend")));
    }

    @Test
    void projectListResponse_carriesOrgId() {
        String json = "{\"projects\":[{\"id\":\"proj-1\",\"name\":\"iris\",\"type\":\"secret-manager\",\"orgId\":\"org-1\"}]}";

        ListProjectsResponse response = new Gson().fromJson(json, ListProjectsResponse.class);

        assertEquals("org-1", response.projects().get(0).orgId());
    }
}
