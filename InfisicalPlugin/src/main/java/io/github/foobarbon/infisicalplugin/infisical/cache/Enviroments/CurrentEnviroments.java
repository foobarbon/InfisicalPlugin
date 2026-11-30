package io.github.foobarbon.infisicalplugin.infisical.cache.Enviroments;

import io.github.foobarbon.infisicalplugin.infisical.http.HttpApiResponse;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpClient;
import io.github.foobarbon.infisicalplugin.infisical.http.InfisicalHttpException;
import com.google.gson.Gson;

import java.lang.reflect.Type;
import java.util.Map;

public class CurrentEnviroments {
    private static final String ENVIROMENT_PATH = "/api/v1/workspace/";
    private final InfisicalHttpClient httpClient;
    private final Gson gson = new Gson();
    public CurrentEnviroments(InfisicalHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    public EnviromentsAPICallResponse enviroments(String projectID, String token) throws InfisicalHttpException {
        HttpApiResponse response = httpClient.send(
                "GET",
                ENVIROMENT_PATH
                        + projectID,
                Map.of("Content-Type", "application/json","Authorization","Bearer " + token),
                null
        );
        return gson.fromJson(response.body(), (Type) EnviromentsAPICallResponse.class);
    }
}
